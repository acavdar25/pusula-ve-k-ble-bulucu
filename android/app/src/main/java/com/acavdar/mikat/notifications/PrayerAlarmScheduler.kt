package com.acavdar.mikat.notifications

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.acavdar.mikat.core.AlarmSoundMode
import com.acavdar.mikat.core.AppPreferences
import com.acavdar.mikat.core.PrayerCalculator
import com.acavdar.mikat.core.PrayerKey
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

object PrayerAlarmScheduler {
    const val CHANNEL_DEFAULT = "ikra_prayer_default"
    const val CHANNEL_CHIME = "ikra_prayer_chime"
    const val CHANNEL_VIBRATE = "ikra_prayer_vibrate"

    const val EXTRA_TITLE = "extra_title"
    const val EXTRA_BODY = "extra_body"
    const val EXTRA_NOTIF_ID = "extra_notif_id"
    const val EXTRA_SOUND_MODE = "extra_sound_mode"
    const val EXTRA_IS_MAIN_PRAYER = "extra_is_main_prayer"

    fun channelFor(mode: AlarmSoundMode): String = when (mode) {
        AlarmSoundMode.DEFAULT -> CHANNEL_DEFAULT
        AlarmSoundMode.EZAN_KISA, AlarmSoundMode.EZAN_UZUN, AlarmSoundMode.CHIME -> CHANNEL_CHIME
        AlarmSoundMode.VIBRATE_ONLY -> CHANNEL_VIBRATE
    }

