package com.acavdar.mikat.core

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.chrono.HijrahDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoField
import java.util.Locale
import kotlin.math.*

enum class PrayerKey(val titleTr: String, val subtitleTr: String) {
    IMSAK("İmsak", "Fecir / Sabah başlangıcı"),
    GUNES("Güneş", "Doğuş (Sabah sonu)"),
    OGLE("Öğle", "Zevaliden sonra"),
    IKINDI("İkindi", "Gölge vakti"),
    AKSAM("Akşam", "Gün batımı"),
    YATSI("Yatsı", "Şafak kayboluşu")
}

enum class CalculationMethod(
    val displayName: String,
    val shortName: String,
    val aladhanId: Int,
    val fajrAngle: Double,
    val ishaAngle: Double?,
    val ishaMinutes: Int?,
    val offsets: Map<PrayerKey, Int>
) {
    DIYANET(
        displayName = "Diyanet İşleri Başkanlığı (Türkiye)",
        shortName = "Diyanet",
        aladhanId = 13,
        fajrAngle = 18.0,
        ishaAngle = 17.0,
        ishaMinutes = null,
        offsets = mapOf(
            PrayerKey.IMSAK to -2,
            PrayerKey.GUNES to -7,
            PrayerKey.OGLE to 5,
            PrayerKey.IKINDI to 4,
            PrayerKey.AKSAM to 7,
            PrayerKey.YATSI to 0
        )
    ),
    MWL("Dünya İslam Birliği (MWL)", "MWL", 3, 18.0, 17.0, null, emptyMap()),
    UMM_AL_QURA("Ümmü’l-Kura (Mekke)", "Mekke", 4, 18.5, null, 90, emptyMap()),
    ISNA("Kuzey Amerika (ISNA)", "ISNA", 2, 15.0, 15.0, null, emptyMap()),
    EGYPT("Mısır Genel Kurumu", "Mısır", 5, 19.5, 17.5, null, emptyMap()),
    KARACHI("Karaçi İslam Bilimleri", "Karaçi", 1, 18.0, 18.0, null, emptyMap())
}

enum class AsrSchool(val displayName: String, val shortName: String, val factor: Int, val aladhanSchool: Int) {
    SHAFI("Standart (Şâfiî / Diyanet — 1x gölge)", "Standart", 1, 0),
    HANAFI("Hanefî (2x gölge)", "Hanefî", 2, 1)
}

data class PrayerTimeEntry(
    val key: PrayerKey,
    val hour: Int,
    val minute: Int
) {
    val totalMinutes: Int get() = hour * 60 + minute
    val totalSeconds: Int get() = totalMinutes * 60
    val formatted: String get() = "%02d:%02d".format(hour, minute)
}

data class DailyPrayerSchedule(
    val date: LocalDate,
    val times: Map<PrayerKey, PrayerTimeEntry>,
    val isOnlineSynced: Boolean,
    val methodName: String
)

data class LivePrayerStatus(
    val current: PrayerTimeEntry,
    val next: PrayerTimeEntry,
    val remainingSeconds: Int,
    val progress: Float,
    val kerahatWarning: String?
)

object PrayerCalculator {
    private const val DEG = Math.PI / 180.0
    private const val RAD = 180.0 / Math.PI

    private val HIJRI_MONTHS_TR = listOf(
        "Muharrem", "Safer", "Rebiülevvel", "Rebiülahir",
        "Cemaziyelevvel", "Cemaziyelahir", "Recep", "Şaban",
        "Ramazan", "Şevval", "Zilkade", "Zilhicce"
    )

    private fun fixAngle(a: Double): Double = ((a % 360.0) + 360.0) % 360.0
    private fun fixHour(h: Double): Double = ((h % 24.0) + 24.0) % 24.0

    private fun julianDate(year: Int, month: Int, day: Int): Double {
        var y = year
        var m = month
        if (m <= 2) {
            y -= 1
            m += 12
        }
        val a = floor(y / 100.0)
        val b = 2.0 - a + floor(a / 4.0)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + day + b - 1524.5
    }

    private fun sunPosition(jd: Double): Pair<Double, Double> {
        val d = jd - 2451545.0
        val g = fixAngle(357.529 + 0.98560028 * d)
        val q = fixAngle(280.459 + 0.98564736 * d)
        val l = fixAngle(q + 1.915 * sin(g * DEG) + 0.020 * sin(2.0 * g * DEG))
        val e = 23.439 - 0.00000036 * d

        val ra = (atan2(cos(e * DEG) * sin(l * DEG), cos(l * DEG)) * RAD) / 15.0
        val eqt = q / 15.0 - fixHour(ra)
        val decl = asin(sin(e * DEG) * sin(l * DEG)) * RAD
        return decl to eqt
    }

