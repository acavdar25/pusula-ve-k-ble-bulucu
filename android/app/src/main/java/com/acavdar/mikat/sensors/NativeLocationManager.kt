package com.acavdar.mikat.sensors

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import androidx.core.content.ContextCompat
import com.acavdar.mikat.core.CitiesRepository
import com.acavdar.mikat.core.CityLocation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.TimeZone
import kotlin.math.hypot

enum class GpsState { IDLE, SEARCHING, LOCKED, NO_PERMISSION, PROVIDER_DISABLED }

data class GpsTelemetry(
    val state: GpsState = GpsState.IDLE,
    val accuracyMeters: Int? = null,
    val altitudeMeters: Int? = null,
    val statusText: String = "Hazır"
)

/**
 * Play Services bağımlılığı olmadan doğrudan Android LocationManager (GPS + Ağ + Fused API 31+)
 * ve yerel Geocoder kullanan canlı konum izleyici.
 */
class NativeLocationManager(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onLocationResolved: (CityLocation, Int?, Int?) -> Unit
) : LocationListener {

    private val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    private val _telemetry = MutableStateFlow(GpsTelemetry())
    val telemetry: StateFlow<GpsTelemetry> = _telemetry.asStateFlow()

    private var active = false
    private var lastGeocodedLat: Double? = null
    private var lastGeocodedLng: Double? = null
    private var lastPlaceName: Pair<String, String>? = null

    fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun isAnyProviderEnabled(): Boolean {
        return locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
            locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
    }

    fun refreshState() {
        if (!hasLocationPermission()) {
            _telemetry.value = GpsTelemetry(GpsState.NO_PERMISSION, statusText = "İzin Kapalı")
        } else if (!isAnyProviderEnabled()) {
            _telemetry.value = GpsTelemetry(GpsState.PROVIDER_DISABLED, statusText = "Konum Kapalı")
        }
    }

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        if (!hasLocationPermission()) {
            _telemetry.value = GpsTelemetry(GpsState.NO_PERMISSION, statusText = "İzin Kapalı")
            return false
        }

        stop()
        val providers = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                locationManager.allProviders.contains(LocationManager.FUSED_PROVIDER)
            ) {
                add(LocationManager.FUSED_PROVIDER)
            }
            if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                add(LocationManager.GPS_PROVIDER)
            }
            if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                add(LocationManager.NETWORK_PROVIDER)
            }
        }

        if (providers.isEmpty()) {
            _telemetry.value = GpsTelemetry(GpsState.PROVIDER_DISABLED, statusText = "Konum Kapalı")
            return false
        }

        active = true
        _telemetry.value = GpsTelemetry(GpsState.SEARCHING, statusText = "GPS Aranıyor...")

        // Hızlı başlangıç için en son bilinen konumu hemen oku
        var bestLast: Location? = null
        for (p in providers) {
            runCatching { locationManager.getLastKnownLocation(p) }.getOrNull()?.let { loc ->
                if (bestLast == null || loc.time > bestLast!!.time) bestLast = loc
            }
        }
        bestLast?.let { handleFix(it) }

        // Canlı sürekli güncellemeler (3 saniye / 10 metre eşiği)
        for (p in providers) {
            runCatching {
                locationManager.requestLocationUpdates(p, 3000L, 10f, this)
            }
        }
        return true
    }

    fun stop() {
        if (active) {
            runCatching { locationManager.removeUpdates(this) }
            active = false
        }
        if (_telemetry.value.state == GpsState.SEARCHING || _telemetry.value.state == GpsState.LOCKED) {
            _telemetry.value = GpsTelemetry(GpsState.IDLE, statusText = "Durduruldu")
        }
    }

    override fun onLocationChanged(location: Location) {
        if (!active) return
        handleFix(location)
    }

    @Deprecated("Deprecated in Android API")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}

    override fun onProviderDisabled(provider: String) {
        if (!locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) &&
            !locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        ) {
            _telemetry.value = GpsTelemetry(GpsState.PROVIDER_DISABLED, statusText = "Konum Kapalı")
        }
    }

    private fun handleFix(loc: Location) {
        val acc = if (loc.hasAccuracy()) loc.accuracy.toInt() else null
        val alt = if (loc.hasAltitude()) loc.altitude.toInt() else null

        _telemetry.value = GpsTelemetry(
            state = GpsState.LOCKED,
            accuracyMeters = acc,
            altitudeMeters = alt,
            statusText = acc?.let { "GPS ±${it} m" } ?: "GPS Kilitli"
        )

        val fallback = CitiesRepository.findNearest(loc.latitude, loc.longitude)
        val currentPlace = lastPlaceName
        val resolved = CityLocation(
            name = currentPlace?.first ?: fallback.name,
            country = currentPlace?.second ?: fallback.country,
            lat = loc.latitude,
            lng = loc.longitude,
            timeZoneId = TimeZone.getDefault().id,
            isGps = true
        )
        onLocationResolved(resolved, acc, alt)

        // 500m'den fazla hareket edildiyse veya henüz ters coğrafi kodlama yapılmadıysa Android Geocoder çalıştır
        val shouldGeocode = lastGeocodedLat == null ||
            hypot(loc.latitude - lastGeocodedLat!!, loc.longitude - lastGeocodedLng!!) > 0.005

        if (shouldGeocode && Geocoder.isPresent()) {
            lastGeocodedLat = loc.latitude
            lastGeocodedLng = loc.longitude
            scope.launch(Dispatchers.IO) {
                val place = reverseGeocode(loc.latitude, loc.longitude)
                if (place != null && active) {
                    lastPlaceName = place
                    val updated = resolved.copy(name = place.first, country = place.second)
                    onLocationResolved(updated, acc, alt)
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun reverseGeocode(lat: Double, lng: Double): Pair<String, String>? {
        return try {
            val geocoder = Geocoder(context, Locale("tr", "TR"))
            val results = geocoder.getFromLocation(lat, lng, 1)
            val addr = results?.firstOrNull() ?: return null
            val district = addr.subAdminArea ?: addr.locality ?: addr.subLocality
            val province = addr.adminArea
            val country = addr.countryName ?: ""
            when {
                !district.isNullOrBlank() && !province.isNullOrBlank() && district != province ->
                    district to "$province, $country".trimEnd(',', ' ')
                !province.isNullOrBlank() -> province to country
                !district.isNullOrBlank() -> district to country
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }
}
