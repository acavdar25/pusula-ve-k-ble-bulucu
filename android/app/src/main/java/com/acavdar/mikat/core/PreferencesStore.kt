package com.acavdar.mikat.core

import android.content.Context
import java.time.LocalDate

enum class AlarmSoundMode(val titleTr: String, val descTr: String) {
    EZAN_KISA("Kısa Ezan (11 sn)", "Açılış tekbirleri ile kısa ezan sesi"),
    EZAN_UZUN("Uzun Ezan (Tam)", "Tam Ezan-ı Şerif (bildirimden durdurulabilir)"),
    CHIME("Dingin Tını", "Yumuşak melodik vakit uyarısı"),
    DEFAULT("Standart Bildirim", "Telefonun varsayılan bildirim sesi"),
    VIBRATE_ONLY("Sessiz (Sadece Titreşim)", "Ses çalmadan hafif titreşim")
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
    // Gelişmiş alarm ayarları
    val preAlertMinutes: Int = 0, // 0 (Kapalı), 10, 15, 30
    val fridayReminderEnabled: Boolean = true,
    val alarmSoundMode: AlarmSoundMode = AlarmSoundMode.EZAN_KISA,
    // Zikirmatik durumu
    val zikirPresetIndex: Int = 0,
    val zikirCount: Int = 0,
    val zikirTarget: Int = 33,
    val zikirTotal: Int = 0,
    val tesbihatMode: Boolean = true, // 33-33-33 otomatik geçiş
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

        val soundMode = runCatching {
            AlarmSoundMode.valueOf(prefs.getString("alarm_sound_mode", AlarmSoundMode.DEFAULT.name)!!)
        }.getOrDefault(AlarmSoundMode.DEFAULT)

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
            preAlertMinutes = prefs.getInt("pre_alert_min", 0),
            fridayReminderEnabled = prefs.getBoolean("friday_reminder", true),
            alarmSoundMode = soundMode,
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
            .putInt("pre_alert_min", p.preAlertMinutes)
            .putBoolean("friday_reminder", p.fridayReminderEnabled)
            .putString("alarm_sound_mode", p.alarmSoundMode.name)
            .putInt("zikir_preset_idx", p.zikirPresetIndex)
            .putInt("zikir_count", p.zikirCount)
            .putInt("zikir_target", p.zikirTarget)
            .putInt("zikir_total", p.zikirTotal)
            .putBoolean("tesbihat_mode", p.tesbihatMode)
            .putInt("kaza_daily_goal", p.kazaDailyGoal)
            .putInt("kaza_today_done", p.kazaTodayDone)
            .putString("kaza_today_date", p.kazaTodayDate)

        for ((k, v) in p.kazaCounts) {
            editor.putInt("kaza_${k.name}", v.coerceAtLeast(0))
        }
        editor.apply()
    }
}
