package com.acavdar.mikat.notifications

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/**
 * Cuma namazı ve vakit namazları sırasında telefonu otomatik sessize (Rahatsız Etme / Sessiz)
 * alır ve süre dolduğunda önceki zil/ses moduna güvenle geri döndürür.
 */
object SilentModeManager {
    private const val PREF_NAME = "ikra_silent_state"
    private const val KEY_ACTIVE = "silent_active"
    private const val KEY_PREV_RINGER = "prev_ringer_mode"
    private const val KEY_PREV_FILTER = "prev_interruption_filter"
    private const val SILENT_NOTIF_ID = 6101

    fun hasDndPermission(context: Context): Boolean {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return nm.isNotificationPolicyAccessGranted
    }

    fun openDndPermissionSettings(context: Context) {
        runCatching {
            val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun enableSilentMode(context: Context, title: String, restoreHint: String) {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val sp = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

        // Zaten İkra tarafından sessize alınmadıysa önceki durumu yedekle
        if (!sp.getBoolean(KEY_ACTIVE, false)) {
            sp.edit()
                .putBoolean(KEY_ACTIVE, true)
                .putInt(KEY_PREV_RINGER, audio.ringerMode)
                .putInt(KEY_PREV_FILTER, nm.currentInterruptionFilter)
                .apply()
        }

        val applied = runCatching {
            if (nm.isNotificationPolicyAccessGranted) {
                audio.ringerMode = AudioManager.RINGER_MODE_SILENT
                nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALARMS)
                true
            } else {
                // DND izni yoksa en azından titreşim moduna geçmeyi dene
                audio.ringerMode = AudioManager.RINGER_MODE_VIBRATE
                false
            }
        }.getOrDefault(false)

        val body = if (applied) {
            "Telefon sessize alındı. $restoreHint"
        } else {
            "Telefon titreşim moduna alındı (Tam sessiz için Rahatsız Etme izni verin). $restoreHint"
        }
        postSilentStatusNotification(context, title, body)
    }

    fun restoreNormalMode(context: Context, reason: String = "Namaz süresi tamamlandı") {
        val sp = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        if (!sp.getBoolean(KEY_ACTIVE, false)) return

        val prevRinger = sp.getInt(KEY_PREV_RINGER, AudioManager.RINGER_MODE_NORMAL)
        val prevFilter = sp.getInt(KEY_PREV_FILTER, NotificationManager.INTERRUPTION_FILTER_ALL)

        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        runCatching {
            if (nm.isNotificationPolicyAccessGranted) {
                nm.setInterruptionFilter(prevFilter)
            }
            audio.ringerMode = prevRinger
        }

        sp.edit().putBoolean(KEY_ACTIVE, false).apply()
        postSilentStatusNotification(
            context,
            "İkra — Ses Modu Normale Döndü",
            "$reason. Telefonunuz önceki ses ayarına geri alındı."
        )
    }

    private fun postSilentStatusNotification(context: Context, title: String, body: String) {
        PrayerAlarmScheduler.ensureNotificationChannels(context)
        val canNotify = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (!canNotify) return

        val notification = NotificationCompat.Builder(context, PrayerAlarmScheduler.CHANNEL_VIBRATE)
            .setSmallIcon(android.R.drawable.ic_lock_silent_mode)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(SILENT_NOTIF_ID, notification)
        }
    }
}
