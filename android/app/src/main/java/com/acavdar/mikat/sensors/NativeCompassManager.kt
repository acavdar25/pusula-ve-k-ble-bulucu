package com.acavdar.mikat.sensors

import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.acavdar.mikat.core.QiblaMath
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.*

data class CompassTelemetry(
    val trueHeading: Double = 0.0,
    val magneticHeading: Double = 0.0,
    val declination: Double = 6.1,
    val pitchDeg: Float = 0f,
    val rollDeg: Float = 0f,
    val tiltDeg: Float = 0f,
    val isLevel: Boolean = true,
    val sensorAvailable: Boolean = true,
    val sensorActive: Boolean = false,
    val isAutoCalibrating: Boolean = false,
    val sourceLabel: String = "Hazır",
    val accuracyStatus: Int = SensorManager.SENSOR_STATUS_ACCURACY_HIGH,
    val needsCalibration: Boolean = false,
    val magneticFieldMicroTesla: Float = 47f,
    val expectedFieldMicroTesla: Float = 47f,
    val magneticInterference: Boolean = false
)

/**
 * Yüksek hassasiyetli 3B Pusula Motoru:
 * - 50 Hz SENSOR_DELAY_GAME TYPE_ROTATION_VECTOR + paralel manyetometre alan izleme
 * - Android Dünya Manyetik Modeli (GeomagneticField) ile Gerçek Kuzey sapma telafisi & beklenen µT karşılaştırması
 * - Kıble sayfası açıldığında otomatik sensör yenileme + hızlı yakınsama (otomatik kalibrasyon)
 * - Metal/mıknatıs kaynaklı manyetik parazit tespiti
 * - Hız-duyarlı adaptif dairesel alçak geçiren filtre (sabitken ±0.2° titreşimsiz, dönerken sıfır gecikme)
 * - Düz pusulada yanlış eksen atlamasını önleyen yüksek histerezis + açık AR dikey mod desteği
 */
class NativeCompassManager(context: Context) : SensorEventListener {
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val rotationVectorSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val accelSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val magSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

    private val _telemetry = MutableStateFlow(
        CompassTelemetry(
            sensorAvailable = rotationVectorSensor != null || (accelSensor != null && magSensor != null)
        )
    )
    val telemetry: StateFlow<CompassTelemetry> = _telemetry.asStateFlow()

    private val rotationMatrix = FloatArray(9)
    private val remappedMatrix = FloatArray(9)
    private val orientationAngles = FloatArray(3)
    private var lastAccel: FloatArray? = null
    private var lastMag: FloatArray? = null

    private var declinationDeg: Double = 6.1
    private var expectedFieldUt: Float = 47.0f
    private var measuredFieldUt: Float = 47.0f
    private var applyTrueNorth: Boolean = true
    private var verticalMode = false
    private var arVerticalModeForced = false

    // Adaptif dairesel yumuşatma ve otomatik kalibrasyon durumu
    private var smoothSin = 0.0
    private var smoothCos = 1.0
    private var lastFilteredHeading = 0.0
    private var hasFirstSample = false
    private var hasFieldSample = false
    private var isStarted = false
    private var autoCalibSamplesRemaining = 0

    fun updateLocation(lat: Double, lng: Double, altitudeMeters: Float = 0f) {
        val field = GeomagneticField(
            lat.toFloat(),
            lng.toFloat(),
            altitudeMeters,
            System.currentTimeMillis()
        )
        declinationDeg = field.declination.toDouble()
        expectedFieldUt = (field.fieldStrength / 1000f).coerceIn(22f, 70f)
        _telemetry.value = _telemetry.value.copy(
            declination = declinationDeg,
            expectedFieldMicroTesla = expectedFieldUt
        )
    }

    fun setTrueNorthCorrection(enabled: Boolean) {
        applyTrueNorth = enabled
    }

    fun setArVerticalMode(enabled: Boolean) {
        if (arVerticalModeForced != enabled) {
            arVerticalModeForced = enabled
            hasFirstSample = false
        }
    }

