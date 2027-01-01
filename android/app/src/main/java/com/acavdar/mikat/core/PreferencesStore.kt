package com.acavdar.mikat.core

import android.content.Context
import java.time.LocalDate

enum class SoundCategory(val titleTr: String) {
    EZAN_UZUN("5 Vakit İstanbul Makamı (Uzun Ezanlar)"),
    EZAN_HAFIZ_UZUN("Seçkin Hafızlar & Haremeyn (Uzun Ezanlar)"),
    EZAN_KISA("Kısa Ezanlar (Tekbir + Lâ ilâhe illallâh)"),
    CREATIVE_TONE("Yaratıcı & Duygusal Bildirim Sesleri"),
    SYSTEM("Sistem Modları")
}

/**
 * Her vakit ve akıllı bildirimler için bağımsız olarak seçilebilen:
 * - 5 Vakit İstanbul Makamı Stüdyo Uzun Ezanları (Saba, Uşşak, Rast, Segâh, Hicaz)
 * - 7 Seçkin Hafız & Haremeyn Uzun Ezanı (Mişari, Mişari Sabah, Nâsır el-Katâmî, Yâsir ed-Devserî, Mekke, Abdülbâsıt, Vedî el-Yemenî)
 * - 8 Onaylı Kısa Ezan (İstanbul Segâh, Mişari, İslam Subhi, Katâmî, Devserî, Mekke, Abdülbâsıt, Vedî el-Yemenî)
 * - 9 Yaratıcı & Duygusal Bildirim Sesi + 3 Sistem Modu
 */
