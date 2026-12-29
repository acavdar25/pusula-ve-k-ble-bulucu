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
import com.acavdar.mikat.core.MuezzinVoice

/**
 * Her vakte özel seçilen Kâbe müezzininin Kısa veya Uzun ezanını telefon kilitliyken bile
 * kesintisiz çalan ve bildirimde "Ezanı Durdur" düğmesi sunan Android ön-plan servisi.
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
        val voice = runCatching {
            MuezzinVoice.valueOf(intent?.getStringExtra(EXTRA_VOICE) ?: MuezzinVoice.ALI_MOLLA.name)
        }.getOrDefault(MuezzinVoice.ALI_MOLLA)

        PrayerAlarmScheduler.ensureNotificationChannels(this)
        val notification = buildPlayingNotification(title, "$body • ${voice.fullName}")

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            } else {
                startForeground(NOTIF_ID, notification)
            }
        }

        startPlayback(resolveRawResource(voice, isLong))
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
        const val EXTRA_VOICE = "ezan_voice"
        private const val NOTIF_ID = 5050

        private var previewPlayer: MediaPlayer? = null

        fun resolveRawResource(voice: MuezzinVoice, isLong: Boolean): Int = when (voice) {
            MuezzinVoice.ALI_MOLLA -> if (isLong) R.raw.ezan_sabah_uzun else R.raw.ezan_sabah_kisa
            MuezzinVoice.ABDULLAH_BASNAWI -> if (isLong) R.raw.ezan_ogle_uzun else R.raw.ezan_ogle_kisa
            MuezzinVoice.FARUK_HADRAWI -> if (isLong) R.raw.ezan_ikindi_uzun else R.raw.ezan_ikindi_kisa
            MuezzinVoice.YUNUS_HOCA -> if (isLong) R.raw.ezan_aksam_uzun else R.raw.ezan_aksam_kisa
            MuezzinVoice.ALI_SAKIR -> if (isLong) R.raw.ezan_yatsi_uzun else R.raw.ezan_yatsi_kisa
        }

        fun playPreview(context: Context, voice: MuezzinVoice, mode: AlarmSoundMode, onEnded: () -> Unit = {}) {
            stopPreview()
            when (mode) {
                AlarmSoundMode.EZAN_KISA, AlarmSoundMode.EZAN_UZUN -> {
                    val resId = resolveRawResource(voice, isLong = mode == AlarmSoundMode.EZAN_UZUN)
                    runCatching {
                        val mp = MediaPlayer.create(context.applicationContext, resId) ?: run {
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
                        mp.start()
                        previewPlayer = mp
                    }.onFailure { onEnded() }
                }
                AlarmSoundMode.HICAZ_TONE,
                AlarmSoundMode.CRYSTAL_BELL,
                AlarmSoundMode.CHIME,
                AlarmSoundMode.DEFAULT,
                AlarmSoundMode.VIBRATE_ONLY -> {
                    PrayerAlarmReceiver.playToneAsync(context, mode)
                    onEnded()
                }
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
