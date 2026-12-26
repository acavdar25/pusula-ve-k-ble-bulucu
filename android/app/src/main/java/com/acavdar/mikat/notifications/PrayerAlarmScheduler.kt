package com.acavdar.mikat.notifications

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.acavdar.mikat.core.AppPreferences
import com.acavdar.mikat.core.PrayerCalculator
import com.acavdar.mikat.core.PrayerKey
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

object PrayerAlarmScheduler {
    const val CHANNEL_ID = "mikat_prayer_channel"
    const val EXTRA_PRAYER_KEY = "extra_prayer_key"
    const val EXTRA_PRAYER_TIME = "extra_prayer_time"
    const val EXTRA_CITY_NAME = "extra_city_name"

    fun ensureNotificationChannel(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val existing = nm.getNotificationChannel(CHANNEL_ID)
        if (existing == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Namaz Vakti Hatırlatıcıları",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Seçilen namaz vakitleri girdiğinde bildirim gönderir."
                enableVibration(true)
            }
            nm.createNotificationChannel(channel)
        }
    }

    /** Bugün kalan ve yarınki aktif vakitler için Android arka plan alarmlarını planlar. */
    fun scheduleAlarms(context: Context, prefs: AppPreferences) {
        ensureNotificationChannel(context)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val zoneId = runCatching { ZoneId.of(prefs.location.timeZoneId) }.getOrDefault(ZoneId.systemDefault())
        val now = ZonedDateTime.now(zoneId)
        val today = now.toLocalDate()

        val todaySchedule = PrayerCalculator.calculateOffline(
            date = today,
            lat = prefs.location.lat,
            lng = prefs.location.lng,
            zoneId = zoneId,
            method = prefs.method,
            asrSchool = prefs.asrSchool
        )
        val tomorrowSchedule = PrayerCalculator.calculateOffline(
            date = today.plusDays(1),
            lat = prefs.location.lat,
            lng = prefs.location.lng,
            zoneId = zoneId,
            method = prefs.method,
            asrSchool = prefs.asrSchool
        )

        for (key in PrayerKey.entries) {
            val reqCode = 1000 + key.ordinal
            if (key !in prefs.enabledAlarms) {
                cancelAlarm(context, alarmManager, reqCode)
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

            val intent = Intent(context, PrayerAlarmReceiver::class.java).apply {
                putExtra(EXTRA_PRAYER_KEY, key.name)
                putExtra(EXTRA_PRAYER_TIME, displayTime)
                putExtra(EXTRA_CITY_NAME, prefs.location.name)
            }
            val pi = PendingIntent.getBroadcast(
                context,
                reqCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            // Doze modunda bile çalışan standart inexact/exact-safe planlama
            runCatching {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    targetZdt.toInstant().toEpochMilli(),
                    pi
                )
            }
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