enum class SoundOption(
    val titleTr: String,
    val shortLabel: String,
    val descTr: String,
    val category: SoundCategory,
    val rawName: String?
) {
    // 1) 5 Vakit İstanbul Makamı Uzun Ezanlar (Onaylı Stüdyo)
    EZAN_IST_SABAH_UZUN("İstanbul Sabah Ezanı (Saba)", "İst. Saba", "Seher vakti Saba makamı • Tam (5:27)", SoundCategory.EZAN_UZUN, "ezan_ist_sabah_uzun"),
    EZAN_IST_OGLE_UZUN("İstanbul Öğle Ezanı (Uşşak)", "İst. Uşşak", "Gün ortası Uşşak makamı • Tam (4:09)", SoundCategory.EZAN_UZUN, "ezan_ist_ogle_uzun"),
    EZAN_IST_IKINDI_UZUN("İstanbul İkindi Ezanı (Rast)", "İst. Rast", "İkindi vakti Rast makamı • Tam (4:16)", SoundCategory.EZAN_UZUN, "ezan_ist_ikindi_uzun"),
    EZAN_IST_AKSAM_UZUN("İstanbul Akşam Ezanı (Segâh)", "İst. Segâh", "Akşam vakti Segâh makamı • Tam (2:24)", SoundCategory.EZAN_UZUN, "ezan_ist_aksam_uzun"),
    EZAN_IST_YATSI_UZUN("İstanbul Yatsı Ezanı (Hicaz)", "İst. Hicaz", "Gece vakti Hicaz makamı • Tam (4:54)", SoundCategory.EZAN_UZUN, "ezan_ist_yatsi_uzun"),

    // 2) Seçkin Hafızlar & Haremeyn Uzun Ezanlar
    EZAN_MISHARY_UZUN("Mişari el-Afâsî (Uzun Ezan)", "Mişari Uzun", "Kuveyt • Çok içten ve duygulu tam ezan (4:13)", SoundCategory.EZAN_HAFIZ_UZUN, "ezan_mishary_uzun"),
    EZAN_MISHARY_SABAH_UZUN("Mişari el-Afâsî Sabah (Uzun)", "Mişari Sabah", "Essalâtü hayrun mine'n-nevm • Tam (4:45)", SoundCategory.EZAN_HAFIZ_UZUN, "ezan_mishary_sabah_uzun"),
    EZAN_QATAMI_UZUN("Nâsır el-Katâmî (Uzun Ezan)", "Katâmî Uzun", "İçli, yalın ve kalbe dokunan okuyuş (2:12)", SoundCategory.EZAN_HAFIZ_UZUN, "ezan_qatami_uzun"),
    EZAN_DOSARI_UZUN("Yâsir ed-Devserî (Uzun Ezan)", "Devserî Uzun", "Kâbe imamı • Derin ve huşulu tam ezan (2:55)", SoundCategory.EZAN_HAFIZ_UZUN, "ezan_dosari_uzun"),
    EZAN_MEKKE_UZUN("Mekke-i Mükerreme • Ali Molla", "Mekke Uzun", "Mescid-i Haram efsane müezzini • Tam (4:00)", SoundCategory.EZAN_HAFIZ_UZUN, "ezan_mekke_uzun"),
    EZAN_ABDULBASIT_UZUN("Abdülbâsıt Abdüssamed (Uzun)", "Abdülbâsıt", "Mısır • Efsanevi içten ve berrak seda (3:07)", SoundCategory.EZAN_HAFIZ_UZUN, "ezan_abdulbasit_uzun"),
    EZAN_WADI_UZUN("Vedî el-Yemenî (Uzun Ezan)", "V. Yemenî", "Huzur veren, içli ve yumuşak okuyuş (3:18)", SoundCategory.EZAN_HAFIZ_UZUN, "ezan_wadi_uzun"),

    // 3) Kısa Ezanlar ("Allâhü Ekber Allâhü Ekber … Lâ ilâhe illallâh")
    EZAN_KISA_MISHARY("Mişari el-Afâsî Kısa Ezan", "Kısa Mişari", "Duygusal stüdyo finali • 25 sn", SoundCategory.EZAN_KISA, "ezan_kisa_mishary"),
    EZAN_KISA_SOBHI("Şeyh İslam Subhi Kısa Ezan", "Kısa İ. Subhi", "Çok içli ve sakin • 23 sn", SoundCategory.EZAN_KISA, "ezan_kisa_sobhi"),
    EZAN_KISA_QATAMI("Nâsır el-Katâmî Kısa Ezan", "Kısa Katâmî", "İçten final tekbiri • 21 sn", SoundCategory.EZAN_KISA, "ezan_kisa_qatami"),
    EZAN_KISA_DOSARI("Yâsir ed-Devserî Kısa Ezan", "Kısa Devserî", "Huşulu Kâbe finali • 33 sn", SoundCategory.EZAN_KISA, "ezan_kisa_dosari"),
    EZAN_KISA_MEKKE("Mekke (Ali Molla) Kısa Ezan", "Kısa Mekke", "Mescid-i Haram finali • 28 sn", SoundCategory.EZAN_KISA, "ezan_kisa_mekke"),
    EZAN_KISA_ABDULBASIT("Abdülbâsıt Kısa Ezan", "Kısa A.Bâsıt", "Efsanevi Mısır finali • 23 sn", SoundCategory.EZAN_KISA, "ezan_kisa_abdulbasit"),
    EZAN_KISA_WADI("Vedî el-Yemenî Kısa Ezan", "Kısa Yemenî", "Sakin ve içli final • 31 sn", SoundCategory.EZAN_KISA, "ezan_kisa_wadi"),
    EZAN_KISA_SEGAH("İstanbul Segâh Kısa Ezan", "Kısa Segâh", "İstanbul makamı • 20 sn", SoundCategory.EZAN_KISA, "ezan_kisa_segah"),

    // 4) Yaratıcı & Duygusal Bildirim Sesleri
    TON_TEKBIR_MISHARY("Mişari Kısa Tekbir", "Mişari Tekbir", "Stüdyo “Allâhü Ekber” çağrısı • 5 sn", SoundCategory.CREATIVE_TONE, "ton_tekbir_mishary"),
    TON_TEKBIR_MEKKE("Kâbe Kısa Tekbir", "Kâbe Tekbir", "Mekke “Allâhü Ekber” çağrısı • 7 sn", SoundCategory.CREATIVE_TONE, "ton_tekbir_mekke"),
    TON_NEY_SABA("Gerçek Türk Neyi (Saba)", "Türk Neyi", "Duygusal stüdyo Saba Ney taksimi • 7 sn", SoundCategory.CREATIVE_TONE, "ton_ney_saba"),
    TON_UD_TAKSIM("Gerçek Türk Udu Taksimi", "Türk Udu", "320 kbps stüdyo Türk Udu • 7 sn", SoundCategory.CREATIVE_TONE, "ton_ud_taksim"),
    TON_KANUN_SEHER("Osmanlı Kanun Arpeji", "Kanun Arpej", "Hicaz makamı zarif mızrap tınısı • 5 sn", SoundCategory.CREATIVE_TONE, "ton_kanun_seher"),
    TON_BENDIR_KANUN("Tasavvuf Bendir & Kanun", "Bendir & Kanun", "Sıcak bendir ritmi ve Rast Kanun • 5 sn", SoundCategory.CREATIVE_TONE, "ton_bendir_kanun"),
    TON_SANTUR_SEHER("Osmanlı Santur (Seher)", "Santur Seher", "Çift telli santur parıltısı • 5 sn", SoundCategory.CREATIVE_TONE, "ton_santur_seher"),
    TON_SU_KASE("Su Damlası & Huzur Kâsesi", "Su & Kâse", "Sakin su damlası ve bakır kâse • 5 sn", SoundCategory.CREATIVE_TONE, "ton_su_kase"),
    TON_SADIRVAN_HUZUR("Avlu Şadırvanı & Kubbe Çanı", "Şadırvan", "Cami avlusu su şırıltısı ve kubbe akoru • 5 sn", SoundCategory.CREATIVE_TONE, "ton_sadirvan_huzur"),

    // 5) Sistem Modları
    SYSTEM_DEFAULT("Telefon Bildirim Sesi", "Telefon Sesi", "Cihazın varsayılan bildirim tonu", SoundCategory.SYSTEM, null),
    VIBRATE_ONLY("Sadece Titreşim", "Titreşim", "Ses çalmadan güçlü titreşimle uyar", SoundCategory.SYSTEM, null),
    SILENT("Sessiz (Görsel Bildirim)", "Sessiz", "Ses ve titreşim olmadan sessiz bildirim", SoundCategory.SYSTEM, null);

    val isLongAdhan: Boolean get() = category == SoundCategory.EZAN_UZUN || category == SoundCategory.EZAN_HAFIZ_UZUN
    val usesMediaFile: Boolean get() = rawName != null

    companion object {
        fun defaultFor(key: PrayerKey): SoundOption = when (key) {
            PrayerKey.IMSAK -> EZAN_IST_SABAH_UZUN
            PrayerKey.GUNES -> TON_NEY_SABA
            PrayerKey.OGLE -> EZAN_IST_OGLE_UZUN
            PrayerKey.IKINDI -> EZAN_IST_IKINDI_UZUN
            PrayerKey.AKSAM -> EZAN_IST_AKSAM_UZUN
            PrayerKey.YATSI -> EZAN_IST_YATSI_UZUN
        }

        val defaultPrayerSounds: Map<PrayerKey, SoundOption> =
            PrayerKey.entries.associateWith { defaultFor(it) }

        /** Akıllı bildirimler (ön uyarı, vakit çıkış, Cuma hatırlatıcısı) için uygun seçenekler */
        val smartAlertChoices: List<SoundOption> = entries.filter {
            it.category == SoundCategory.CREATIVE_TONE || it.category == SoundCategory.SYSTEM
        }
    }
}

