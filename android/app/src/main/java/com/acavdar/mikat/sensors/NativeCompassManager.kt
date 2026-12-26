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
    val sourceLabel: String = "Hazır",
    val accuracyStatus: Int = SensorManager.SENSOR_STATUS_ACCURACY_HIGH,
    val needsCalibration: Boolean = false
)

/**
 * Doğrudan Android SensorManager (TYPE_ROTATION_VECTOR + TYPE_ACCELEROMETER/MAGNETIC_FIELD yedek)
 * ve Android yerleşik Dünya Manyetik Modeli (GeomagneticField) kullanan 3B eğim telafili pusula motoru.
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
    private var applyTrueNorth: Boolean = true

    // Sarsıntısız dairesel alçak geçiren filtre
    private var smoothSin = 0.0
    private var smoothCos = 1.0
    private var hasFirstSample = false
    private var isStarted = false

    fun updateLocation(lat: Double, lng: Double, altitudeMeters: Float = 0f) {
        val field = GeomagneticField(
            lat.toFloat(),
            lng.toFloat(),
            altitudeMeters,
            System.currentTimeMillis()
        )
        declinationDeg = field.declination.toDouble()
        _telemetry.value = _telemetry.value.copy(declination = declinationDeg)
    }

    fun setTrueNorthCorrection(enabled: Boolean) {
        applyTrueNorth = enabled
    }

    fun start() {
        if (isStarted) return
        hasFirstSample = false

        when {
            rotationVectorSensor != null -> {
                sensorManager.registerListener(this, rotationVectorSensor, SensorManager.SENSOR_DELAY_UI)
                isStarted = true
                _telemetry.value = _telemetry.value.copy(
                    sensorAvailable = true,
                    sensorActive = true,
                    sourceLabel = "3B Füzyon Sensörü"
                )
            }
            accelSensor != null && magSensor != null -> {
                sensorManager.registerListener(this, accelSensor, SensorManager.SENSOR_DELAY_UI)
                sensorManager.registerListener(this, magSensor, SensorManager.SENSOR_DELAY_UI)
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
                    sourceLabel = "Sensör Yok"
                )
            }
        }
    }

    fun stop() {
        if (!isStarted) return
        sensorManager.unregisterListener(this)
        isStarted = false
        _telemetry.value = _telemetry.value.copy(sensorActive = false)
    }

    override fun onSensorChanged(event: SensorEvent) {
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

        // Telefon dikey tutuluyorsa (|pitch| > 55°) eksenleri yeniden eşle ki pusula sapmasın
        val activeMatrix = if (abs(pitchDeg) > 55f) {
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

        // Dairesel yumuşatma
        val rad = Math.toRadians(rawTrue)
        val alpha = if (hasFirstSample) 0.22 else 1.0
        smoothSin = smoothSin * (1.0 - alpha) + sin(rad) * alpha
        smoothCos = smoothCos * (1.0 - alpha) + cos(rad) * alpha
        hasFirstSample = true

        val filteredHeading = QiblaMath.normalizeAngle(Math.toDegrees(atan2(smoothSin, smoothCos)))
        val tiltDeg = hypot(pitchDeg.toDouble(), rollDeg.toDouble()).toFloat()

        _telemetry.value = _telemetry.value.copy(
            trueHeading = filteredHeading,
            magneticHeading = rawMagnetic,
            declination = declinationDeg,
            pitchDeg = pitchDeg,
            rollDeg = rollDeg,
            tiltDeg = tiltDeg,
            isLevel = tiltDeg <= 14f,
            sensorActive = true
        )
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        val lowAccuracy = accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE ||
            accuracy == SensorManager.SENSOR_STATUS_ACCURACY_LOW
        _telemetry.value = _telemetry.value.copy(
            accuracyStatus = accuracy,
            needsCalibration = lowAccuracy
        )
    }
}
