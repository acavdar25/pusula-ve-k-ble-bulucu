package com.acavdar.mikat.core

import android.content.Context
import java.time.LocalDate

enum class SoundCategory(val titleTr: String) {
    EZAN_KISA("Kısa Stüdyo Ezanlar (11–24 sn)"),
    EZAN_UZUN("Uzun Stüdyo Ezanlar (Tam)"),
    CREATIVE_TONE("Yaratıcı & Duygusal Bildirim Sesleri"),
    SYSTEM("Sistem Modları")
}

/**
 * Her bir namaz vakti ve akıllı bildirimler için bağımsız olarak seçilebilen
 * kristal netliğinde stüdyo ezanları, gerçek Türk Neyi / Kanun / Huzur Kâsesi tonları ve sistem modları.
 */
enum class SoundOption(
    val titleTr: String,
    val shortLabel: String,
    val descTr: String,
    val category: SoundCategory,
    val rawName: String? // res/raw dosya adı (uzantısız)
) {
    // 1) Kısa Stüdyo Ezanlar
    EZAN_MISHARY_KISA("Mişari el-Afasi (Kısa)", "Mişari (Kısa)", "Duygusal stüdyo Sabah ezanı • 20 sn", SoundCategory.EZAN_KISA, "ezan_mishary_kisa"),
    EZAN_MEKKE_KISA("Mekke Kâbe-i Muazzama (Kısa)", "Mekke (Kısa)", "Mescid-i Haram berrak stüdyo • 21 sn", SoundCategory.EZAN_KISA, "ezan_mekke_kisa"),
    EZAN_SOBHI_KISA("Şeyh İslam Subhi (Kısa)", "İ. Subhi (Kısa)", "Çok içli, kristal netliğinde • 16 sn", SoundCategory.EZAN_KISA, "ezan_sobhi_kisa"),
    EZAN_MEDINE_KISA("Medine Mescid-i Nebevî (Kısa)", "Medine (Kısa)", "Derin kubbe akustiği • 20 sn", SoundCategory.EZAN_KISA, "ezan_medine_kisa"),
    EZAN_SABA_KISA("İstanbul Saba Makamı (Kısa)", "İst. Saba (Kısa)", "Türk stüdyo Sabah makamı • 24 sn", SoundCategory.EZAN_KISA, "ezan_saba_kisa"),
    EZAN_SEGAH_KISA("İstanbul Segâh Makamı (Kısa)", "İst. Segâh (Kısa)", "Türk stüdyo Akşam makamı • 11 sn", SoundCategory.EZAN_KISA, "ezan_segah_kisa"),

    // 2) Uzun Stüdyo Ezanlar (Tam)
    EZAN_MISHARY_UZUN("Mişari el-Afasi (Tam Ezan)", "Mişari (Tam)", "Duygusal tam stüdyo Sabah ezanı", SoundCategory.EZAN_UZUN, "ezan_mishary_uzun"),
    EZAN_MEKKE_UZUN("Mekke Kâbe-i Muazzama (Tam)", "Mekke (Tam)", "Mescid-i Haram tam stüdyo ezanı", SoundCategory.EZAN_UZUN, "ezan_mekke_uzun"),
    EZAN_SOBHI_UZUN("Şeyh İslam Subhi (Tam Ezan)", "İ. Subhi (Tam)", "Çok duygusal tam stüdyo ezanı", SoundCategory.EZAN_UZUN, "ezan_sobhi_uzun"),
    EZAN_MEDINE_UZUN("Medine Mescid-i Nebevî (Tam)", "Medine (Tam)", "Mescid-i Nebevî tam stüdyo ezanı", SoundCategory.EZAN_UZUN, "ezan_medine_uzun"),
    EZAN_SABA_UZUN("İstanbul Saba Makamı (Tam)", "İst. Saba (Tam)", "Türk stüdyo tam Sabah ezanı", SoundCategory.EZAN_UZUN, "ezan_saba_uzun"),
    EZAN_SEGAH_UZUN("İstanbul Segâh Makamı (Tam)", "İst. Segâh (Tam)", "Türk stüdyo tam Akşam ezanı", SoundCategory.EZAN_UZUN, "ezan_segah_uzun"),

    // 3) Yaratıcı & Duygusal Bildirim Sesleri
    TON_TEKBIR_MISHARY("Mişari Kısa Tekbir", "Mişari Tekbir", "Stüdyo “Allahu Ekber” çağrısı • 5 sn", SoundCategory.CREATIVE_TONE, "ton_tekbir_mishary"),
    TON_TEKBIR_MEKKE("Kâbe Kısa Tekbir", "Kâbe Tekbir", "Mekke “Allahu Ekber” çağrısı • 7 sn", SoundCategory.CREATIVE_TONE, "ton_tekbir_mekke"),
    TON_NEY_SABA("Gerçek Türk Neyi (Saba)", "Türk Neyi", "Duygusal stüdyo Saba Ney taksimi • 7 sn", SoundCategory.CREATIVE_TONE, "ton_ney_saba"),
    TON_NEY_SEHER("Gerçek Türk Neyi (Seher)", "Seher Neyi", "Huzurlu seher vakti Ney tınısı • 6 sn", SoundCategory.CREATIVE_TONE, "ton_ney_seher"),
    TON_KANUN_SEHER("Osmanlı Kanun / Ud Arpeji", "Kanun Arpej", "Hicaz makamı zarif mızrap tınısı • 5 sn", SoundCategory.CREATIVE_TONE, "ton_kanun_seher"),
    TON_SU_KASE("Su Damlası & Huzur Kâsesi", "Su & Kâse", "Sakin su damlası ve bakır kâse • 5 sn", SoundCategory.CREATIVE_TONE, "ton_su_kase"),

    // 4) Sistem Modları
    SYSTEM_DEFAULT("Telefon Bildirim Sesi", "Telefon Sesi", "Cihazın varsayılan bildirim tonu", SoundCategory.SYSTEM, null),
    VIBRATE_ONLY("Sadece Titreşim", "Titreşim", "Ses çalmadan güçlü titreşimle uyar", SoundCategory.SYSTEM, null),
    SILENT("Sessiz (Görsel Bildirim)", "Sessiz", "Ses ve titreşim olmadan sessiz bildirim", SoundCategory.SYSTEM, null);

    val isLongAdhan: Boolean get() = category == SoundCategory.EZAN_UZUN
    val usesMediaFile: Boolean get() = rawName != null

    fun toShortVariant(): SoundOption = when (this) {
        EZAN_MISHARY_UZUN -> EZAN_MISHARY_KISA
        EZAN_MEKKE_UZUN -> EZAN_MEKKE_KISA
        EZAN_SOBHI_UZUN -> EZAN_SOBHI_KISA
        EZAN_MEDINE_UZUN -> EZAN_MEDINE_KISA
        EZAN_SABA_UZUN -> EZAN_SABA_KISA
        EZAN_SEGAH_UZUN -> EZAN_SEGAH_KISA
        else -> this
    }

    fun toLongVariant(): SoundOption = when (this) {
        EZAN_MISHARY_KISA -> EZAN_MISHARY_UZUN
        EZAN_MEKKE_KISA -> EZAN_MEKKE_UZUN
        EZAN_SOBHI_KISA -> EZAN_SOBHI_UZUN
        EZAN_MEDINE_KISA -> EZAN_MEDINE_UZUN
        EZAN_SABA_KISA -> EZAN_SABA_UZUN
        EZAN_SEGAH_KISA -> EZAN_SEGAH_UZUN
        else -> this
    }

    companion object {
        fun defaultFor(key: PrayerKey): SoundOption = when (key) {
            PrayerKey.IMSAK -> EZAN_MISHARY_KISA
            PrayerKey.GUNES -> TON_NEY_SEHER
            PrayerKey.OGLE -> EZAN_MEKKE_KISA
            PrayerKey.IKINDI -> EZAN_SOBHI_KISA
            PrayerKey.AKSAM -> EZAN_SEGAH_KISA
            PrayerKey.YATSI -> EZAN_MEDINE_KISA
        }

        val defaultPrayerSounds: Map<PrayerKey, SoundOption> =
            PrayerKey.entries.associateWith { defaultFor(it) }

        /** Akıllı bildirimler (ön uyarı, vakit çıkış, Cuma hatırlatıcısı) için uygun seçenekler */
        val smartAlertChoices: List<SoundOption> = entries.filter {
            it.category == SoundCategory.CREATIVE_TONE || it.category == SoundCategory.SYSTEM
        }
    }
}