    private fun midDay(jDate: Double, lng: Double, time: Double): Double {
        val (_, eqt) = sunPosition(jDate + time - lng / 360.0)
        return fixHour(12.0 - eqt)
    }

    private fun sunAngleTime(jDate: Double, lat: Double, lng: Double, angle: Double, time: Double, ccw: Boolean): Double? {
        val (decl, _) = sunPosition(jDate + time - lng / 360.0)
        val noon = midDay(jDate, lng, time)
        val cosVal = (-sin(angle * DEG) - sin(decl * DEG) * sin(lat * DEG)) /
            (cos(decl * DEG) * cos(lat * DEG))
        if (cosVal < -1.0 || cosVal > 1.0) return null
        val t = (acos(cosVal) * RAD) / 15.0
        return noon + if (ccw) -t else t
    }

    private fun asrTime(jDate: Double, lat: Double, lng: Double, factor: Int, time: Double): Double? {
        val (decl, _) = sunPosition(jDate + time - lng / 360.0)
        val angle = -atan(1.0 / (factor + tan(abs(lat - decl) * DEG))) * RAD
        return sunAngleTime(jDate, lat, lng, angle, time, ccw = false)
    }

    /** Çevrimdışı astronomik namaz vakti hesaplama motoru. */
    fun calculateOffline(
        date: LocalDate,
        lat: Double,
        lng: Double,
        zoneId: ZoneId,
        method: CalculationMethod = CalculationMethod.DIYANET,
        asrSchool: AsrSchool = AsrSchool.SHAFI
    ): DailyPrayerSchedule {
        val noonZdt = ZonedDateTime.of(date, LocalTime.NOON, zoneId)
        val tzOffsetHours = noonZdt.offset.totalSeconds / 3600.0
        val jDate = julianDate(date.year, date.monthValue, date.dayOfMonth)

        var imsakT = 5.0 / 24.0
        var gunesT = 6.0 / 24.0
        var ogleT = 12.0 / 24.0
        var ikindiT = 13.0 / 24.0
        var aksamT = 18.0 / 24.0
        var yatsiT = 18.0 / 24.0

        repeat(2) {
            val gunes = sunAngleTime(jDate, lat, lng, 0.833, gunesT, ccw = true) ?: 6.0
            val aksam = sunAngleTime(jDate, lat, lng, 0.833, aksamT, ccw = false) ?: 18.0
            val ogle = midDay(jDate, lng, ogleT)
            val ikindi = asrTime(jDate, lat, lng, asrSchool.factor, ikindiT) ?: (ogle + 3.5)

            var imsak = sunAngleTime(jDate, lat, lng, method.fajrAngle, imsakT, ccw = true)
            var yatsi = if (method.ishaMinutes != null) {
                aksam + method.ishaMinutes / 60.0
            } else {
                sunAngleTime(jDate, lat, lng, method.ishaAngle ?: 17.0, yatsiT, ccw = false)
            }

            val nightDuration = fixHour(gunes - aksam)
            if (imsak == null) imsak = gunes - nightDuration / 7.0
            if (yatsi == null) yatsi = aksam + nightDuration / 7.0

            imsakT = imsak / 24.0
            gunesT = gunes / 24.0
            ogleT = ogle / 24.0
            ikindiT = ikindi / 24.0
            aksamT = aksam / 24.0
            yatsiT = yatsi / 24.0
        }

        val rawMap = mapOf(
            PrayerKey.IMSAK to imsakT,
            PrayerKey.GUNES to gunesT,
            PrayerKey.OGLE to ogleT,
            PrayerKey.IKINDI to ikindiT,
            PrayerKey.AKSAM to aksamT,
            PrayerKey.YATSI to yatsiT
        )

        val entries = rawMap.mapValues { (key, dayFrac) ->
            val offsetMin = method.offsets[key] ?: 0
            val rawHours = dayFrac * 24.0 + tzOffsetHours - lng / 15.0 + offsetMin / 60.0
            val totalMin = (round(fixHour(rawHours) * 60.0).toInt()) % 1440
            PrayerTimeEntry(key = key, hour = totalMin / 60, minute = totalMin % 60)
        }

        return DailyPrayerSchedule(
            date = date,
            times = entries,
            isOnlineSynced = false,
            methodName = method.shortName
        )
    }