enum class AppLanguage(val code: String, val label: String) {
    TR("tr", "Türkçe"),
    EN("en", "English")
}

data class AppPreferences(
    val location: CityLocation = CitiesRepository.defaultCity,
    val method: CalculationMethod = CalculationMethod.DIYANET,
    val asrSchool: AsrSchool = AsrSchool.SHAFI,
    val useOnlineApi: Boolean = true,
    val trueNorthCorrection: Boolean = true,
    val hapticFeedback: Boolean = true,
    val darkTheme: Boolean = false,
    val appLanguage: AppLanguage = AppLanguage.TR,
    val enabledAlarms: Set<PrayerKey> = setOf(
        PrayerKey.IMSAK,
        PrayerKey.OGLE,
        PrayerKey.IKINDI,
        PrayerKey.AKSAM,
        PrayerKey.YATSI
    ),
    val prayerSounds: Map<PrayerKey, SoundOption> = SoundOption.defaultPrayerSounds,
    val smartAlertSound: SoundOption = SoundOption.TON_UD_TAKSIM,
    val preAlertSound: SoundOption = SoundOption.TON_UD_TAKSIM,
    val kerahatExitSound: SoundOption = SoundOption.TON_NEY_SABA,
    val fridayReminderSound: SoundOption = SoundOption.TON_KANUN_SEHER,
    val volumeDownStopsEzan: Boolean = true,
    val preAlertMinutes: Int = 0,
    val kerahatExitAlertEnabled: Boolean = true,
    val fridayReminderEnabled: Boolean = true,
    val autoSilentFridayEnabled: Boolean = false,
    val autoSilentPrayerMinutes: Int = 0,
    val zikirPresetIndex: Int = 0,
    val zikirCount: Int = 0,
    val zikirTarget: Int = 33,
    val zikirTotal: Int = 0,
    val tesbihatMode: Boolean = true,
    val kazaCounts: Map<KazaKey, Int> = KazaKey.entries.associateWith { 0 },
    val kazaDailyGoal: Int = 5,
    val kazaTodayDone: Int = 0,
    val kazaTodayDate: String = LocalDate.now().toString(),
    // v3.0.0–v3.8.0 Kur'an, Hatim, Cevşen, Büyük Cevşen, Esmâ ve Sünnet Oruç tercihleri
    val quranBookmarkSurah: Int = 0,
    val quranBookmarkAyah: Int = 0,
    val quranReadMode: QuranReadMode = QuranReadMode.MUSHAF,
    val quranMealLayout: MealLayoutMode = MealLayoutMode.AYAH_BY_AYAH,
    val quranMealSource: MealSource = MealSource.DIYANET,
    val quranThemeMode: QuranThemeMode = QuranThemeMode.SEPIA,
    val quranFontStyle: QuranFontStyle = QuranFontStyle.DIYANET_ABAY,
    val quranFontSizeSp: Int = 24,
    val quranShowTranslit: Boolean = false,
    val quranReciter: QuranReciter = QuranReciter.ALAFASY,
    val hatimCompletedJuz: Set<Int> = emptySet(),
    val hatimLists: List<HatimList> = listOf(HatimList(id = "default", name = "Benim Hatmim")),
    val cevsenBookmarkBab: Int = 0,
    val cevsenBabsPerPage: Int = 2,
    val buyukCevsenBookmarkSection: String = "",
    val buyukCevsenBookmarkPage: Int = 1,
    val sunnahFastReminder: Boolean = false,
    val ongoingCountdownNotification: Boolean = true,
    val customZikirArabic: String? = null,
    val customZikirTitle: String? = null,
    val customZikirMeaning: String? = null
)

