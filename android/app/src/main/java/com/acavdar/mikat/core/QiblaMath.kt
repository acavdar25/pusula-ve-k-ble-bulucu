package com.acavdar.mikat.core

import kotlin.math.*

data class CardinalDirection(val abbr: String, val name: String)

data class QiblaGuidance(
    val aligned: Boolean,
    val diff: Double,
    val absDiff: Double,
    val label: String,
    val sublabel: String
)

data class SunPosition(
    val azimuth: Double,
    val altitude: Double,
    val isDaylight: Boolean
)

data class SolarQiblaHint(
    val available: Boolean,
    val sun: SunPosition,
    val text: String
)

object QiblaMath {
    const val KAABA_LAT = 21.422487
    const val KAABA_LNG = 39.826206

    private const val DEG = Math.PI / 180.0
    private const val RAD = 180.0 / Math.PI

    private val DIRECTIONS_TR = listOf(
        CardinalDirection("K", "Kuzey"),
        CardinalDirection("KD", "Kuzeydoğu"),
        CardinalDirection("D", "Doğu"),
        CardinalDirection("GD", "Güneydoğu"),
        CardinalDirection("G", "Güney"),
        CardinalDirection("GB", "Güneybatı"),
        CardinalDirection("B", "Batı"),
        CardinalDirection("KB", "Kuzeybatı")
    )

    fun normalizeAngle(deg: Double): Double = ((deg % 360.0) + 360.0) % 360.0

    /** En kısa açı farkını [-180, 180] aralığında verir (+ sağa, - sola). */
    fun signedAngleDiff(target: Double, current: Double): Double {
        var diff = normalizeAngle(target - current)
        if (diff > 180.0) diff -= 360.0
        return diff
    }

    /** Küresel trigonometri ile büyük daire Kıble yönünü (0°-360°) hesaplar. */
    fun calculateQiblaBearing(lat: Double, lng: Double): Double {
        val phi1 = lat * DEG
        val phi2 = KAABA_LAT * DEG
        val dLambda = (KAABA_LNG - lng) * DEG

        val y = sin(dLambda) * cos(phi2)
        val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(dLambda)
        return normalizeAngle(atan2(y, x) * RAD)
    }

    /** Haversine formülüyle Kâbe'ye kuş uçuşu mesafeyi (km) hesaplar. */
    fun calculateDistanceToKaabaKm(lat: Double, lng: Double): Double {
        val r = 6371.0088
        val phi1 = lat * DEG
        val phi2 = KAABA_LAT * DEG
        val dPhi = (KAABA_LAT - lat) * DEG
        val dLambda = (KAABA_LNG - lng) * DEG

        val a = sin(dPhi / 2.0).pow(2) + cos(phi1) * cos(phi2) * sin(dLambda / 2.0).pow(2)
        val c = 2.0 * atan2(sqrt(a), sqrt(1.0 - a))
        return r * c
    }

    fun getCardinalDirection(deg: Double): CardinalDirection {
        val idx = (round(normalizeAngle(deg) / 45.0).toInt()) % 8
        return DIRECTIONS_TR[idx]
    }

    fun getQiblaGuidance(heading: Double, qiblaBearing: Double, tolerance: Double = 4.0): QiblaGuidance {
        val diff = signedAngleDiff(qiblaBearing, heading)
        val absDiff = abs(diff)
        return when {
            absDiff <= tolerance -> QiblaGuidance(
                aligned = true,
                diff = diff,
                absDiff = absDiff,
                label = "Kıble Doğru Yönde ✓",
                sublabel = "Hizalandı (±${absDiff.roundToInt()}°)"
            )
            diff > 0 -> QiblaGuidance(
                aligned = false,
                diff = diff,
                absDiff = absDiff,
                label = "Sağa ${absDiff.roundToInt()}° dönün",
                sublabel = "Kâbe işaretini üst üçgene getirin"
            )
            else -> QiblaGuidance(
                aligned = false,
                diff = diff,
                absDiff = absDiff,
                label = "Sola ${absDiff.roundToInt()}° dönün",
                sublabel = "Kâbe işaretini üst üçgene getirin"
            )
        }
    }

    /** Verilen UTC milisaniye ve konum için Güneş azimut ve ufuk yüksekliğini hesaplar. */
    fun calculateSunPosition(epochMillis: Long, lat: Double, lng: Double): SunPosition {
        val jd = epochMillis / 86400000.0 + 2440587.5
        val n = jd - 2451545.0

        val l = normalizeAngle(280.460 + 0.9856474 * n)
        val g = normalizeAngle(357.528 + 0.9856003 * n) * DEG

        val lambda = (l + 1.915 * sin(g) + 0.020 * sin(2.0 * g)) * DEG
        val epsilon = (23.439 - 0.0000004 * n) * DEG

        val dec = asin(sin(epsilon) * sin(lambda))
        val ra = atan2(cos(epsilon) * sin(lambda), cos(lambda))

        val gmst = normalizeAngle(280.46061837 + 360.98564736629 * n)
        val lst = normalizeAngle(gmst + lng) * DEG

        val ha = lst - ra
        val phi = lat * DEG

        val sinAlt = (sin(phi) * sin(dec) + cos(phi) * cos(dec) * cos(ha)).coerceIn(-1.0, 1.0)
        val altitude = asin(sinAlt) * RAD

        val y = -sin(ha)
        val x = tan(dec) * cos(phi) - sin(phi) * cos(ha)
        val azimuth = normalizeAngle(atan2(y, x) * RAD)

        return SunPosition(azimuth = azimuth, altitude = altitude, isDaylight = altitude > -0.833)
    }

    fun getSolarQiblaHint(epochMillis: Long, lat: Double, lng: Double, qiblaBearing: Double): SolarQiblaHint {
        val sun = calculateSunPosition(epochMillis, lat, lng)
        if (!sun.isDaylight) {
            return SolarQiblaHint(
                available = false,
                sun = sun,
                text = "Güneş ufuk altında; gece saatlerinde 3B pusula sensörünü kullanın."
            )
        }
        val diff = signedAngleDiff(qiblaBearing, sun.azimuth)
        val absDiff = abs(diff).roundToInt()
        val text = if (absDiff <= 5) {
            "Şu an Güneş (${sun.azimuth.roundToInt()}°) neredeyse tam Kıble yönünde!"
        } else {
            val side = if (diff > 0) "sağına" else "soluna"
            "Yüzünüzü Güneş’e (${sun.azimuth.roundToInt()}°) döndüğünüzde Kıble $absDiff° $side düşer."
        }
        return SolarQiblaHint(available = true, sun = sun, text = text)
    }
}
