package com.acavdar.mikat.notifications

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.acavdar.mikat.MainActivity
import com.acavdar.mikat.R
import com.acavdar.mikat.core.AlarmSoundMode

/**
 * Uzun (86 sn) veya Kısa (11 sn) ezanı telefon kilitliyken bile kesintisiz çalan
 * ve bildirim çubuğunda "Ezanı Durdur" düğmesi sunan Android ön-plan servisi.
 */
class EzanPlayerService : Service() {

    private var mediaPlayer: MediaPlayer? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopEzanAndSelf()
            return START_NOT_STICKY
        }

        val title = intent?.getStringExtra(EXTRA_TITLE) ?: "İkra — Namaz Vakti"
        val body = intent?.getStringExtra(EXTRA_BODY) ?: "Ezan okunuyor..."
        val isLong = intent?.getBooleanExtra(EXTRA_IS_LONG, false) ?: false

        PrayerAlarmScheduler.ensureNotificationChannels(this)
        val notification = buildPlayingNotification(title, body)

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            } else {
                startForeground(NOTIF_ID, notification)
            }
        }

        startPlayback(if (isLong) R.raw.ezan_uzun else R.raw.ezan_kisa)
        return START_NOT_STICKY
    }

    private fun startPlayback(rawResId: Int) {
        releasePlayer()
        runCatching {
            val mp = MediaPlayer.create(this, rawResId) ?: run {
                stopEzanAndSelf()
                return
            }
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            mp.setOnCompletionListener { stopEzanAndSelf() }
            mp.setOnErrorListener { _, _, _ ->
                stopEzanAndSelf()
                true
            }
            mp.start()
            mediaPlayer = mp
        }.onFailure {
            stopEzanAndSelf()
        }
    }

    private fun buildPlayingNotification(title: String, body: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPi = PendingIntent.getActivity(
            this, 5001, openIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, EzanPlayerService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPi = PendingIntent.getService(
            this, 5002, stopIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, PrayerAlarmScheduler.CHANNEL_CHIME)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText(body)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openPi)
            .addAction(android.R.drawable.ic_media_pause, "Ezanı Durdur", stopPi)
            .build()
    }

    private fun releasePlayer() {
        mediaPlayer?.let { mp ->
            runCatching {
                if (mp.isPlaying) mp.stop()
                mp.release()
            }
        }
        mediaPlayer = null
    }

    private fun stopEzanAndSelf() {
        releasePlayer()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        releasePlayer()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.acavdar.mikat.notifications.ACTION_STOP_EZAN"
        const val EXTRA_TITLE = "ezan_title"
        const val EXTRA_BODY = "ezan_body"
        const val EXTRA_IS_LONG = "ezan_is_long"
        private const val NOTIF_ID = 5050

        private var previewPlayer: MediaPlayer? = null

        fun playPreview(context: Context, mode: AlarmSoundMode, onEnded: () -> Unit = {}) {
            stopPreview()
            when (mode) {
                AlarmSoundMode.EZAN_KISA, AlarmSoundMode.EZAN_UZUN -> {
                    val resId = if (mode == AlarmSoundMode.EZAN_UZUN) R.raw.ezan_uzun else R.raw.ezan_kisa
                    runCatching {
                        val mp = MediaPlayer.create(context.applicationContext, resId) ?: return
                        mp.setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                                .build()
                        )
                        mp.setOnCompletionListener {
                            stopPreview()
                            onEnded()
                        }
                        mp.start()
                        previewPlayer = mp
                    }
                }
                AlarmSoundMode.CHIME -> {
                    PrayerAlarmReceiver.playGentleChimeAsync()
                    onEnded()
                }
                else -> onEnded()
            }
        }

        fun stopPreview() {
            previewPlayer?.let { mp ->
                runCatching {
                    if (mp.isPlaying) mp.stop()
                    mp.release()
                }
            }
            previewPlayer = null
        }

        fun isPreviewPlaying(): Boolean = runCatching { previewPlayer?.isPlaying == true }.getOrDefault(false)
    }
}
