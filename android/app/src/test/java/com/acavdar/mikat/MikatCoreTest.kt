package com.acavdar.mikat

import com.acavdar.mikat.core.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class MikatCoreTest {

    @Test
    fun istanbulQiblaBearingAndDistanceAreAccurate() {
        val bearing = QiblaMath.calculateQiblaBearing(41.0082, 28.9784)
        val dist = QiblaMath.calculateDistanceToKaabaKm(41.0082, 28.9784)
        assertEquals(151.6, bearing, 0.2)
        assertEquals(2405.0, dist, 15.0)
        assertEquals("GD", QiblaMath.getCardinalDirection(bearing).abbr)
    }

    @Test
    fun qiblaGuidanceDetectsAlignmentAndTurnDirection() {
        val aligned = QiblaMath.getQiblaGuidance(heading = 153.0, qiblaBearing = 151.6, tolerance = 4.0)
        assertTrue(aligned.aligned)

        val turnRight = QiblaMath.getQiblaGuidance(heading = 100.0, qiblaBearing = 151.6)
        assertFalse(turnRight.aligned)
        assertTrue(turnRight.label.contains("Sağa"))

        val turnLeft = QiblaMath.getQiblaGuidance(heading = 200.0, qiblaBearing = 151.6)
        assertFalse(turnLeft.aligned)
        assertTrue(turnLeft.label.contains("Sola"))
    }

    @Test
    fun istanbulWinterPrayerTimesMatchDiyanetSchedule() {
        val schedule = PrayerCalculator.calculateOffline(
            date = LocalDate.of(2026, 12, 26),
            lat = 41.0082,
            lng = 28.9784,
            zoneId = ZoneId.of("Europe/Istanbul"),
            method = CalculationMethod.DIYANET,
            asrSchool = AsrSchool.SHAFI
        )
        assertEquals("06:46", schedule.times[PrayerKey.IMSAK]?.formatted)
        assertEquals("08:21", schedule.times[PrayerKey.GUNES]?.formatted)
        assertEquals("13:10", schedule.times[PrayerKey.OGLE]?.formatted)
        assertEquals("15:28", schedule.times[PrayerKey.IKINDI]?.formatted)
        assertEquals("17:49", schedule.times[PrayerKey.AKSAM]?.formatted)
        assertEquals("19:15", schedule.times[PrayerKey.YATSI]?.formatted)

        val status = PrayerCalculator.evaluateLiveStatus(schedule, LocalTime.of(14, 0))
        assertEquals(PrayerKey.OGLE, status.current.key)
        assertEquals(PrayerKey.IKINDI, status.next.key)
    }

    @Test
    fun turkishCitySearchHandlesDiacriticsAndNearestMatch() {
        val res = CitiesRepository.search("istanbul")
        assertTrue(res.any { it.name == "İstanbul" })

        val res2 = CitiesRepository.search("sanliurfa")
        assertTrue(res2.any { it.name == "Şanlıurfa" })

        val nearAnkara = CitiesRepository.findNearest(39.92, 32.85)
        assertEquals("Ankara", nearAnkara.name)
    }

    @Test
    fun religiousDaysAndDailyInspirationWork() {
        val today = LocalDate.of(2026, 12, 29)
        val quote = IslamicContent.inspirationForDate(today)
        assertTrue(quote.text.isNotBlank())
        assertTrue(quote.source.isNotBlank())

        val events = IslamicContent.upcomingReligiousDays(today)
        assertTrue("Expected upcoming religious days", events.size >= 8)
        assertTrue(events.any { it.name.contains("Ramazan") })
        assertTrue(events.any { it.name.contains("Miraç") })
    }

    @Test
    fun appUpdateCheckerSemverComparisonWorks() {
        assertTrue(AppUpdateChecker.isNewerVersion("2.2.0", "2.1.0"))
        assertTrue(AppUpdateChecker.isNewerVersion("v3.0.0", "2.9.9"))
        assertTrue(AppUpdateChecker.isNewerVersion("2.1.1", "2.1.0"))
        assertFalse(AppUpdateChecker.isNewerVersion("2.1.0", "2.1.0"))
        assertFalse(AppUpdateChecker.isNewerVersion("2.0.9", "2.1.0"))
        assertFalse(AppUpdateChecker.isNewerVersion("v2.0.0", "2.1.0"))
    }

    @Test
    fun fiveDailyPrayersMapToFiveDistinctKaabaMuezzins() {
        val fivePrayers = listOf(
            PrayerKey.IMSAK,
            PrayerKey.OGLE,
            PrayerKey.IKINDI,
            PrayerKey.AKSAM,
            PrayerKey.YATSI
        )
        val voices = fivePrayers.map { MuezzinVoice.defaultFor(it) }
        assertEquals(5, voices.toSet().size)
        assertEquals(MuezzinVoice.ALI_MOLLA, MuezzinVoice.defaultFor(PrayerKey.IMSAK))
        assertEquals(MuezzinVoice.ABDULLAH_BASNAWI, MuezzinVoice.defaultFor(PrayerKey.OGLE))
        assertEquals(MuezzinVoice.FARUK_HADRAWI, MuezzinVoice.defaultFor(PrayerKey.IKINDI))
        assertEquals(MuezzinVoice.YUNUS_HOCA, MuezzinVoice.defaultFor(PrayerKey.AKSAM))
        assertEquals(MuezzinVoice.ALI_SAKIR, MuezzinVoice.defaultFor(PrayerKey.YATSI))
    }
}
