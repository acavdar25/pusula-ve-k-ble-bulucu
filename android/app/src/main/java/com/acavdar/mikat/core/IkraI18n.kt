package com.acavdar.mikat.core

/**
 * Türkçe (TR) ve İngilizce (EN) çok dilli yardımcı fonksiyonlar.
 */
object IkraI18n {
    fun appName(lang: AppLanguage): String =
        if (lang == AppLanguage.EN) "Iqra Salah" else "İkra Namaz"

    fun pick(lang: AppLanguage, tr: String, en: String): String =
        if (lang == AppLanguage.EN) en else tr

    fun prayerName(key: PrayerKey, lang: AppLanguage): String = if (lang == AppLanguage.EN) {
        when (key) {
            PrayerKey.IMSAK -> "Fajr"
            PrayerKey.GUNES -> "Sunrise"
            PrayerKey.OGLE -> "Dhuhr"
            PrayerKey.IKINDI -> "Asr"
            PrayerKey.AKSAM -> "Maghrib"
            PrayerKey.YATSI -> "Isha"
        }
    } else {
        key.titleTr
    }

    fun cardinalName(abbr: String, lang: AppLanguage): String = if (lang == AppLanguage.EN) {
        when (abbr) {
            "K" -> "North"
            "KD" -> "Northeast"
            "D" -> "East"
            "GD" -> "Southeast"
            "G" -> "South"
            "GB" -> "Southwest"
            "B" -> "West"
            "KB" -> "Northwest"
            else -> abbr
        }
    } else {
        when (abbr) {
            "K" -> "Kuzey"
            "KD" -> "Kuzeydoğu"
            "D" -> "Doğu"
            "GD" -> "Güneydoğu"
            "G" -> "Güney"
            "GB" -> "Güneybatı"
            "B" -> "Batı"
            "KB" -> "Kuzeybatı"
            else -> abbr
        }
    }

    fun cardinalAbbr(abbr: String, lang: AppLanguage): String = if (lang == AppLanguage.EN) {
        when (abbr) {
            "K" -> "N"
            "KD" -> "NE"
            "D" -> "E"
            "GD" -> "SE"
            "G" -> "S"
            "GB" -> "SW"
            "B" -> "W"
            "KB" -> "NW"
            else -> abbr
        }
    } else abbr
}
