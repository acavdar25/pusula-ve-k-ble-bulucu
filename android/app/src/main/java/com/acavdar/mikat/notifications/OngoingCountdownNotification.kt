package com.acavdar.mikat.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.acavdar.mikat.MainActivity
import com.acavdar.mikat.core.*
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Telefonun üst bildirim çubuğunda ve kilit ekranında bir sonraki namaz vaktine
 * kalan süreyi Android'in yerleşik Chronometer geri sayımıyla (sıfır pil tüketimiyle)
 * canlı olarak gösterir.
 */
object OngoingCountdownNotification {
    const val CHANNEL_ONGOING = "ikra_ongoing_countdown"
    private const val NOTIF_ID = 6060

    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL_ONGOING) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ONGOING,
                    "Üst Çubuk Vakit Geri Sayımı",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Telefonun üst bildirim çubuğunda bir sonraki namaz vaktine kalan süreyi sessizce gösterir."
                    setSound(null, null)
                    enableVibration(false)
                    setShowBadge(false)
                }
            )
        }
    }

    fun update(context: Context, prefs: AppPreferences) {
        val nm = NotificationManagerCompat.from(context)
        if (!prefs.ongoingCountdownNotification) {
            runCatching { nm.cancel(NOTIF_ID) }
            return
        }

        val canNotify = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (!canNotify) return

        ensureChannel(context)

        val zoneId = runCatching { ZoneId.of(prefs.location.timeZoneId) }.getOrDefault(ZoneId.systemDefault())
        val nowZdt = ZonedDateTime.now(zoneId)
        val today = nowZdt.toLocalDate()
        val todaySch = PrayerCalculator.calculateOffline(
            date = today,
            lat = prefs.location.lat,
            lng = prefs.location.lng,
            zoneId = zoneId,
            method = prefs.method,
            asrSchool = prefs.asrSchool
        )
        val tomorrowSch = PrayerCalculator.calculateOffline(
            date = today.plusDays(1),
            lat = prefs.location.lat,
            lng = prefs.location.lng,
            zoneId = zoneId,
            method = prefs.method,
            asrSchool = prefs.asrSchool
        )

        var nextKey = PrayerKey.IMSAK
        var nextTimeStr = tomorrowSch.times[PrayerKey.IMSAK]?.formatted ?: "--:--"
        var nextZdt = tomorrowSch.times[PrayerKey.IMSAK]?.let {
            ZonedDateTime.of(today.plusDays(1), LocalTime.of(it.hour, it.minute), zoneId)
        } ?: nowZdt.plusHours(1)

        for (key in PrayerKey.entries) {
            val e = todaySch.times[key] ?: continue
            val candidate = ZonedDateTime.of(today, LocalTime.of(e.hour, e.minute), zoneId)
            if (candidate.isAfter(nowZdt)) {
                nextKey = key
                nextTimeStr = e.formatted
                nextZdt = candidate
                break
            }
        }

        val targetMillis = nextZdt.toInstant().toEpochMilli()
        val lang = prefs.appLanguage
        val prayerLabel = IkraI18n.prayerName(nextKey, lang)
        val title = IkraI18n.pick(
            lang,
            "$prayerLabel ($nextTimeStr) • ${prefs.location.name}",
            "$prayerLabel ($nextTimeStr) • ${prefs.location.name}"
        )
        val appTitle = IkraI18n.appName(lang)
        val subtitle = IkraI18n.pick(
            lang,
            "$appTitle • Bir sonraki vakte kalan süre",
            "$appTitle • Time remaining until next prayer"
        )

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPi = PendingIntent.getActivity(
            context,
            NOTIF_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ONGOING)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setWhen(targetMillis)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openPi)
            .build()

        runCatching { nm.notify(NOTIF_ID, notification) }
    }
}