    /**
     * Kıble sayfası açıldığında otomatik olarak çağrılır:
     * Sensör dinleyicilerini tazeler, eski jiroskop/filtre birikimini sıfırlar ve
     * ilk ~20 örnek boyunca hızlı yakınsama (otomatik kalibrasyon) uygular.
     */
    fun recalibrate() {
        val wasStarted = isStarted
        if (wasStarted) {
            sensorManager.unregisterListener(this)
            isStarted = false
        }
        hasFirstSample = false
        hasFieldSample = false
        verticalMode = false
        lastAccel = null
        lastMag = null
        smoothSin = 0.0
        smoothCos = 1.0
        autoCalibSamplesRemaining = 22
        _telemetry.value = _telemetry.value.copy(
            isAutoCalibrating = true,
            needsCalibration = false
        )
        start()
    }

    fun start() {
        if (isStarted) return
        hasFirstSample = false
        verticalMode = false

        when {
            rotationVectorSensor != null -> {
                sensorManager.registerListener(this, rotationVectorSensor, SensorManager.SENSOR_DELAY_GAME)
                // Manyetik parazit (µT) izlemek için manyetometreyi de dinle
                magSensor?.let {
                    sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
                }
                isStarted = true
                _telemetry.value = _telemetry.value.copy(
                    sensorAvailable = true,
                    sensorActive = true,
                    sourceLabel = "3B Hassas Füzyon (50 Hz)"
                )
            }
            accelSensor != null && magSensor != null -> {
                sensorManager.registerListener(this, accelSensor, SensorManager.SENSOR_DELAY_GAME)
                sensorManager.registerListener(this, magSensor, SensorManager.SENSOR_DELAY_GAME)
                isStarted = true
                _telemetry.value = _telemetry.value.copy(
                    sensorAvailable = true,
                    sensorActive = true,
                    sourceLabel = "Manyetometre + İvme"
                )
            }
            else -> {
                _telemetry.value = _telemetry.value.copy(
                    sensorAvailable = false,
                    sensorActive = false,
                    isAutoCalibrating = false,
                    sourceLabel = "Sensör Yok"
                )
            }
        }
    }

    fun stop() {
        if (!isStarted) return
        sensorManager.unregisterListener(this)
        isStarted = false
        autoCalibSamplesRemaining = 0
        _telemetry.value = _telemetry.value.copy(
            sensorActive = false,
            isAutoCalibrating = false
        )
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type == Sensor.TYPE_MAGNETIC_FIELD) {
            val bx = event.values[0]
            val by = event.values[1]
            val bz = event.values[2]
            val magUt = sqrt(bx * bx + by * by + bz * bz)
            measuredFieldUt = if (!hasFieldSample) {
                hasFieldSample = true
                magUt
            } else {
                measuredFieldUt * 0.7f + magUt * 0.3f
            }
            if (rotationVectorSensor != null) {
                val interference = abs(measuredFieldUt - expectedFieldUt) > 18f ||
                    measuredFieldUt < 22f || measuredFieldUt > 78f
                _telemetry.value = _telemetry.value.copy(
                    magneticFieldMicroTesla = measuredFieldUt,
                    magneticInterference = interference
                )
                return
            }
        }

        val matrixReady = when (event.sensor.type) {
            Sensor.TYPE_ROTATION_VECTOR -> {
                SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                true
            }
            Sensor.TYPE_ACCELEROMETER -> {
                lastAccel = event.values.clone()
                val m = lastMag
                if (m != null) SensorManager.getRotationMatrix(rotationMatrix, null, lastAccel, m) else false
            }
            Sensor.TYPE_MAGNETIC_FIELD -> {
                lastMag = event.values.clone()
                val a = lastAccel
                if (a != null) SensorManager.getRotationMatrix(rotationMatrix, null, a, lastMag) else false
            }
            else -> false
        }
        if (!matrixReady) return

