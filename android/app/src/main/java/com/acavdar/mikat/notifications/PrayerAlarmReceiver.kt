package com.acavdar.mikat.notifications

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.acavdar.mikat.MainActivity
import com.acavdar.mikat.core.PreferencesStore
import com.acavdar.mikat.core.SoundOption
import com.acavdar.mikat.widget.IkraPrayerWidgetProvider

class PrayerAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val actionType = intent.getStringExtra(PrayerAlarmScheduler.EXTRA_ACTION_TYPE)
            ?: PrayerAlarmScheduler.ACTION_PRAYER_ALERT

        // 1) Cuma veya Namaz Otomatik Sessiz Mod Başlat / Bitir
        if (actionType == PrayerAlarmScheduler.ACTION_SILENT_START) {
            val title = intent.getStringExtra(PrayerAlarmScheduler.EXTRA_TITLE) ?: "İkra — Sessiz Mod"
            val hint = intent.getStringExtra(PrayerAlarmScheduler.EXTRA_SILENT_HINT) ?: "Süre sonunda normale dönecek."
            SilentModeManager.enableSilentMode(context, title, hint)
            return
        }
        if (actionType == PrayerAlarmScheduler.ACTION_SILENT_RESTORE) {
            val hint = intent.getStringExtra(PrayerAlarmScheduler.EXTRA_SILENT_HINT) ?: "Namaz süresi tamamlandı"
            SilentModeManager.restoreNormalMode(context, hint)
            val prefs = PreferencesStore(context).load()
            PrayerAlarmScheduler.scheduleAlarms(context, prefs)
            return
        }

        // 2) Namaz Vakti veya Akıllı Bildirim
        val title = intent.getStringExtra(PrayerAlarmScheduler.EXTRA_TITLE) ?: "İkra — Namaz Vakti"
        val body = intent.getStringExtra(PrayerAlarmScheduler.EXTRA_BODY) ?: "Namaz vakti girdi."
        val notifId = intent.getIntExtra(PrayerAlarmScheduler.EXTRA_NOTIF_ID, 2001)
        val option = runCatching {
            SoundOption.valueOf(
                intent.getStringExtra(PrayerAlarmScheduler.EXTRA_SOUND_OPTION) ?: SoundOption.EZAN_MISHARY_KISA.name
            )
        }.getOrDefault(SoundOption.EZAN_MISHARY_KISA)

        PrayerAlarmScheduler.ensureNotificationChannels(context)

        // Ses dosyası kullanan tüm stüdyo ezanları & yaratıcı tonlar EzanPlayerService ile kesintisiz çalar
        if (option.usesMediaFile) {
            val svcIntent = Intent(context, EzanPlayerService::class.java).apply {
                putExtra(EzanPlayerService.EXTRA_TITLE, title)
                putExtra(EzanPlayerService.EXTRA_BODY, body)
                putExtra(EzanPlayerService.EXTRA_SOUND_OPTION, option.name)
            }
            runCatching { ContextCompat.startForegroundService(context, svcIntent) }
        } else {
            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val contentPi = PendingIntent.getActivity(
                context,
                notifId,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val canNotify = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

            if (canNotify) {
                val notification = NotificationCompat.Builder(context, PrayerAlarmScheduler.channelFor(option))
                    .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                    .setContentTitle(title)
                    .setContentText(body)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setAutoCancel(true)
                    .setContentIntent(contentPi)
                    .build()

                runCatching {
                    NotificationManagerCompat.from(context).notify(notifId, notification)
                }
            }

            if (option == SoundOption.VIBRATE_ONLY) {
                pulseAlertVibration(context)
            }
        }

        // Ertesi gün alarmlarını ve Ana Ekran Widget'ını güncelle
        val prefs = PreferencesStore(context).load()
        PrayerAlarmScheduler.scheduleAlarms(context, prefs)
        IkraPrayerWidgetProvider.updateAllWidgets(context)
    }

    companion object {
        fun pulseAlertVibration(context: Context) {
            runCatching {
                val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                }
                vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 220, 120, 220, 120, 320), -1))
            }
        }
    }
}