    fun ensureNotificationChannels(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (nm.getNotificationChannel(CHANNEL_DEFAULT) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_DEFAULT, "Namaz Vakitleri (Standart)", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Standart bildirim sesiyle namaz vakti ve ön uyarı bildirimleri."
                    enableVibration(true)
                }
            )
        }
        if (nm.getNotificationChannel(CHANNEL_CHIME) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_CHIME, "Namaz Vakitleri (Dingin Tını)", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Uygulama içi dingin tını ile vakit bildirimleri."
                    setSound(null, null) // Yumuşak tını receiver içinde çalınır
                    enableVibration(true)
                }
            )
        }
        if (nm.getNotificationChannel(CHANNEL_VIBRATE) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_VIBRATE, "Namaz Vakitleri (Sadece Titreşim)", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Sessiz mod: yalnızca titreşimli vakit bildirimi."
                    setSound(null, null)
                    enableVibration(true)
                }
            )
        }
    }

    fun scheduleAlarms(context: Context, prefs: AppPreferences) {
        ensureNotificationChannels(context)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val zoneId = runCatching { ZoneId.of(prefs.location.timeZoneId) }.getOrDefault(ZoneId.systemDefault())
        val now = ZonedDateTime.now(zoneId)
        val today = now.toLocalDate()

        val todaySchedule = PrayerCalculator.calculateOffline(
            date = today, lat = prefs.location.lat, lng = prefs.location.lng,
            zoneId = zoneId, method = prefs.method, asrSchool = prefs.asrSchool
        )
        val tomorrowSchedule = PrayerCalculator.calculateOffline(
            date = today.plusDays(1), lat = prefs.location.lat, lng = prefs.location.lng,
            zoneId = zoneId, method = prefs.method, asrSchool = prefs.asrSchool
        )

        // 1) Ana vakit alarmları + Vakit öncesi ön uyarılar (10/15/30 dk kala)
        for (key in PrayerKey.entries) {
            val mainCode = 1000 + key.ordinal
            val preCode = 2000 + key.ordinal

            if (key !in prefs.enabledAlarms) {
                cancelAlarm(context, alarmManager, mainCode)
                cancelAlarm(context, alarmManager, preCode)
                continue
            }

            val todayEntry = todaySchedule.times[key] ?: continue
            var targetZdt = ZonedDateTime.of(today, LocalTime.of(todayEntry.hour, todayEntry.minute), zoneId)
            var displayTime = todayEntry.formatted

            if (!targetZdt.isAfter(now)) {
                val tomEntry = tomorrowSchedule.times[key] ?: continue
                targetZdt = ZonedDateTime.of(today.plusDays(1), LocalTime.of(tomEntry.hour, tomEntry.minute), zoneId)
                displayTime = tomEntry.formatted
            }

            scheduleSingle(
                context = context,
                alarmManager = alarmManager,
                reqCode = mainCode,
                triggerMillis = targetZdt.toInstant().toEpochMilli(),
                title = "İkra — ${key.titleTr} Vakti",
                body = "${prefs.location.name} için ${key.titleTr} vakti girdi ($displayTime).",
                soundMode = prefs.alarmSoundMode,
                isMainPrayer = true
            )

            // Ön uyarı (10 / 15 / 30 dk kala)
            if (prefs.preAlertMinutes > 0) {
                var preZdt = targetZdt.minusMinutes(prefs.preAlertMinutes.toLong())
                if (!preZdt.isAfter(now)) {
                    val tomEntry = tomorrowSchedule.times[key]
                    if (tomEntry != null) {
                        preZdt = ZonedDateTime.of(today.plusDays(1), LocalTime.of(tomEntry.hour, tomEntry.minute), zoneId)
                            .minusMinutes(prefs.preAlertMinutes.toLong())
                    }
                }
                if (preZdt.isAfter(now)) {
                    scheduleSingle(
                        context = context,
                        alarmManager = alarmManager,
                        reqCode = preCode,
                        triggerMillis = preZdt.toInstant().toEpochMilli(),
                        title = "İkra — ${key.titleTr} Vaktine ${prefs.preAlertMinutes} dk Kaldı",
                        body = "${prefs.location.name} • ${key.titleTr} vakti $displayTime.",
                        soundMode = prefs.alarmSoundMode,
                        isMainPrayer = false
                    )
                }
            } else {
                cancelAlarm(context, alarmManager, preCode)
            }
        }

        // 2) Cuma Hatırlatıcısı (Cuma günleri Öğle vaktinden 45 dk önce)
        val fridayCode = 3001
        if (prefs.fridayReminderEnabled) {
            var fridayDate = today
            while (fridayDate.dayOfWeek != DayOfWeek.FRIDAY) {
                fridayDate = fridayDate.plusDays(1)
            }
            val friSchedule = PrayerCalculator.calculateOffline(
                date = fridayDate, lat = prefs.location.lat, lng = prefs.location.lng,
                zoneId = zoneId, method = prefs.method, asrSchool = prefs.asrSchool
            )
            val ogle = friSchedule.times[PrayerKey.OGLE]
            if (ogle != null) {
                var friZdt = ZonedDateTime.of(fridayDate, LocalTime.of(ogle.hour, ogle.minute), zoneId).minusMinutes(45)
                if (!friZdt.isAfter(now)) {
                    val nextFri = fridayDate.plusWeeks(1)
                    val nextSched = PrayerCalculator.calculateOffline(
                        date = nextFri, lat = prefs.location.lat, lng = prefs.location.lng,
                        zoneId = zoneId, method = prefs.method, asrSchool = prefs.asrSchool
                    )
                    val nextOgle = nextSched.times[PrayerKey.OGLE]
                    if (nextOgle != null) {
                        friZdt = ZonedDateTime.of(nextFri, LocalTime.of(nextOgle.hour, nextOgle.minute), zoneId).minusMinutes(45)
                    }
                }
                scheduleSingle(
                    context = context,
                    alarmManager = alarmManager,
                    reqCode = fridayCode,
                    triggerMillis = friZdt.toInstant().toEpochMilli(),
                    title = "Hayırlı Cumalar — İkra",
                    body = "${prefs.location.name} için Cuma namazı vaktine 45 dakika kaldı (${ogle.formatted}).",
                    soundMode = prefs.alarmSoundMode,
                    isMainPrayer = false
                )
            }
        } else {
            cancelAlarm(context, alarmManager, fridayCode)
        }
    }

    private fun scheduleSingle(
        context: Context,
        alarmManager: AlarmManager,
        reqCode: Int,
        triggerMillis: Long,
        title: String,
        body: String,
        soundMode: AlarmSoundMode,
        isMainPrayer: Boolean
    ) {
        val intent = Intent(context, PrayerAlarmReceiver::class.java).apply {
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_BODY, body)
            putExtra(EXTRA_NOTIF_ID, reqCode)
            putExtra(EXTRA_SOUND_MODE, soundMode.name)
            putExtra(EXTRA_IS_MAIN_PRAYER, isMainPrayer)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        runCatching {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pi)
        }
    }

    private fun cancelAlarm(context: Context, alarmManager: AlarmManager, reqCode: Int) {
        val intent = Intent(context, PrayerAlarmReceiver::class.java)
        val pi = PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            alarmManager.cancel(pi)
            pi.cancel()
        }
    }
}