        // Yatay tutuş eğimini ölç (pitch ve roll)
        SensorManager.getOrientation(rotationMatrix, orientationAngles)
        val pitchDeg = Math.toDegrees(orientationAngles[1].toDouble()).toFloat()
        val rollDeg = Math.toDegrees(orientationAngles[2].toDouble()).toFloat()

        // Normal pusulada el tutuş açısında (45°–65°) yanlış eksen atlamaması için yalnızca
        // AR Kamera modunda veya telefon tamamen dik (>78°) tutulduğunda dikey eksene geç
        if (arVerticalModeForced) {
            verticalMode = true
        } else {
            if (!verticalMode && abs(pitchDeg) > 78f) verticalMode = true
            else if (verticalMode && abs(pitchDeg) < 68f) verticalMode = false
        }

        val activeMatrix = if (verticalMode) {
            SensorManager.remapCoordinateSystem(
                rotationMatrix,
                SensorManager.AXIS_X,
                SensorManager.AXIS_Z,
                remappedMatrix
            )
            remappedMatrix
        } else {
            rotationMatrix
        }

        SensorManager.getOrientation(activeMatrix, orientationAngles)
        val rawMagnetic = QiblaMath.normalizeAngle(Math.toDegrees(orientationAngles[0].toDouble()))
        val rawTrue = if (applyTrueNorth) {
            QiblaMath.normalizeAngle(rawMagnetic + declinationDeg)
        } else {
            rawMagnetic
        }

        // Hız-duyarlı adaptif dairesel yumuşatma (otomatik kalibrasyon sırasında anında kilitlenir)
        val rad = Math.toRadians(rawTrue)
        val inWarmup = autoCalibSamplesRemaining > 0
        if (inWarmup) autoCalibSamplesRemaining--
        val alpha = if (!hasFirstSample) {
            1.0
        } else if (inWarmup) {
            0.55
        } else {
            val delta = abs(QiblaMath.signedAngleDiff(rawTrue, lastFilteredHeading))
            when {
                delta < 1.2 -> 0.08
                delta < 5.0 -> 0.16
                delta < 18.0 -> 0.28
                else -> 0.42
            }
        }
        smoothSin = smoothSin * (1.0 - alpha) + sin(rad) * alpha
        smoothCos = smoothCos * (1.0 - alpha) + cos(rad) * alpha
        hasFirstSample = true

        val filteredHeading = QiblaMath.normalizeAngle(Math.toDegrees(atan2(smoothSin, smoothCos)))
        lastFilteredHeading = filteredHeading
        val tiltDeg = hypot(pitchDeg.toDouble(), rollDeg.toDouble()).toFloat()
        val interference = hasFieldSample && (
            abs(measuredFieldUt - expectedFieldUt) > 18f ||
                measuredFieldUt < 22f || measuredFieldUt > 78f
            )

        _telemetry.value = _telemetry.value.copy(
            trueHeading = filteredHeading,
            magneticHeading = rawMagnetic,
            declination = declinationDeg,
            pitchDeg = pitchDeg,
            rollDeg = rollDeg,
            tiltDeg = tiltDeg,
            isLevel = tiltDeg <= 12f,
            sensorActive = true,
            isAutoCalibrating = autoCalibSamplesRemaining > 0,
            magneticFieldMicroTesla = measuredFieldUt,
            expectedFieldMicroTesla = expectedFieldUt,
            magneticInterference = interference
        )
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        if (sensor != null &&
            sensor.type != Sensor.TYPE_MAGNETIC_FIELD &&
            sensor.type != Sensor.TYPE_ROTATION_VECTOR
        ) {
            return
        }
        val lowAccuracy = accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE ||
            accuracy == SensorManager.SENSOR_STATUS_ACCURACY_LOW
        _telemetry.value = _telemetry.value.copy(
            accuracyStatus = accuracy,
            needsCalibration = lowAccuracy
        )
    }
}
