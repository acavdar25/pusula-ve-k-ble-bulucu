package com.acavdar.mikat.notifications

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.acavdar.mikat.MainActivity
import com.acavdar.mikat.R
import com.acavdar.mikat.core.SoundOption

/**
 * Her vakit ve akıllı bildirim için seçilen yüksek kaliteli stüdyo ezanını veya
 * duygusal bildirim tonunu telefon kilitliyken bile kesintisiz çalan ön-plan servisi.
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
        val body = intent?.getStringExtra(EXTRA_BODY) ?: "Namaz vakti girdi."
        val option = runCatching {
            SoundOption.valueOf(intent?.getStringExtra(EXTRA_SOUND_OPTION) ?: SoundOption.EZAN_MISHARY_KISA.name)
        }.getOrDefault(SoundOption.EZAN_MISHARY_KISA)

        val rawId = resolveRawResource(option)
        if (rawId == null) {
            stopEzanAndSelf()
            return START_NOT_STICKY
        }

        PrayerAlarmScheduler.ensureNotificationChannels(this)
        val notification = buildPlayingNotification(title, "$body • ${option.titleTr}")

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            } else {
                startForeground(NOTIF_ID, notification)
            }
        }

        startPlayback(rawId)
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
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openPi)
            .addAction(android.R.drawable.ic_media_pause, "Sesi Durdur", stopPi)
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
        const val EXTRA_SOUND_OPTION = "ezan_sound_option"
        private const val NOTIF_ID = 5050

        private var previewPlayer: MediaPlayer? = null

        fun resolveRawResource(option: SoundOption): Int? = when (option) {
            SoundOption.EZAN_MISHARY_KISA -> R.raw.ezan_mishary_kisa
            SoundOption.EZAN_MISHARY_UZUN -> R.raw.ezan_mishary_uzun
            SoundOption.EZAN_MEKKE_KISA -> R.raw.ezan_mekke_kisa
            SoundOption.EZAN_MEKKE_UZUN -> R.raw.ezan_mekke_uzun
            SoundOption.EZAN_SOBHI_KISA -> R.raw.ezan_sobhi_kisa
            SoundOption.EZAN_SOBHI_UZUN -> R.raw.ezan_sobhi_uzun
            SoundOption.EZAN_MEDINE_KISA -> R.raw.ezan_medine_kisa
            SoundOption.EZAN_MEDINE_UZUN -> R.raw.ezan_medine_uzun
            SoundOption.EZAN_SABA_KISA -> R.raw.ezan_saba_kisa
            SoundOption.EZAN_SABA_UZUN -> R.raw.ezan_saba_uzun
            SoundOption.EZAN_SEGAH_KISA -> R.raw.ezan_segah_kisa
            SoundOption.EZAN_SEGAH_UZUN -> R.raw.ezan_segah_uzun
            SoundOption.TON_TEKBIR_MISHARY -> R.raw.ton_tekbir_mishary
            SoundOption.TON_TEKBIR_MEKKE -> R.raw.ton_tekbir_mekke
            SoundOption.TON_NEY_SABA -> R.raw.ton_ney_saba
            SoundOption.TON_NEY_SEHER -> R.raw.ton_ney_seher
            SoundOption.TON_KANUN_SEHER -> R.raw.ton_kanun_seher
            SoundOption.TON_SU_KASE -> R.raw.ton_su_kase
            SoundOption.SYSTEM_DEFAULT, SoundOption.VIBRATE_ONLY, SoundOption.SILENT -> null
        }

        fun playPreview(context: Context, option: SoundOption, onEnded: () -> Unit = {}) {
            stopPreview()
            val rawId = resolveRawResource(option)
            if (rawId != null) {
                runCatching {
                    val mp = MediaPlayer.create(context.applicationContext, rawId) ?: run {
                        onEnded()
                        return
                    }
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
                    mp.setOnErrorListener { _, _, _ ->
                        stopPreview()
                        onEnded()
                        true
                    }
                    mp.start()
                    previewPlayer = mp
                }.onFailure { onEnded() }
                return
            }

            when (option) {
                SoundOption.SYSTEM_DEFAULT -> {
                    runCatching {
                        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                        RingtoneManager.getRingtone(context.applicationContext, uri)?.play()
                    }
                    onEnded()
                }
                SoundOption.VIBRATE_ONLY -> {
                    PrayerAlarmReceiver.pulseAlertVibration(context)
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
    }
}
