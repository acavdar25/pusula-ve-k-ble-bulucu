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
        assertEquals(3, SoundOption.entries.count { it.category == SoundCategory.EZAN_HAFIZ_UZUN })
        assertEquals(4, SoundOption.entries.count { it.category == SoundCategory.EZAN_KISA })
        assertEquals(6, SoundOption.entries.count { it.category == SoundCategory.CREATIVE_TONE })
        assertTrue(SoundOption.smartAlertChoices.size >= 9)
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

    @Test
    fun mushafJustifiedRtlLinesHaveExactEdgesZeroDriftCursorAndExactHitTest() {
        // Real Bakara 1-5 Arabic verses with waqf marks and rosettes
        val sampleAyahs = listOf(
            8 to "الم",
            9 to "ذَٰلِكَ الْكِتَابُ لَا رَيْبَ ۛ فِيهِ ۛ هُدًى لِّلْمُتَّقِينَ",
            10 to "الَّذِينَ يُؤْمِنُونَ بِالْغَيْبِ وَيُقِيمُونَ الصَّلَاةَ وَمِمَّا رَزَقْنَاهُمْ يُنفِقُونَ",
            11 to "وَالَّذِينَ يُؤْمِنُونَ بِمَا أُنزِلَ إِلَيْكَ وَمَا أُنزِلَ مِن قَبْلِكَ وَبِالْآخِرَةِ هُمْ يُوقِنُونَ",
            12 to "أُولَٰئِكَ عَلَىٰ هُدًى مِّن رَّبِّهِمْ ۖ وَأُولَٰئِكَ هُمُ الْمُفْلِحُونَ"
        )

        val tokens = ArrayList<MushafMeasureToken>()
        for ((globalNum, arabic) in sampleAyahs) {
            val words = arabic.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            var realWordCounter = 0
            for (w in words) {
                val isWaqf = QuranRepository.isStandaloneWaqfToken(w)
                if (!isWaqf) realWordCounter++
                tokens.add(
                    MushafMeasureToken(
                        text = w,
                        ayahGlobalNumber = globalNum,
                        word1Based = if (!isWaqf) realWordCounter else null,
                        isAllah = QuranRepository.isLafzatullahWord(w),
                        isRosette = false,
                        attachToPrevious = isWaqf,
                        widthPx = (w.length * 14f).coerceAtLeast(22f),
                        heightPx = 56f,
                        baselinePx = 42f
                    )
                )
            }
            tokens.add(
                MushafMeasureToken(
                    text = "﴿${globalNum - 7}﴾",
                    ayahGlobalNumber = globalNum,
                    word1Based = null,
                    isAllah = false,
                    isRosette = true,
                    attachToPrevious = true,
                    widthPx = 46f,
                    heightPx = 56f,
                    baselinePx = 42f
                )
            )
        }

        val maxWidthPx = 920f
        val paragraph = MushafJustifiedLayout.packJustifiedRtlLines(
            tokens = tokens,
            maxWidthPx = maxWidthPx,
            baseSpacePx = 16f,
            minLineHeightPx = 86f,
            justifyFinalLineWhenFull = true
        )

        assertTrue("Expected at least 4 Mushaf lines", paragraph.lines.size >= 4)

        for (line in paragraph.lines) {
            assertTrue("Line ${line.lineIndex} must not be empty", line.tokens.isNotEmpty())
            // Every line MUST start flush on the exact RIGHT edge (RTL)
            assertEquals(
                "Line ${line.lineIndex} right edge must equal maxWidthPx",
                maxWidthPx,
                line.tokens.first().rightPx,
                0.01f
            )
            // Every justified line (all non-last lines + full final line) MUST touch exact LEFT edge (0f)
            if (line.isJustified) {
                assertEquals(
                    "Justified line ${line.lineIndex} left edge must equal 0f",
                    0f,
                    line.tokens.last().leftPx,
                    0.01f
                )
            } else {
                assertTrue(line.tokens.last().leftPx >= 0f)
            }
            // No orphaned rosette at start of any line
            assertFalse("Rosette must never orphan at start of line ${line.lineIndex}", line.tokens.first().isRosette)

            // Strictly ordered right-to-left with zero overlap
            for (i in 0 until line.tokens.lastIndex) {
                assertTrue(
                    "Tokens on line ${line.lineIndex} must not overlap",
                    line.tokens[i].leftPx >= line.tokens[i + 1].rightPx - 0.01f
                )
            }

            // Every single token must hit-test back to its exact ayahGlobalNumber
            for (tok in line.tokens) {
                val cx = (tok.leftPx + tok.rightPx) * 0.5f
                val cy = (line.topPx + line.bottomPx) * 0.5f
                assertEquals(
                    "Tap center of '${tok.text}' must hit ayah ${tok.ayahGlobalNumber}",
                    tok.ayahGlobalNumber,
                    MushafJustifiedLayout.findTappedAyahGlobal(paragraph, cx, cy)
                )
            }
        }

        // Every single real word (1..N) in every ayah must be located by findActiveWordToken inside bounds
        for ((globalNum, arabic) in sampleAyahs) {
            val realWordCount = arabic.trim().split(Regex("\\s+")).count { !QuranRepository.isStandaloneWaqfToken(it) }
            for (wIdx in 1..realWordCount) {
                val placed = MushafJustifiedLayout.findActiveWordToken(paragraph, globalNum, wIdx)
                assertNotNull("Missing word $wIdx for ayah $globalNum", placed)
                assertTrue(placed!!.leftPx >= 0f && placed.rightPx <= maxWidthPx + 0.01f)
            }
        }
    }

    @Test
    fun muaiqlyOfflineTimingsParseBothFlatAndBreathRepeatFormats() {
        val v1 = QuranRepository.buildMuaiqlyVerseTiming(
            surahNumber = 1,
            ayahNumber = 1,
            starts = listOf(1 to 180L, 2 to 680L, 3 to 1480L, 4 to 2480L)
        )
        assertEquals(1, QuranRepository.findActiveWordInVerse(v1, 200L))
        assertEquals(2, QuranRepository.findActiveWordInVerse(v1, 900L))
        assertEquals(4, QuranRepository.findActiveWordInVerse(v1, 2600L))

        val v2 = QuranRepository.buildMuaiqlyVerseTiming(
            surahNumber = 8,
            ayahNumber = 2,
            starts = listOf(1 to 60L, 2 to 1100L, 3 to 2100L, 2 to 3200L, 3 to 4100L)
        )
        assertEquals(1, QuranRepository.findActiveWordInVerse(v2, 100L))
        assertEquals(3, QuranRepository.findActiveWordInVerse(v2, 2300L))
        // Breath repeat goes back to word 2 then 3
        assertEquals(2, QuranRepository.findActiveWordInVerse(v2, 3400L))
        assertEquals(3, QuranRepository.findActiveWordInVerse(v2, 4300L))

        assertTrue(QuranReciter.MUAIQLY.hasWordTimings)
    }

    @Test
    fun mealTextForRespectsUserDefaultSelection() {
        val ayah = QuranAyah(
            globalNumber = 1,
            numberInSurah = 1,
            surahNumber = 1,
            surahNameTr = "Fâtiha",
            juz = 1,
            page = 1,
            arabic = "بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ",
            diyanet = "Diyanet metni",
            yazir = "Elmalılı metni",
            vakfi = "Vakıf metni",
            transliteration = "Bismillah"
        )
        assertEquals("Diyanet metni" to "Diyanet İşleri", QuranRepository.mealTextFor(ayah, MealSource.DIYANET))
        assertEquals("Elmalılı metni" to "Elmalılı Hamdi Yazır", QuranRepository.mealTextFor(ayah, MealSource.YAZIR))
        assertEquals("Vakıf metni" to "Türkiye Diyanet Vakfı", QuranRepository.mealTextFor(ayah, MealSource.VAKFI))
    }

    @Test
    fun cevsenAudioCursorTracksBismillahLinesAndRefrain() {
        val bab1 = CevsenBab(
            babNumber = 1,
            arabicLines = listOf(
                "اَللّٰهُمَّ اِنِّٓى اَسْئَلُكَ بِاَسْمَٓائِكَ",
                "يَا اَللّٰهُ", "يَا رَحْمٰنُ", "يَا رَحِيمُ", "يَا عَلِيمُ", "يَا حَلِيمُ",
                "يَا عَظِيمُ", "يَا حَكِيمُ", "يَا قَدِيمُ", "يَا مُقِيمُ", "يَا كَرِيمُ"
            ),
            translitLines = emptyList(),
            turkishLines = emptyList(),
            duaArabic = "سُبْحَانَكَ يَا لَٓا اِلٰهَ اِلَّٓا اَنْتَ الْاَمَانَ الْاَمَانَ خَلِّصْنَا مِنَ النَّارِ",
            duaTranslit = "",
            duaTurkish = ""
        )
        // Bab 1 starts with Bismillah (-2) for the first ~6.1s
        assertEquals(-2, QuranRepository.computeCevsenTrackedSlot(bab1, 0L, 33959L))
        assertEquals(-2, QuranRepository.computeCevsenTrackedSlot(bab1, 3500L, 33959L))
        // 6.1s..11.6s -> Allahümme innî... (line 0)
        assertEquals(0, QuranRepository.computeCevsenTrackedSlot(bab1, 8000L, 33959L))
        // 11.6s..13.8s -> Yâ Allâh (line 1)
        assertEquals(1, QuranRepository.computeCevsenTrackedSlot(bab1, 12500L, 33959L))
        // 13.8s..23.6s -> 9 short names (lines 2..10)
        assertTrue(QuranRepository.computeCevsenTrackedSlot(bab1, 18500L, 33959L) in 2..10)
        // >= 23.6s -> Sübhâneke refrain (slot 11)
        assertEquals(11, QuranRepository.computeCevsenTrackedSlot(bab1, 25000L, 33959L))

        val bab2 = CevsenBab(
            babNumber = 2,
            arabicLines = List(10) { "يَا سَيِّدَ السَّادَاتِ" },
            translitLines = emptyList(),
            turkishLines = emptyList(),
            duaArabic = bab1.duaArabic,
            duaTranslit = "",
            duaTurkish = ""
        )
        // Bab 2 has no Bismillah: starts immediately at line 0 and enters refrain in last ~9.5s
        assertEquals(0, QuranRepository.computeCevsenTrackedSlot(bab2, 800L, 34272L))
        assertEquals(10, QuranRepository.computeCevsenTrackedSlot(bab2, 26000L, 34272L))
    }

    @Test
    fun cevsenRefrainDiffWordsAndDefaultPageCount() {
        assertTrue(QuranRepository.isCevsenRefrainDiffWord("خَلِّصْنَا"))
        assertTrue(QuranRepository.isCevsenRefrainDiffWord("اَجِرْنَا"))
        assertTrue(QuranRepository.isCevsenRefrainDiffWord("أَجِرْنَا"))
        assertTrue(QuranRepository.isCevsenRefrainDiffWord("نَجِّنَا"))
        assertFalse(QuranRepository.isCevsenRefrainDiffWord("سُبْحَانَكَ"))
        assertFalse(QuranRepository.isCevsenRefrainDiffWord("الْاَمَانَ"))
        assertFalse(QuranRepository.isCevsenRefrainDiffWord("النَّارِ"))
        assertEquals(1, AppPreferences().cevsenBabsPerPage)
        assertEquals(QuranFontStyle.HAMDULLAH, AppPreferences().quranFontStyle)
    }

    @Test
    fun diyanetMushafFontsFormattingAndWordSyncAlignment() {
        // 1) Diyanet resmi hatları sırayla ve isimleriyle tanımlı, Hamdullah varsayılan
        assertEquals(QuranFontStyle.HAMDULLAH, QuranFontStyle.entries.first())
        assertTrue(QuranFontStyle.HAMDULLAH.titleTr.contains("Hamdullah") && QuranFontStyle.HAMDULLAH.titleTr.contains("Diyanet"))
        assertTrue(QuranFontStyle.DIYANET_ABAY.titleTr.contains("Abay") && QuranFontStyle.DIYANET_ABAY.titleTr.contains("Diyanet"))
        assertTrue(QuranFontStyle.DIYANET_LATIF.titleTr.contains("Latif") && QuranFontStyle.DIYANET_LATIF.titleTr.contains("Diyanet"))

        // 2) Ankebût 29:6: Hamdullah doğal Diyanet kodlamasını korur, Abay/Latif/Şehrazat standart Unicode'a çevirir
        val ankebut6 = "وَمَنْ جَاهَدَ فَاِنَّمَا يُجَاهِدُ لِنَفْسِه۪ۜ اِنَّ اللّٰهَ لَغَنِيٌّ عَنِ الْعَالَم۪ينَ"
        val hamd = QuranRepository.formatTurkishMushafArabic(ankebut6, QuranFontStyle.HAMDULLAH)
        assertTrue("Hamdullah çeker U+06EA korumalı", hamd.contains('\u06EA'))
        assertTrue("Hamdullah ط U+06DC korumalı", hamd.contains('\u06DC'))

        for (unicodeFont in listOf(QuranFontStyle.DIYANET_ABAY, QuranFontStyle.DIYANET_LATIF, QuranFontStyle.SCHEHERAZADE)) {
            val mapped = QuranRepository.formatTurkishMushafArabic(ankebut6, unicodeFont)
            assertFalse("${unicodeFont.name} ham U+06EA bırakmamalı", mapped.contains('\u06EA'))
            assertFalse("${unicodeFont.name} ham U+06DC bırakmamalı", mapped.contains('\u06DC'))
            assertTrue("${unicodeFont.name} standart dik esre U+0656 içermeli", mapped.contains('\u0656'))
            assertTrue("${unicodeFont.name} standart ط U+0615 içermeli", mapped.contains('\u0615'))
            assertTrue("${unicodeFont.name} cezm U+0652 korumalı", mapped.contains('\u0652'))
        }

        // Hûd 11:41 İmâle (ۭۙ) standart Unicode fontlarda U+06EA (imâle) olarak korunmalı
        val hud41 = "مَجْرٰۭۙيهَا"
        assertEquals("مَجْرٰ\u06EAيهَا", QuranRepository.formatTurkishMushafArabic(hud41, QuranFontStyle.DIYANET_ABAY))
        assertEquals(hud41, QuranRepository.formatTurkishMushafArabic(hud41, QuranFontStyle.HAMDULLAH))

        // 3) Lafzatullah tespiti Diyanet durak/sekte ekli kelimelerde de çalışmalı
        assertTrue(QuranRepository.isLafzatullahWord("اللّٰهِۜ"))
        assertTrue(QuranRepository.isLafzatullahWord("اللّٰهِؕ"))
        assertTrue(QuranRepository.isLafzatullahWord("لِلّٰهِ"))

        // 4) Diyanet metninde Besmele ayrıysa dahi 2..114 (Tevbe hariç) sure başında hasBism = true dönmeli
        assertTrue(QuranRepository.stripLeadingBismillah(2, 1, "الٓمٓۚ").first)
        assertEquals("الٓمٓۚ", QuranRepository.stripLeadingBismillah(2, 1, "الٓمٓۚ").second)
        assertFalse(QuranRepository.stripLeadingBismillah(9, 1, "بَرَٓاءَةٌ").first)
        assertFalse(QuranRepository.stripLeadingBismillah(2, 2, "ذٰلِكَ").first)

        // 5) Kelime-kelime ses takip eşlemesi: 1->2 bölünme (يَٓا + اَيُّهَا) ve 2->1 birleşme (اِلْ‌يَاس۪ينَ)
        val bakara21Map = listOf(1, 1, 2, 3, 4)
        assertEquals(1, QuranRepository.resolveQdcWordSlot(bakara21Map, 0))
        assertEquals(1, QuranRepository.resolveQdcWordSlot(bakara21Map, 1))
        assertEquals(2, QuranRepository.resolveQdcWordSlot(bakara21Map, 2))
        assertTrue(QuranRepository.matchesActiveWordSlot(1, 1))
        assertFalse(QuranRepository.matchesActiveWordSlot(2, 1))

        val saffat130Map = listOf(1, 2, -3)
        val mergedSlot = QuranRepository.resolveQdcWordSlot(saffat130Map, 2)
        assertEquals(-3, mergedSlot)
        assertTrue(QuranRepository.matchesActiveWordSlot(mergedSlot, 3))
        assertTrue(QuranRepository.matchesActiveWordSlot(mergedSlot, 4))
        assertFalse(QuranRepository.matchesActiveWordSlot(mergedSlot, 2))
    }

    @Test
    fun diyanetSecdeAyahsRegistryIsCompleteAndAccurate() {
        val hanefiCount = QuranRepository.SECDE_AYAH_LIST.count { it.type == SecdeType.DIYANET_HANEFI }
        val shafiiExtraCount = QuranRepository.SECDE_AYAH_LIST.count { it.type == SecdeType.SHAFII_EXTRA }
        assertEquals(14, hanefiCount)
        assertEquals(1, shafiiExtraCount)

        val expectedDiyanet = listOf(
            7 to 206, 13 to 15, 16 to 49, 17 to 107, 19 to 58, 22 to 18, 25 to 60,
            27 to 25, 32 to 15, 38 to 24, 41 to 37, 53 to 62, 84 to 21, 96 to 19
        )
        for ((s, a) in expectedDiyanet) {
            val info = QuranRepository.secdeInfoFor(s, a)
            assertTrue("Expected secde at $s:$a", info != null && info.type == SecdeType.DIYANET_HANEFI)
        }
        assertEquals(SecdeType.SHAFII_EXTRA, QuranRepository.secdeInfoFor(22, 77)?.type)
        assertNull(QuranRepository.secdeInfoFor(1, 1))
        assertNull(QuranRepository.secdeInfoFor(29, 2))
    }

    @Test
    fun knuthPlassLineBreakingBalancesGapsWithoutOverlap() {
        // maxWidth = 500, baseSpace = 16 -> widths: [150, 150, 170, 110, 110, 110, 110] (total 910px)
        // Greedy with strict 16px space: 150 + 16 + 150 + 16 + 170 = 502 > 500 -> breaks after 2 words,
        // leaving a 200px monster river gap on line 1!
        // Knuth-Plass gently compresses line 1 to 15px gaps (470 + 30 = 500) and line 2 to 20px gaps!
        val widths = listOf(150f, 150f, 170f, 110f, 110f, 110f, 110f)
        val tokens = widths.mapIndexed { idx, w ->
            MushafMeasureToken(
                text = "w$idx",
                ayahGlobalNumber = 1,
                word1Based = idx + 1,
                isAllah = false,
                isRosette = false,
                attachToPrevious = false,
                widthPx = w,
                heightPx = 48f,
                baselinePx = 36f
            )
        }
        val paragraph = MushafJustifiedLayout.packJustifiedRtlLines(
            tokens = tokens,
            maxWidthPx = 500f,
            baseSpacePx = 16f,
            minLineHeightPx = 72f,
            justifyFinalLineWhenFull = true
        )
        assertEquals(2, paragraph.lines.size)
        for (line in paragraph.lines) {
            assertEquals(500f, line.tokens.first().rightPx, 0.01f)
            if (line.isJustified) {
                assertEquals(0f, line.tokens.last().leftPx, 0.01f)
            }
            for (k in 0 until line.tokens.lastIndex) {
                val gap = line.tokens[k].leftPx - line.tokens[k + 1].rightPx
                assertTrue("Gap must never collapse/overlap (got $gap)", gap >= 12f)
                assertTrue("Knuth-Plass must avoid extreme river gaps (got $gap)", gap <= 30f)
            }
        }
    }

    @Test
    fun zoomExtremesAvoidTwoWordCanyonAndOversizedOverlap() {
        // Simulate huge zoom (38-40sp) where only 2 short tokens fit before a very wide token:
        // [80, 80, 420] on maxWidth=500 -> line 1 has [80, 80] (<50% width), must NOT stretch into a 340px canyon!
        val tokens = listOf(80f, 80f, 420f).mapIndexed { idx, w ->
            MushafMeasureToken(
                text = "z$idx",
                ayahGlobalNumber = idx + 1,
                word1Based = idx + 1,
                isAllah = false,
                isRosette = false,
                attachToPrevious = false,
                widthPx = w,
                heightPx = 76f,
                baselinePx = 56f
            )
        }
        val paragraph = MushafJustifiedLayout.packJustifiedRtlLines(
            tokens = tokens,
            maxWidthPx = 500f,
            baseSpacePx = 22f,
            minLineHeightPx = 100f,
            justifyFinalLineWhenFull = true
        )
        assertEquals(2, paragraph.lines.size)
        val line0 = paragraph.lines[0]
        assertFalse("Extreme 2-word <50% line should stay flush-right instead of tearing apart", line0.isJustified)
        val gap0 = line0.tokens[0].leftPx - line0.tokens[1].rightPx
        assertTrue("Expected comfortable gap (~27.5px), got $gap0", gap0 in 20f..35f)
        // Oversized cluster at 40sp must never collapse onto left=0 with overlapping tokens
        val oversized = listOf(
            MushafMeasureToken("longword", 1, 1, false, false, false, 470f, 76f, 56f),
            MushafMeasureToken("﴿١﴾", 1, null, false, true, true, 65f, 76f, 56f)
        )
        val overPara = MushafJustifiedLayout.packJustifiedRtlLines(oversized, 500f, 22f, 100f, false)
        assertEquals(1, overPara.lines.size)
        val overLine = overPara.lines[0]
        assertTrue(
            "Attached rosette must stay cleanly to the left of word without overlapping",
            overLine.tokens[1].rightPx <= overLine.tokens[0].leftPx
        )
    }

    @Test
    fun nidaAndShortWordsNeverSplitAcrossLinesAndKeepUniformSpacing() {
        assertTrue(QuranRepository.shouldBindToNextWord("يَا"))
        assertTrue(QuranRepository.shouldBindToNextWord("يَٓا"))
        assertTrue(QuranRepository.shouldBindToNextWord("وَيَا"))
        assertTrue(QuranRepository.shouldBindToNextWord("لَا"))
        assertTrue(QuranRepository.shouldBindToNextWord("مِنْ"))
        assertTrue(QuranRepository.shouldBindToNextWord("ف۪ي"))
        assertFalse(QuranRepository.shouldBindToNextWord("خَالِقُ"))
        assertFalse(QuranRepository.shouldBindToNextWord("الرَّحْمٰنِ"))

        // Simulate Cevşen fıkras: [يَا رَحْمٰنُ ﴿١﴾] [يَا رَح۪يمُ ﴿٢﴾] [يَا خَالِقُ ﴿٣﴾] [يَا رَازِقُ ﴿٤﴾]
        // Width chosen so يَا of fıkra 3 WOULD fit on line 1 if unbound, while خَالِقُ would drop to line 2!
        val fikras = listOf(
            listOf("يَا" to 42f, "رَحْمٰنُ" to 110f, "﴿١﴾" to 44f),
            listOf("يَا" to 42f, "رَح۪يمُ" to 110f, "﴿٢﴾" to 44f),
            listOf("يَا" to 42f, "خَالِقُ" to 115f, "﴿٣﴾" to 44f),
            listOf("يَا" to 42f, "رَازِقُ" to 115f, "﴿٤﴾" to 44f)
        )
        val tokens = ArrayList<MushafMeasureToken>()
        fikras.forEachIndexed { segIdx, items ->
            var bindNext = false
            items.forEachIndexed { itemIdx, (txt, w) ->
                val isRosette = itemIdx == items.lastIndex
                tokens.add(
                    MushafMeasureToken(
                        text = txt,
                        ayahGlobalNumber = segIdx,
                        word1Based = if (!isRosette) itemIdx + 1 else null,
                        isAllah = false,
                        isRosette = isRosette,
                        attachToPrevious = isRosette,
                        widthPx = w,
                        heightPx = 52f,
                        baselinePx = 38f,
                        keepWithPrevious = !isRosette && bindNext
                    )
                )
                bindNext = !isRosette && QuranRepository.shouldBindToNextWord(txt)
            }
        }

        val paragraph = MushafJustifiedLayout.packJustifiedRtlLines(
            tokens = tokens,
            maxWidthPx = 490f,
            baseSpacePx = 16f,
            minLineHeightPx = 80f,
            justifyFinalLineWhenFull = false
        )
        assertEquals(2, paragraph.lines.size)
        // Every fıkra (يَا + name + rosette) MUST remain intact on the SAME line!
        val allPlaced = paragraph.lines.flatMap { it.tokens }
        for (segIdx in fikras.indices) {
            val segLines = allPlaced.filter { it.ayahGlobalNumber == segIdx }.map { it.lineIndex }.distinct()
            assertEquals("Fıkra $segIdx (يَا + isim + gül) satır arasında bölünmemeli", 1, segLines.size)
        }
        // Spacing between يَا and رَحْمٰنُ on justified line 0 must equal spacing between ﴿١﴾ and next يَا!
        val line0 = paragraph.lines[0]
        assertTrue(line0.isJustified)
        val gapYaToName = line0.tokens[0].leftPx - line0.tokens[1].rightPx
        val gapRosetteToNextYa = line0.tokens[2].leftPx - line0.tokens[3].rightPx
        assertEquals("Bound nida gap must match uniform line spacing", gapRosetteToNextYa, gapYaToName, 0.5f)
    }

    @Test
    fun hatimDistributionAndWhatsAppShareCodecRoundTripAndPartialUpdates() {
        val hatim = HatimList(
            id = "h_aile",
            name = "Aile Hatmi",
            note = "Cuma akşamı 21:00 dua",
            completedJuz = setOf(1, 2),
            juzAssignees = mapOf(
                1 to "Ahmet",
                3 to "Ayşe Teyze",
                4 to "Mehmet"
            )
        )
        assertEquals(2, hatim.takenNotDoneCount)
        assertEquals(26, hatim.emptyCount)

        // Full 30-Juz WhatsApp text
        val fullText = HatimShareCodec.formatForWhatsApp(hatim, onlyRemainingEmpty = false)
        assertTrue(fullText.contains("📖 *Aile Hatmi*"))
        assertTrue(fullText.contains("🤲 Niyet: Cuma akşamı 21:00 dua"))
        assertTrue(fullText.contains("2/30 Okundu ✅ • 2 Alındı ⏳ • 26 Boş ⬜"))
        assertTrue(fullText.contains("1. Cüz: Ahmet ✅"))
        assertTrue(fullText.contains("2. Cüz: Okundu ✅"))
        assertTrue(fullText.contains("3. Cüz: Ayşe Teyze ⏳"))
        assertTrue(fullText.contains("5. Cüz: Boş ⬜"))

        // Remaining empty Juz only text
        val remainingOnly = HatimShareCodec.formatForWhatsApp(hatim, onlyRemainingEmpty = true)
        val remainingLines = remainingOnly.lines()
        assertTrue(remainingLines.none { it.startsWith("1. Cüz:") })
        assertTrue(remainingLines.none { it.startsWith("3. Cüz:") })
        assertTrue(remainingLines.any { it == "5. Cüz: Boş ⬜" })
        assertTrue(remainingLines.any { it == "30. Cüz: Boş ⬜" })

        // Partial WhatsApp replies + timestamp/date lines that must be ignored
        val whatsappReply = """
            Saat 21:00 duamız var, tarih 15.05.2027
            3. Cüz: Ayşe Teyze ✅
            5. Cüz: Zeynep aldım
            6) Fatma okudu
            4. Cüz: Boş ⬜
        """.trimIndent()

        val (updated, changedCount) = HatimShareCodec.parseWhatsAppUpdate(hatim, whatsappReply)
        assertEquals(4, changedCount)
        // Untouched Juz 1 & 2 preserved
        assertTrue(1 in updated.completedJuz)
        assertEquals("Ahmet", updated.juzAssignees[1])
        assertTrue(2 in updated.completedJuz)
        // Juz 3 marked done keeping assignee
        assertTrue(3 in updated.completedJuz)
        assertEquals("Ayşe Teyze", updated.juzAssignees[3])
        // Juz 4 explicitly cleared to empty
        assertFalse(4 in updated.completedJuz)
        assertNull(updated.juzAssignees[4])
        // Juz 5 assigned (not yet done) with "aldım" stripped
        assertFalse(5 in updated.completedJuz)
        assertEquals("Zeynep", updated.juzAssignees[5])
        // Juz 6 assigned & marked done via "okudu"
        assertTrue(6 in updated.completedJuz)
        assertEquals("Fatma", updated.juzAssignees[6])
        // Timestamp 21:00 and date 15.05.2027 must NOT falsely touch Juz 21 or 15
        assertNull(updated.juzAssignees[21])
        assertNull(updated.juzAssignees[15])
        assertEquals(1, updated.takenNotDoneCount)
        assertEquals(25, updated.emptyCount)
    }

    @Test
    fun mosqueMapRouteUrlShowsOriginToDestinationWithoutNavigation() {
        val url = com.acavdar.mikat.ui.components.buildMosqueMapRouteUrl(
            originLat = 40.205123,
            originLng = 32.683456,
            destLat = 40.207890,
            destLng = 32.686123
        )
        assertTrue(url.startsWith("https://www.google.com/maps/dir/?api=1"))
        assertTrue(url.contains("origin=40.205123,32.683456"))
        assertTrue(url.contains("destination=40.207890,32.686123"))
        assertTrue(url.contains("travelmode=walking"))
        assertFalse("Must NOT launch turn-by-turn navigation", url.contains("dir_action=navigate"))
    }
}