data class HatimList(
    val id: String,
    val name: String,
    val completedJuz: Set<Int> = emptySet()
)

class PreferencesStore(context: Context) {
    private val prefs = context.getSharedPreferences("mikat_prefs_v1", Context.MODE_PRIVATE)

    fun load(): AppPreferences {
        val locName = prefs.getString("loc_name", null)
        val location = if (locName != null) {
            CityLocation(
                name = locName,
                country = prefs.getString("loc_country", "Türkiye") ?: "Türkiye",
                lat = java.lang.Double.longBitsToDouble(
                    prefs.getLong("loc_lat", java.lang.Double.doubleToRawLongBits(CitiesRepository.defaultCity.lat))
                ),
                lng = java.lang.Double.longBitsToDouble(
                    prefs.getLong("loc_lng", java.lang.Double.doubleToRawLongBits(CitiesRepository.defaultCity.lng))
                ),
                timeZoneId = prefs.getString("loc_tz", "Europe/Istanbul") ?: "Europe/Istanbul",
                isGps = prefs.getBoolean("loc_gps", false)
            )
        } else {
            CitiesRepository.defaultCity
        }

        val method = runCatching {
            CalculationMethod.valueOf(prefs.getString("method", CalculationMethod.DIYANET.name)!!)
        }.getOrDefault(CalculationMethod.DIYANET)

        val asr = runCatching {
            AsrSchool.valueOf(prefs.getString("asr", AsrSchool.SHAFI.name)!!)
        }.getOrDefault(AsrSchool.SHAFI)

        val prayerSounds = PrayerKey.entries.associateWith { key ->
            val saved = prefs.getString("sound_v3_${key.name}", null)
            runCatching { SoundOption.valueOf(saved!!) }.getOrDefault(SoundOption.defaultFor(key))
        }

        val smartAlertSound = runCatching {
            SoundOption.valueOf(prefs.getString("smart_alert_sound_v3", SoundOption.TON_UD_TAKSIM.name)!!)
        }.getOrDefault(SoundOption.TON_UD_TAKSIM)
        val preAlertSound = runCatching {
            SoundOption.valueOf(prefs.getString("pre_alert_sound_v3", smartAlertSound.name)!!)
        }.getOrDefault(smartAlertSound)
        val kerahatExitSound = runCatching {
            SoundOption.valueOf(prefs.getString("kerahat_exit_sound_v3", SoundOption.TON_NEY_SABA.name)!!)
        }.getOrDefault(SoundOption.TON_NEY_SABA)
        val fridayReminderSound = runCatching {
            SoundOption.valueOf(prefs.getString("friday_reminder_sound_v3", SoundOption.TON_KANUN_SEHER.name)!!)
        }.getOrDefault(SoundOption.TON_KANUN_SEHER)

        val alarmStrings = prefs.getStringSet("alarms", null)
        val alarms = if (alarmStrings != null) {
            alarmStrings.mapNotNull { runCatching { PrayerKey.valueOf(it) }.getOrNull() }.toSet()
        } else {
            AppPreferences().enabledAlarms
        }

        val todayStr = LocalDate.now().toString()
        val storedKazaDate = prefs.getString("kaza_today_date", todayStr) ?: todayStr
        val kazaTodayDone = if (storedKazaDate == todayStr) prefs.getInt("kaza_today_done", 0) else 0

        val kazaMap = KazaKey.entries.associateWith { key ->
            prefs.getInt("kaza_${key.name}", 0).coerceAtLeast(0)
        }

        val readMode = runCatching {
            QuranReadMode.valueOf(prefs.getString("quran_read_mode", QuranReadMode.MUSHAF.name)!!)
        }.getOrDefault(QuranReadMode.MUSHAF)

        val mealLayout = runCatching {
            MealLayoutMode.valueOf(prefs.getString("quran_meal_layout", MealLayoutMode.AYAH_BY_AYAH.name)!!)
        }.getOrDefault(MealLayoutMode.AYAH_BY_AYAH)

        val mealSource = runCatching {
            MealSource.valueOf(prefs.getString("quran_meal", MealSource.DIYANET.name)!!)
        }.getOrDefault(MealSource.DIYANET)

        val quranTheme = runCatching {
            QuranThemeMode.valueOf(prefs.getString("quran_theme", QuranThemeMode.SEPIA.name)!!)
        }.getOrDefault(QuranThemeMode.SEPIA)

        val quranFontStyle = runCatching {
            QuranFontStyle.valueOf(prefs.getString("quran_font_style", QuranFontStyle.DIYANET_ABAY.name)!!)
        }.getOrDefault(QuranFontStyle.DIYANET_ABAY)

        val reciter = runCatching {
            QuranReciter.valueOf(prefs.getString("quran_reciter", QuranReciter.ALAFASY.name)!!)
        }.getOrDefault(QuranReciter.ALAFASY)

        val hatimSet = (prefs.getStringSet("hatim_juz", emptySet()) ?: emptySet())
            .mapNotNull { it.toIntOrNull() }
            .filter { it in 1..30 }
            .toSet()

        val hatimLists = parseHatimLists(prefs.getString("hatim_lists_json", null), hatimSet)

        val appLang = AppLanguage.TR

        return AppPreferences(
            location = location,
            method = method,
            asrSchool = asr,
            useOnlineApi = prefs.getBoolean("online_api", true),
            trueNorthCorrection = prefs.getBoolean("true_north", true),
            hapticFeedback = prefs.getBoolean("haptic", true),
            darkTheme = prefs.getBoolean("dark_theme", false),
            appLanguage = appLang,
            enabledAlarms = alarms,
            prayerSounds = prayerSounds,
            smartAlertSound = smartAlertSound,
            preAlertSound = preAlertSound,
            kerahatExitSound = kerahatExitSound,
            fridayReminderSound = fridayReminderSound,
            volumeDownStopsEzan = prefs.getBoolean("vol_down_stops_ezan", true),
            preAlertMinutes = prefs.getInt("pre_alert_min", 0),
            kerahatExitAlertEnabled = prefs.getBoolean("kerahat_exit_alert", true),
            fridayReminderEnabled = prefs.getBoolean("friday_reminder", true),
            autoSilentFridayEnabled = prefs.getBoolean("auto_silent_friday", false),
            autoSilentPrayerMinutes = prefs.getInt("auto_silent_prayer_min", 0),
            zikirPresetIndex = prefs.getInt("zikir_preset_idx", 0)
                .coerceIn(0, IslamicContent.zikirPresets.lastIndex),
            zikirCount = prefs.getInt("zikir_count", 0).coerceAtLeast(0),
            zikirTarget = prefs.getInt("zikir_target", 33),
            zikirTotal = prefs.getInt("zikir_total", 0).coerceAtLeast(0),
            tesbihatMode = prefs.getBoolean("tesbihat_mode", true),
            kazaCounts = kazaMap,
            kazaDailyGoal = prefs.getInt("kaza_daily_goal", 5).coerceAtLeast(1),
            kazaTodayDone = kazaTodayDone,
            kazaTodayDate = todayStr,
            quranBookmarkSurah = prefs.getInt("quran_bm_surah", 0).coerceIn(0, 114),
            quranBookmarkAyah = prefs.getInt("quran_bm_ayah", 0).coerceAtLeast(0),
            quranReadMode = readMode,
            quranMealLayout = mealLayout,
            quranMealSource = mealSource,
            quranThemeMode = quranTheme,
            quranFontStyle = quranFontStyle,
            quranFontSizeSp = prefs.getInt("quran_font_sp", 24).coerceIn(16, 40),
            quranShowTranslit = prefs.getBoolean("quran_translit", false),
            quranReciter = reciter,
            hatimCompletedJuz = hatimLists.firstOrNull()?.completedJuz ?: hatimSet,
            hatimLists = hatimLists,
            cevsenBookmarkBab = prefs.getInt("cevsen_bm_bab", 0).coerceIn(0, 101),
            cevsenBabsPerPage = prefs.getInt("cevsen_babs_per_page", 2).let { if (it in listOf(1, 2, 3, 5)) it else 2 },
            buyukCevsenBookmarkSection = prefs.getString("bc_bm_sec", "") ?: "",
            buyukCevsenBookmarkPage = prefs.getInt("bc_bm_page", 1).coerceAtLeast(1),
            sunnahFastReminder = prefs.getBoolean("sunnah_fast_rem", false),
            ongoingCountdownNotification = prefs.getBoolean("ongoing_countdown", true),
            customZikirArabic = prefs.getString("custom_zikir_ar", null),
            customZikirTitle = prefs.getString("custom_zikir_tr", null),
            customZikirMeaning = prefs.getString("custom_zikir_me", null)
        )
    }

