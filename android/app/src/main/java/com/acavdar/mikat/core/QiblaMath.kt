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

    /**
     * WGS-84 elipsoidi üzerinde Vincenty ters jeodezik formülüyle ultra hassas
     * Kıble yönü (0.001° doğruluk) ve Kâbe mesafesi (metre doğruluğu) hesaplar.
     */
    private fun vincentyToKaaba(lat: Double, lng: Double): Pair<Double, Double> {
        val a = 6378137.0
        val f = 1.0 / 298.257223563
        val b = (1.0 - f) * a

        val phi1 = lat * DEG
        val phi2 = KAABA_LAT * DEG
        val l = (KAABA_LNG - lng) * DEG

        val u1 = atan((1.0 - f) * tan(phi1))
        val u2 = atan((1.0 - f) * tan(phi2))
        val sinU1 = sin(u1)
        val cosU1 = cos(u1)
        val sinU2 = sin(u2)
        val cosU2 = cos(u2)

        var lambda = l
        var sinSigma = 0.0
        var cosSigma = 0.0
        var sigma = 0.0
        var cosSqAlpha = 0.0
        var cos2SigmaM = 0.0
        var converged = false

        for (iter in 0 until 60) {
            val sinLambda = sin(lambda)
            val cosLambda = cos(lambda)
            val t1 = cosU2 * sinLambda
            val t2 = cosU1 * sinU2 - sinU1 * cosU2 * cosLambda
            sinSigma = hypot(t1, t2)
            if (sinSigma == 0.0) return 0.0 to 0.0 // Kâbe'nin tam üzerindeyiz
            cosSigma = sinU1 * sinU2 + cosU1 * cosU2 * cosLambda
            sigma = atan2(sinSigma, cosSigma)
            val sinAlpha = cosU1 * cosU2 * sinLambda / sinSigma
            cosSqAlpha = 1.0 - sinAlpha * sinAlpha
            cos2SigmaM = if (cosSqAlpha != 0.0) cosSigma - 2.0 * sinU1 * sinU2 / cosSqAlpha else 0.0
            val c = (f / 16.0) * cosSqAlpha * (4.0 + f * (4.0 - 3.0 * cosSqAlpha))
            val lambdaPrev = lambda
            lambda = l + (1.0 - c) * f * sinAlpha * (
                sigma + c * sinSigma * (cos2SigmaM + c * cosSigma * (-1.0 + 2.0 * cos2SigmaM * cos2SigmaM))
            )
            if (abs(lambda - lambdaPrev) < 1e-12) {
                converged = true
                break
            }
        }

        if (!converged) {
            // Antipodal nadir durum için küresel yedek
            val y = sin(l) * cos(phi2)
            val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(l)
            val brg = normalizeAngle(atan2(y, x) * RAD)
            val r = 6371.0088
            val dPhi = phi2 - phi1
            val h = sin(dPhi / 2.0).pow(2) + cos(phi1) * cos(phi2) * sin(l / 2.0).pow(2)
            return brg to (r * 2.0 * atan2(sqrt(h), sqrt(1.0 - h)))
        }

        val uSq = cosSqAlpha * (a * a - b * b) / (b * b)
        val capA = 1.0 + uSq / 16384.0 * (4096.0 + uSq * (-768.0 + uSq * (320.0 - 175.0 * uSq)))
        val capB = uSq / 1024.0 * (256.0 + uSq * (-128.0 + uSq * (74.0 - 47.0 * uSq)))
        val deltaSigma = capB * sinSigma * (
            cos2SigmaM + capB / 4.0 * (
                cosSigma * (-1.0 + 2.0 * cos2SigmaM * cos2SigmaM) -
                    capB / 6.0 * cos2SigmaM * (-3.0 + 4.0 * sinSigma * sinSigma) * (-3.0 + 4.0 * cos2SigmaM * cos2SigmaM)
                )
            )
        val distanceKm = (b * capA * (sigma - deltaSigma)) / 1000.0
        val alpha1 = atan2(
            cosU2 * sin(lambda),
            cosU1 * sinU2 - sinU1 * cosU2 * cos(lambda)
        )
        return normalizeAngle(alpha1 * RAD) to distanceKm
    }

    /** WGS-84 elipsoidi üzerinde yüksek hassasiyetli Kıble yönünü (0°-360°) hesaplar. */
    fun calculateQiblaBearing(lat: Double, lng: Double): Double = vincentyToKaaba(lat, lng).first

    /** WGS-84 elipsoidi üzerinde Kâbe'ye jeodezik mesafeyi (km) hesaplar. */
    fun calculateDistanceToKaabaKm(lat: Double, lng: Double): Double = vincentyToKaaba(lat, lng).second

    fun getCardinalDirection(deg: Double): CardinalDirection {
        val idx = (round(normalizeAngle(deg) / 45.0).toInt()) % 8
        return DIRECTIONS_TR[idx]
    }

    fun getQiblaGuidance(heading: Double, qiblaBearing: Double, tolerance: Double = 2.5): QiblaGuidance {
        val diff = signedAngleDiff(qiblaBearing, heading)
        val absDiff = abs(diff)
        val fmtDiff = String.format(java.util.Locale.US, "%.1f", absDiff)
        return when {
            absDiff <= tolerance -> QiblaGuidance(
                aligned = true,
                diff = diff,
                absDiff = absDiff,
                label = "Kıble Doğru Yönde ✓",
                sublabel = "Hassas Hiza (±${fmtDiff}°)"
            )
            diff > 0 -> QiblaGuidance(
                aligned = false,
                diff = diff,
                absDiff = absDiff,
                label = "Sağa ${fmtDiff}° dönün",
                sublabel = "Kâbe işaretini üst üçgene getirin"
            )
            else -> QiblaGuidance(
                aligned = false,
                diff = diff,
                absDiff = absDiff,
                label = "Sola ${fmtDiff}° dönün",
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