    /** İsteğe bağlı çevrimiçi Aladhan Diyanet API eşitleme (IO thread'inde çağrılır). */
    fun fetchOnlineOrFallback(
        date: LocalDate,
        lat: Double,
        lng: Double,
        zoneId: ZoneId,
        method: CalculationMethod,
        asrSchool: AsrSchool
    ): DailyPrayerSchedule {
        val offline = calculateOffline(date, lat, lng, zoneId, method, asrSchool)
        return try {
            val dd = "%02d".format(date.dayOfMonth)
            val mm = "%02d".format(date.monthValue)
            val yyyy = date.year
            val urlStr = "https://api.aladhan.com/v1/timings/$dd-$mm-$yyyy" +
                "?latitude=${"%.4f".format(Locale.US, lat)}" +
                "&longitude=${"%.4f".format(Locale.US, lng)}" +
                "&method=${method.aladhanId}&school=${asrSchool.aladhanSchool}"

            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 3500
                readTimeout = 3500
                requestMethod = "GET"
            }
            if (conn.responseCode != 200) return offline
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()

            val timings = JSONObject(body).getJSONObject("data").getJSONObject("timings")
            val mapping = mapOf(
                PrayerKey.IMSAK to "Fajr",
                PrayerKey.GUNES to "Sunrise",
                PrayerKey.OGLE to "Dhuhr",
                PrayerKey.IKINDI to "Asr",
                PrayerKey.AKSAM to "Maghrib",
                PrayerKey.YATSI to "Isha"
            )
            val parsed = mapping.mapValues { (key, apiField) ->
                val clean = timings.getString(apiField).take(5)
                val parts = clean.split(":")
                PrayerTimeEntry(key, parts[0].toInt(), parts[1].toInt())
            }
            DailyPrayerSchedule(
                date = date,
                times = parsed,
                isOnlineSynced = true,
                methodName = method.shortName
            )
        } catch (_: Exception) {
            offline
        }
    }

    fun evaluateLiveStatus(schedule: DailyPrayerSchedule, nowTime: LocalTime): LivePrayerStatus {
        val nowSec = nowTime.toSecondOfDay()
        val ordered = PrayerKey.entries.mapNotNull { schedule.times[it] }

        var nextIdx = ordered.indexOfFirst { it.totalSeconds > nowSec }
        var isTomorrow = false
        if (nextIdx == -1) {
            nextIdx = 0
            isTomorrow = true
        }
        val currentIdx = (nextIdx + ordered.size - 1) % ordered.size
        val current = ordered[currentIdx]
        val next = ordered[nextIdx]

        var remaining = next.totalSeconds - nowSec
        if (isTomorrow) remaining += 86400

        var span = next.totalSeconds - current.totalSeconds
        if (span <= 0) span += 86400
        val progress = ((span - remaining).toFloat() / span.toFloat()).coerceIn(0f, 1f)

        // Kerahat vakti kontrolü
        val gunesSec = schedule.times[PrayerKey.GUNES]?.totalSeconds ?: 0
        val ogleSec = schedule.times[PrayerKey.OGLE]?.totalSeconds ?: 0
        val aksamSec = schedule.times[PrayerKey.AKSAM]?.totalSeconds ?: 0

        val kerahat = when {
            nowSec in gunesSec until (gunesSec + 45 * 60) ->
                "Kerahat vakti (Güneş doğuşundan sonraki ~45 dk)"
            nowSec in (ogleSec - 45 * 60) until ogleSec ->
                "Kerahat vakti (Öğle öncesi istiva vakti)"
            nowSec in (aksamSec - 45 * 60) until aksamSec ->
                "Kerahat vakti (Gün batımı öncesi — yalnız o günün ikindisi kılınabilir)"
            else -> null
        }

        // Gündüz ise güneş yayını güneş doğuşu -> akşam batışı arasında ilerlet
        val arcProgress = if (nowSec in gunesSec..aksamSec && aksamSec > gunesSec) {
            ((nowSec - gunesSec).toFloat() / (aksamSec - gunesSec).toFloat()).coerceIn(0f, 1f)
        } else {
            progress
        }

        return LivePrayerStatus(
            current = current,
            next = next,
            remainingSeconds = remaining.coerceAtLeast(0),
            progress = arcProgress,
            kerahatWarning = kerahat
        )
    }

    fun formatCountdown(totalSec: Int): String {
        val s = totalSec.coerceAtLeast(0)
        return "%02d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60)
    }

    fun formatGregorianTr(date: LocalDate): String {
        val formatter = DateTimeFormatter.ofPattern("d MMMM yyyy, EEEE", Locale("tr", "TR"))
        return date.format(formatter)
    }

    fun formatHijriTr(date: LocalDate): String {
        return try {
            val hijri = HijrahDate.from(date)
            val day = hijri.get(ChronoField.DAY_OF_MONTH)
            val month = hijri.get(ChronoField.MONTH_OF_YEAR)
            val year = hijri.get(ChronoField.YEAR)
            "$day ${HIJRI_MONTHS_TR[(month - 1).coerceIn(0, 11)]} $year"
        } catch (_: Exception) {
            ""
        }
    }
}
