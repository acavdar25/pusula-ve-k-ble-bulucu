package com.acavdar.mikat.notifications

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.acavdar.mikat.MainActivity
import com.acavdar.mikat.R
import com.acavdar.mikat.core.SoundOption
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class EzanLiveState(
    val isPlaying: Boolean = false,
    val title: String = "",
    val soundLabel: String = "",
    val volumeLevel: Float = 1.0f
)

/**
 * Vakit ezanı ve bildirim tonlarını çalan ön-plan servisi.
 * Uygulamayı AÇMADAN doğrudan bildirim çubuğu ve kilit ekranından:
 *  - [🔉 Sesi Kıs]  (%100 -> %65 -> %35 -> %15)
 *  - [⏹ Kapat]     (Ezanı anında susturur)
 *  - [🔊 Sesi Aç]   (%15 -> %35 -> %65 -> %100)
 *  - Bildirimi sola/sağa kaydırarak silme (deleteIntent) -> Ezanı anında susturur
 *  - Donanım ses tuşları -> MediaSession & AudioFocus ile doğrudan çalan ezanın sesini ayarlar
 */
class EzanPlayerService : Service() {

    private var mediaPlayer: MediaPlayer? = null
    private var mediaSession: MediaSession? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var currentTitle: String = "İkra Namaz — Ezan"
    private var currentBody: String = "Namaz vakti girdi."
    private var currentSoundLabel: String = ""
    private var volumeStepIndex: Int = VOLUME_STEPS.lastIndex // 1.0f

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopEzanAndSelf()
                return START_NOT_STICKY
            }
            ACTION_VOL_DOWN -> {
                adjustVolume(-1)
                return START_NOT_STICKY
            }
            ACTION_VOL_UP -> {
                adjustVolume(+1)
                return START_NOT_STICKY
            }
        }

        val title = intent?.getStringExtra(EXTRA_TITLE) ?: "İkra Namaz — Namaz Vakti"
        val body = intent?.getStringExtra(EXTRA_BODY) ?: "Namaz vakti girdi."
        val option = runCatching {
            SoundOption.valueOf(intent?.getStringExtra(EXTRA_SOUND_OPTION) ?: SoundOption.EZAN_IST_SABAH_UZUN.name)
        }.getOrDefault(SoundOption.EZAN_IST_SABAH_UZUN)

        val rawId = resolveRawResource(option)
        if (rawId == null) {
            stopEzanAndSelf()
            return START_NOT_STICKY
        }

        currentTitle = title
        currentBody = body
        currentSoundLabel = option.titleTr
        volumeStepIndex = VOLUME_STEPS.lastIndex

        PrayerAlarmScheduler.ensureNotificationChannels(this)
        setupMediaSession()
        val notification = buildPlayingNotification()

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

    private fun setupMediaSession() {
        releaseMediaSession()
        runCatching {
            val session = MediaSession(this, "IkraEzanSession").apply {
                setCallback(object : MediaSession.Callback() {
                    override fun onStop() = stopEzanAndSelf()
                    override fun onPause() = stopEzanAndSelf()
                })
                setPlaybackState(
                    PlaybackState.Builder()
                        .setActions(PlaybackState.ACTION_STOP or PlaybackState.ACTION_PAUSE)
                        .setState(PlaybackState.STATE_PLAYING, 0L, 1f)
                        .build()
                )
                isActive = true
            }
            mediaSession = session
        }
    }

    private fun releaseMediaSession() {
        mediaSession?.let { s ->
            runCatching {
                s.isActive = false
                s.release()
            }
        }
        mediaSession = null
    }

    private fun adjustVolume(delta: Int) {
        val mp = mediaPlayer ?: return
        volumeStepIndex = (volumeStepIndex + delta).coerceIn(0, VOLUME_STEPS.lastIndex)
        val vol = VOLUME_STEPS[volumeStepIndex]
        runCatching { mp.setVolume(vol, vol) }

        // Sistem alarm akış sesini de hafifçe senkronize et (isteğe bağlı donanım uyumu)
        runCatching {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val dir = if (delta < 0) AudioManager.ADJUST_LOWER else AudioManager.ADJUST_RAISE
            am.adjustStreamVolume(AudioManager.STREAM_ALARM, dir, 0)
        }

        _liveState.value = _liveState.value.copy(volumeLevel = vol)
        refreshNotification()
    }

    private fun refreshNotification() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        runCatching { nm.notify(NOTIF_ID, buildPlayingNotification()) }
    }

    private fun startPlayback(rawResId: Int) {
        releasePlayer()
        runCatching {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(attrs)
                    .build()
                audioFocusRequest = req
                runCatching { am.requestAudioFocus(req) }
            }

            val afd = resources.openRawResourceFd(rawResId) ?: run {
                stopEzanAndSelf()
                return
            }
            val vol = VOLUME_STEPS[volumeStepIndex]
            val mp = MediaPlayer().apply {
                setAudioAttributes(attrs)
                setWakeMode(applicationContext, android.os.PowerManager.PARTIAL_WAKE_LOCK)
                setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                afd.close()
                setOnCompletionListener { stopEzanAndSelf() }
                setOnErrorListener { _, _, _ ->
                    stopEzanAndSelf()
                    true
                }
                prepare()
                setVolume(vol, vol)
                start()
            }
            mediaPlayer = mp
            _liveState.value = EzanLiveState(
                isPlaying = true,
                title = currentTitle,
                soundLabel = currentSoundLabel,
                volumeLevel = vol
            )
            refreshNotification()
        }.onFailure {
            stopEzanAndSelf()
        }
    }

    private fun buildPlayingNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPi = PendingIntent.getActivity(
            this, 5001, openIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopPi = PendingIntent.getService(
            this, 5002,
            Intent(this, EzanPlayerService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val volDownPi = PendingIntent.getService(
            this, 5003,
            Intent(this, EzanPlayerService::class.java).apply { action = ACTION_VOL_DOWN },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val volUpPi = PendingIntent.getService(
            this, 5004,
            Intent(this, EzanPlayerService::class.java).apply { action = ACTION_VOL_UP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val pct = (VOLUME_STEPS[volumeStepIndex] * 100).toInt()
        val detail = "$currentBody • $currentSoundLabel (Ses: %$pct)"

        // Android yerel MediaStyle kullanarak kilit ekranı ve daraltılmış bildirimde bile
        // [Sesi Kıs] [Kapat] [Sesi Aç] butonlarının doğrudan görünmesini sağlıyoruz!
        val builder = Notification.Builder(this, PrayerAlarmScheduler.CHANNEL_CHIME)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(currentTitle)
            .setContentText(detail)
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(false) // Kaydırarak anında kapatılabilir!
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setContentIntent(openPi)
            .setDeleteIntent(stopPi) // Bildirim kaydırılarak silinirse ezan anında susar
            .addAction(
                Notification.Action.Builder(
                    android.graphics.drawable.Icon.createWithResource(this, R.drawable.ic_ezan_vol_down),
                    "Sesi Kıs",
                    volDownPi
                ).build()
            )
            .addAction(
                Notification.Action.Builder(
                    android.graphics.drawable.Icon.createWithResource(this, R.drawable.ic_ezan_stop),
                    "Ezanı Kapat",
                    stopPi
                ).build()
            )
            .addAction(
                Notification.Action.Builder(
                    android.graphics.drawable.Icon.createWithResource(this, R.drawable.ic_ezan_vol_up),
                    "Sesi Aç",
                    volUpPi
                ).build()
            )

        val mediaStyle = Notification.MediaStyle()
            .setShowActionsInCompactView(0, 1, 2)
        mediaSession?.sessionToken?.let { token ->
            mediaStyle.setMediaSession(token)
        }
        builder.setStyle(mediaStyle)

        return builder.build()
    }

    private fun releasePlayer() {
        mediaPlayer?.let { mp ->
            runCatching {
                if (mp.isPlaying) mp.stop()
                mp.release()
            }
        }
        mediaPlayer = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let { req ->
                runCatching {
                    val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
                    am.abandonAudioFocusRequest(req)
                }
            }
            audioFocusRequest = null
        }
    }

    private fun stopEzanAndSelf() {
        releasePlayer()
        releaseMediaSession()
        _liveState.value = EzanLiveState(isPlaying = false)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        releasePlayer()
        releaseMediaSession()
        _liveState.value = EzanLiveState(isPlaying = false)
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.acavdar.mikat.notifications.ACTION_STOP_EZAN"
        const val ACTION_VOL_DOWN = "com.acavdar.mikat.notifications.ACTION_VOL_DOWN_EZAN"
        const val ACTION_VOL_UP = "com.acavdar.mikat.notifications.ACTION_VOL_UP_EZAN"
        const val EXTRA_TITLE = "ezan_title"
        const val EXTRA_BODY = "ezan_body"
        const val EXTRA_SOUND_OPTION = "ezan_sound_option"
        private const val NOTIF_ID = 5050

        private val VOLUME_STEPS = floatArrayOf(0.12f, 0.30f, 0.55f, 0.80f, 1.0f)

        private val _liveState = MutableStateFlow(EzanLiveState())
        val liveState: StateFlow<EzanLiveState> = _liveState.asStateFlow()

        fun sendControlAction(context: Context, action: String) {
            runCatching {
                val intent = Intent(context, EzanPlayerService::class.java).apply { this.action = action }
                context.startService(intent)
            }
        }

        private var previewPlayer: MediaPlayer? = null

        fun resolveRawResource(option: SoundOption): Int? = when (option) {
            SoundOption.EZAN_IST_SABAH_UZUN -> R.raw.ezan_ist_sabah_uzun
            SoundOption.EZAN_IST_OGLE_UZUN -> R.raw.ezan_ist_ogle_uzun
            SoundOption.EZAN_IST_IKINDI_UZUN -> R.raw.ezan_ist_ikindi_uzun
            SoundOption.EZAN_IST_AKSAM_UZUN -> R.raw.ezan_ist_aksam_uzun
            SoundOption.EZAN_IST_YATSI_UZUN -> R.raw.ezan_ist_yatsi_uzun
            SoundOption.EZAN_KISA_SEGAH -> R.raw.ezan_kisa_segah
            SoundOption.EZAN_KISA_MISHARY -> R.raw.ezan_kisa_mishary
            SoundOption.EZAN_KISA_SOBHI -> R.raw.ezan_kisa_sobhi
            SoundOption.TON_TEKBIR_MISHARY -> R.raw.ton_tekbir_mishary
            SoundOption.TON_TEKBIR_MEKKE -> R.raw.ton_tekbir_mekke
            SoundOption.TON_NEY_SABA -> R.raw.ton_ney_saba
            SoundOption.TON_UD_TAKSIM -> R.raw.ton_ud_taksim
            SoundOption.TON_KANUN_SEHER -> R.raw.ton_kanun_seher
            SoundOption.TON_BENDIR_KANUN -> R.raw.ton_bendir_kanun
            SoundOption.TON_SANTUR_SEHER -> R.raw.ton_santur_seher
            SoundOption.TON_SU_KASE -> R.raw.ton_su_kase
            SoundOption.TON_SADIRVAN_HUZUR -> R.raw.ton_sadirvan_huzur
            SoundOption.SYSTEM_DEFAULT, SoundOption.VIBRATE_ONLY, SoundOption.SILENT -> null
        }

        fun playPreview(context: Context, option: SoundOption, onEnded: () -> Unit = {}) {
            stopPreview()
            val rawId = resolveRawResource(option)
            if (rawId != null) {
                runCatching {
                    val afd = context.applicationContext.resources.openRawResourceFd(rawId) ?: run {
                        onEnded()
                        return
                    }
                    val mp = MediaPlayer().apply {
                        setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                                .build()
                        )
                        setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                        afd.close()
                        setOnCompletionListener {
                            stopPreview()
                            onEnded()
                        }
                        setOnErrorListener { _, _, _ ->
                            stopPreview()
                            onEnded()
                            true
                        }
                        prepare()
                        start()
                    }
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