    private fun parseHatimLists(rawJson: String?, legacySet: Set<Int>): List<HatimList> {
        if (!rawJson.isNullOrBlank()) {
            val parsed = runCatching {
                val arr = org.json.JSONArray(rawJson)
                val out = ArrayList<HatimList>(arr.length())
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val id = o.optString("id").ifBlank { "hatim_$i" }
                    val name = o.optString("name").ifBlank { "Hatim ${i + 1}" }
                    val jArr = o.optJSONArray("juz")
                    val set = mutableSetOf<Int>()
                    if (jArr != null) {
                        for (k in 0 until jArr.length()) {
                            val n = jArr.optInt(k, -1)
                            if (n in 1..30) set.add(n)
                        }
                    }
                    out.add(HatimList(id = id, name = name, completedJuz = set))
                }
                out
            }.getOrNull()
            if (!parsed.isNullOrEmpty()) return parsed
        }
        return listOf(HatimList(id = "default", name = "Benim Hatmim", completedJuz = legacySet))
    }

    private fun serializeHatimLists(lists: List<HatimList>): String {
        val arr = org.json.JSONArray()
        for (h in lists) {
            val o = org.json.JSONObject()
            o.put("id", h.id)
            o.put("name", h.name)
            val jArr = org.json.JSONArray()
            h.completedJuz.filter { it in 1..30 }.sorted().forEach { jArr.put(it) }
            o.put("juz", jArr)
            arr.put(o)
        }
        return arr.toString()
    }

    fun save(p: AppPreferences) {
        val normalizedLists = p.hatimLists.ifEmpty {
            listOf(HatimList(id = "default", name = "Benim Hatmim", completedJuz = p.hatimCompletedJuz))
        }
        val editor = prefs.edit()
            .putString("loc_name", p.location.name)
            .putString("loc_country", p.location.country)
            .putLong("loc_lat", java.lang.Double.doubleToRawLongBits(p.location.lat))
            .putLong("loc_lng", java.lang.Double.doubleToRawLongBits(p.location.lng))
            .putString("loc_tz", p.location.timeZoneId)
            .putBoolean("loc_gps", p.location.isGps)
            .putString("method", p.method.name)
            .putString("asr", p.asrSchool.name)
            .putBoolean("online_api", p.useOnlineApi)
            .putBoolean("true_north", p.trueNorthCorrection)
            .putBoolean("haptic", p.hapticFeedback)
            .putBoolean("dark_theme", p.darkTheme)
            .putString("app_lang", p.appLanguage.name)
            .putStringSet("alarms", p.enabledAlarms.map { it.name }.toSet())
            .putString("smart_alert_sound_v3", p.smartAlertSound.name)
            .putString("pre_alert_sound_v3", p.preAlertSound.name)
            .putString("kerahat_exit_sound_v3", p.kerahatExitSound.name)
            .putString("friday_reminder_sound_v3", p.fridayReminderSound.name)
            .putBoolean("vol_down_stops_ezan", p.volumeDownStopsEzan)
            .putInt("pre_alert_min", p.preAlertMinutes)
            .putBoolean("kerahat_exit_alert", p.kerahatExitAlertEnabled)
            .putBoolean("friday_reminder", p.fridayReminderEnabled)
            .putBoolean("auto_silent_friday", p.autoSilentFridayEnabled)
            .putInt("auto_silent_prayer_min", p.autoSilentPrayerMinutes)
            .putInt("zikir_preset_idx", p.zikirPresetIndex)
            .putInt("zikir_count", p.zikirCount)
            .putInt("zikir_target", p.zikirTarget)
            .putInt("zikir_total", p.zikirTotal)
            .putBoolean("tesbihat_mode", p.tesbihatMode)
            .putInt("kaza_daily_goal", p.kazaDailyGoal)
            .putInt("kaza_today_done", p.kazaTodayDone)
            .putString("kaza_today_date", p.kazaTodayDate)
            .putInt("quran_bm_surah", p.quranBookmarkSurah)
            .putInt("quran_bm_ayah", p.quranBookmarkAyah)
            .putString("quran_read_mode", p.quranReadMode.name)
            .putString("quran_meal_layout", p.quranMealLayout.name)
            .putString("quran_meal", p.quranMealSource.name)
            .putString("quran_theme", p.quranThemeMode.name)
            .putString("quran_font_style", p.quranFontStyle.name)
            .putInt("quran_font_sp", p.quranFontSizeSp)
            .putBoolean("quran_translit", p.quranShowTranslit)
            .putString("quran_reciter", p.quranReciter.name)
            .putStringSet("hatim_juz", normalizedLists.first().completedJuz.map { it.toString() }.toSet())
            .putString("hatim_lists_json", serializeHatimLists(normalizedLists))
            .putInt("cevsen_bm_bab", p.cevsenBookmarkBab)
            .putInt("cevsen_babs_per_page", p.cevsenBabsPerPage)
            .putString("bc_bm_sec", p.buyukCevsenBookmarkSection)
            .putInt("bc_bm_page", p.buyukCevsenBookmarkPage)
            .putBoolean("sunnah_fast_rem", p.sunnahFastReminder)
            .putBoolean("ongoing_countdown", p.ongoingCountdownNotification)
            .putString("custom_zikir_ar", p.customZikirArabic)
            .putString("custom_zikir_tr", p.customZikirTitle)
            .putString("custom_zikir_me", p.customZikirMeaning)

        for ((k, v) in p.prayerSounds) {
            editor.putString("sound_v3_${k.name}", v.name)
        }
        for ((k, v) in p.kazaCounts) {
            editor.putInt("kaza_${k.name}", v.coerceAtLeast(0))
        }
        editor.apply()
    }
}