data class AppPreferences(
    val location: CityLocation = CitiesRepository.defaultCity,
    val method: CalculationMethod = CalculationMethod.DIYANET,
    val asrSchool: AsrSchool = AsrSchool.SHAFI,
    val useOnlineApi: Boolean = true,
    val trueNorthCorrection: Boolean = true,
    val hapticFeedback: Boolean = true,
    val darkTheme: Boolean = false,
    val enabledAlarms: Set<PrayerKey> = setOf(
        PrayerKey.IMSAK,
        PrayerKey.OGLE,
        PrayerKey.IKINDI,
        PrayerKey.AKSAM,
        PrayerKey.YATSI
    ),
    // Her vakit için bağımsız ses/ezan seçimi + Akıllı bildirimler için ayrı ses seçimi
    val prayerSounds: Map<PrayerKey, SoundOption> = SoundOption.defaultPrayerSounds,
    val smartAlertSound: SoundOption = SoundOption.TON_NEY_SABA,
    // Akıllı bildirim & otomatik sessiz mod ayarları
    val preAlertMinutes: Int = 0, // 0 (Kapalı), 10, 15, 30
    val kerahatExitAlertEnabled: Boolean = true, // Vakit çıkmasına 20 dk kala uyar
    val fridayReminderEnabled: Boolean = true,
    val autoSilentFridayEnabled: Boolean = false, // Cuma Öğleden 15 dk önce sessize al, 60 dk sonra aç
    val autoSilentPrayerMinutes: Int = 0, // 0 (Kapalı), 15, 20, 30 dk
    // Zikirmatik durumu
    val zikirPresetIndex: Int = 0,
    val zikirCount: Int = 0,
    val zikirTarget: Int = 33,
    val zikirTotal: Int = 0,
    val tesbihatMode: Boolean = true,
    // Kaza namazı takibi
    val kazaCounts: Map<KazaKey, Int> = KazaKey.entries.associateWith { 0 },
    val kazaDailyGoal: Int = 5,
    val kazaTodayDone: Int = 0,
    val kazaTodayDate: String = LocalDate.now().toString()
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
            val saved = prefs.getString("sound_v2_${key.name}", null)
            runCatching { SoundOption.valueOf(saved!!) }.getOrDefault(SoundOption.defaultFor(key))
        }

        val smartAlertSound = runCatching {
            SoundOption.valueOf(prefs.getString("smart_alert_sound_v2", SoundOption.TON_NEY_SABA.name)!!)
        }.getOrDefault(SoundOption.TON_NEY_SABA)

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

        return AppPreferences(
            location = location,
            method = method,
            asrSchool = asr,
            useOnlineApi = prefs.getBoolean("online_api", true),
            trueNorthCorrection = prefs.getBoolean("true_north", true),
            hapticFeedback = prefs.getBoolean("haptic", true),
            darkTheme = prefs.getBoolean("dark_theme", false),
            enabledAlarms = alarms,
            prayerSounds = prayerSounds,
            smartAlertSound = smartAlertSound,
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
            kazaTodayDate = todayStr
        )
    }

    fun save(p: AppPreferences) {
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
            .putStringSet("alarms", p.enabledAlarms.map { it.name }.toSet())
            .putString("smart_alert_sound_v2", p.smartAlertSound.name)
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

        for ((k, v) in p.prayerSounds) {
            editor.putString("sound_v2_${k.name}", v.name)
        }
        for ((k, v) in p.kazaCounts) {
            editor.putInt("kaza_${k.name}", v.coerceAtLeast(0))
        }
        editor.apply()
    }
}
