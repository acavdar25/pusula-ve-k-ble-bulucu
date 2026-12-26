package com.acavdar.mikat.core

import android.content.Context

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
    )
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

        val alarmStrings = prefs.getStringSet("alarms", null)
        val alarms = if (alarmStrings != null) {
            alarmStrings.mapNotNull { runCatching { PrayerKey.valueOf(it) }.getOrNull() }.toSet()
        } else {
            AppPreferences().enabledAlarms
        }

        return AppPreferences(
            location = location,
            method = method,
            asrSchool = asr,
            useOnlineApi = prefs.getBoolean("online_api", true),
            trueNorthCorrection = prefs.getBoolean("true_north", true),
            hapticFeedback = prefs.getBoolean("haptic", true),
            darkTheme = prefs.getBoolean("dark_theme", false),
            enabledAlarms = alarms
        )
    }

    fun save(p: AppPreferences) {
        prefs.edit()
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
            .apply()
    }
}
