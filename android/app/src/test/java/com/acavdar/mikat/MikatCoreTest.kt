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
    fun religiousDaysAndDailyVerseHadithWork() {
        val today = LocalDate.of(2026, 12, 29)
        val verse = IslamicContent.verseForDate(today)
        val hadith = IslamicContent.hadithForDate(today)
        assertEquals("Ayet", verse.type)
        assertTrue(verse.source.contains("Diyanet"))
        assertEquals("Hadis", hadith.type)
        assertTrue(hadith.text.isNotBlank())
        assertTrue(IslamicContent.dailyVerses.size >= 20)
        assertTrue(IslamicContent.dailyHadiths.size >= 20)

        val events = IslamicContent.upcomingReligiousDays(today)
        assertTrue("Expected upcoming religious days", events.size >= 8)
        assertTrue(events.any { it.name.contains("Ramazan") })
        assertTrue(events.any { it.name.contains("Miraç") })
    }

    @Test
    fun appUpdateCheckerSemverComparisonWorks() {
        assertTrue(AppUpdateChecker.isNewerVersion("3.0.0", "2.3.0"))
        assertTrue(AppUpdateChecker.isNewerVersion("v3.1.0", "3.0.0"))
        assertTrue(AppUpdateChecker.isNewerVersion("3.0.1", "3.0.0"))
        assertFalse(AppUpdateChecker.isNewerVersion("3.0.0", "3.0.0"))
        assertFalse(AppUpdateChecker.isNewerVersion("2.3.0", "3.0.0"))
    }

    @Test
    fun fiveDailyPrayersMapToFiveDistinctStudioAdhans() {
        val fivePrayers = listOf(
            PrayerKey.IMSAK,
            PrayerKey.OGLE,
            PrayerKey.IKINDI,
            PrayerKey.AKSAM,
            PrayerKey.YATSI
        )
        val sounds = fivePrayers.map { SoundOption.defaultFor(it) }
        assertEquals(5, sounds.toSet().size)
        assertTrue(sounds.all { it.usesMediaFile && it.category == SoundCategory.EZAN_UZUN })
        assertEquals(3, SoundOption.entries.count { it.category == SoundCategory.EZAN_KISA })
        assertEquals(9, SoundOption.entries.count { it.category == SoundCategory.CREATIVE_TONE })
        assertTrue(SoundOption.smartAlertChoices.size >= 12)
    }

    @Test
    fun spiritualLibraryTesbihatEsmaIlmihalAndImsakiyeWork() {
        assertEquals(99, SpiritualLibrary.esmaulHusna.size)
        assertTrue(SpiritualLibrary.shortTesbihat.size >= 7)
        for (pk in listOf(PrayerKey.IMSAK, PrayerKey.OGLE, PrayerKey.IKINDI, PrayerKey.AKSAM, PrayerKey.YATSI)) {
            assertTrue(SpiritualLibrary.longTesbihatFor(pk).size >= 10)
        }
        assertTrue(SpiritualLibrary.practicalIlmihal.size >= 10)
        assertTrue(SpiritualLibrary.hisnulMuslimDuas.size >= 8)

        val imsakiye = SpiritualLibrary.monthlyImsakiye(
            year = 2026,
            month = 12,
            lat = 41.0082,
            lng = 28.9784,
            zoneId = ZoneId.of("Europe/Istanbul"),
            method = CalculationMethod.DIYANET,
            asrSchool = AsrSchool.SHAFI
        )
        assertEquals(31, imsakiye.size)
    }

    @Test
    fun wordTimestampLookupAndWaqfDetectionAreExact() {
        assertTrue(QuranRepository.isStandaloneWaqfToken("ۖ"))
        assertTrue(QuranRepository.isStandaloneWaqfToken("ۗ"))
        assertTrue(QuranRepository.isStandaloneWaqfToken("ۚ"))
        assertFalse(QuranRepository.isStandaloneWaqfToken("اللَّهُ"))
        assertFalse(QuranRepository.isStandaloneWaqfToken("لَا"))

        val timing = ChapterAudioTiming(
            reciterId = 7,
            surahNumber = 1,
            audioUrl = "https://download.quranicaudio.com/qdc/mishari_al_afasy/murattal/1.mp3",
            verses = listOf(
                VerseTiming(
                    surahNumber = 1,
                    ayahNumber = 1,
                    timestampFromMs = 500L,
                    timestampToMs = 6090L,
                    segments = listOf(
                        WordTimingSegment(1, 500L, 1200L),
                        WordTimingSegment(2, 1200L, 2100L),
                        WordTimingSegment(3, 2250L, 3400L),
                        WordTimingSegment(4, 3400L, 5840L)
                    )
                ),
                VerseTiming(
                    surahNumber = 1,
                    ayahNumber = 2,
                    timestampFromMs = 6090L,
                    timestampToMs = 11680L,
                    segments = listOf(
                        WordTimingSegment(1, 6090L, 7025L),
                        WordTimingSegment(2, 7025L, 7885L)
                    )
                )
            )
        )
        assertNull(QuranRepository.findActiveVerseAndWord(timing, 200L))
        assertEquals(1 to 1, QuranRepository.findActiveVerseAndWord(timing, 800L))
        assertEquals(1 to 2, QuranRepository.findActiveVerseAndWord(timing, 2180L)) // brief pause holds word 2
        assertEquals(1 to 3, QuranRepository.findActiveVerseAndWord(timing, 2600L))
        assertEquals(2 to 1, QuranRepository.findActiveVerseAndWord(timing, 6500L))
        assertEquals(2 to 2, QuranRepository.findActiveVerseAndWord(timing, 7500L))

        val verse2 = timing.verses[1]
        assertEquals(1, QuranRepository.findActiveWordInVerse(verse2, 0L))
        assertEquals(1, QuranRepository.findActiveWordInVerse(verse2, 500L))
        assertEquals(2, QuranRepository.findActiveWordInVerse(verse2, 1200L))
    }
}
