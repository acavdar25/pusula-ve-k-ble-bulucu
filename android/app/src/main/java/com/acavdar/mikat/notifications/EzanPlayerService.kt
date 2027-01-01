package com.acavdar.mikat.notifications

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.database.ContentObserver
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import androidx.core.app.NotificationCompat
import com.acavdar.mikat.MainActivity
import com.acavdar.mikat.R
import com.acavdar.mikat.core.PreferencesStore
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
 * Uygulamayı AÇMADAN doğrudan bildirim çubuğu, kilit ekranı ve donanım tuşlarından:
 *  - Telefonun Ses Kısma (-) tuşuna 1 kez basmak -> ezanı anında susturur ve ses seviyesini korur
 *  - [🔉 Sesi Kıs] / [⏹ Ezanı Kapat] / [🔊 Sesi Aç] bildirim düğmeleri
 *  - Bildirimi sola/sağa kaydırarak silme (deleteIntent) -> Ezanı anında susturur
 */
class EzanPlayerService : Service() {

    private var mediaPlayer: MediaPlayer? = null
    private var mediaSession: MediaSession? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var volumeReceiver: BroadcastReceiver? = null
    private var volumeObserver: ContentObserver? = null
    private var trackedAlarmVol: Int = -1
    private var trackedMusicVol: Int = -1
    private var trackedRingVol: Int = -1
    private var ignoreVolumeEventsUntilMs: Long = 0L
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
        registerVolumeDownWatchers()
        return START_NOT_STICKY
    }

    private fun registerVolumeDownWatchers() {
        unregisterVolumeDownWatchers()
        val enabled = runCatching { PreferencesStore(this).load().volumeDownStopsEzan }.getOrDefault(true)
        if (!enabled) return
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        trackedAlarmVol = am.getStreamVolume(AudioManager.STREAM_ALARM)
        trackedMusicVol = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        trackedRingVol = am.getStreamVolume(AudioManager.STREAM_RING)
        ignoreVolumeEventsUntilMs = System.currentTimeMillis() + 350L

        val checkDownAndStop: () -> Unit = {
            if (System.currentTimeMillis() >= ignoreVolumeEventsUntilMs && mediaPlayer != null) {
                val curAlarm = am.getStreamVolume(AudioManager.STREAM_ALARM)
                val curMusic = am.getStreamVolume(AudioManager.STREAM_MUSIC)
                val curRing = am.getStreamVolume(AudioManager.STREAM_RING)
                val loweredStream = when {
                    trackedAlarmVol >= 0 && curAlarm < trackedAlarmVol -> AudioManager.STREAM_ALARM to trackedAlarmVol
                    trackedMusicVol >= 0 && curMusic < trackedMusicVol -> AudioManager.STREAM_MUSIC to trackedMusicVol
                    trackedRingVol >= 0 && curRing < trackedRingVol -> AudioManager.STREAM_RING to trackedRingVol
                    else -> null
                }
                if (loweredStream != null) {
                    // Telefonun alarm/medya ses seviyesini bozmadan eski haline geri al ve ezanı anında sustur!
                    ignoreVolumeEventsUntilMs = System.currentTimeMillis() + 800L
                    runCatching { am.setStreamVolume(loweredStream.first, loweredStream.second, 0) }
                    stopEzanAndSelf()
                } else {
                    // Ses açma (+) tuşuna basıldıysa yeni yüksek seviyeyi izle, ezan devam etsin
                    trackedAlarmVol = curAlarm
                    trackedMusicVol = curMusic
                    trackedRingVol = curRing
                }
            }
        }

        runCatching {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(ctx: Context?, intent: Intent?) {
                    checkDownAndStop()
                }
            }
            val filter = IntentFilter("android.media.VOLUME_CHANGED_ACTION")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                registerReceiver(receiver, filter)
            }
            volumeReceiver = receiver
        }

        runCatching {
            val obs = object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    checkDownAndStop()
                }
            }
            contentResolver.registerContentObserver(Settings.System.CONTENT_URI, true, obs)
            volumeObserver = obs
        }
    }

    private fun unregisterVolumeDownWatchers() {
        volumeReceiver?.let { r -> runCatching { unregisterReceiver(r) } }
        volumeReceiver = null
        volumeObserver?.let { o -> runCatching { contentResolver.unregisterContentObserver(o) } }
        volumeObserver = null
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

        // Bildirim düğmesinden ses kısma yapılırken donanım tuşu susturucusunu tetikleme
        ignoreVolumeEventsUntilMs = System.currentTimeMillis() + 600L
        runCatching {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val dir = if (delta < 0) AudioManager.ADJUST_LOWER else AudioManager.ADJUST_RAISE
            am.adjustStreamVolume(AudioManager.STREAM_ALARM, dir, 0)
            trackedAlarmVol = am.getStreamVolume(AudioManager.STREAM_ALARM)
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
        unregisterVolumeDownWatchers()
        releasePlayer()
        releaseMediaSession()
        _liveState.value = EzanLiveState(isPlaying = false)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        unregisterVolumeDownWatchers()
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
            SoundOption.EZAN_MISHARY_UZUN -> R.raw.ezan_mishary_uzun
            SoundOption.EZAN_MISHARY_SABAH_UZUN -> R.raw.ezan_mishary_sabah_uzun
            SoundOption.EZAN_QATAMI_UZUN -> R.raw.ezan_qatami_uzun
            SoundOption.EZAN_DOSARI_UZUN -> R.raw.ezan_dosari_uzun
            SoundOption.EZAN_MEKKE_UZUN -> R.raw.ezan_mekke_uzun
            SoundOption.EZAN_ABDULBASIT_UZUN -> R.raw.ezan_abdulbasit_uzun
            SoundOption.EZAN_WADI_UZUN -> R.raw.ezan_wadi_uzun
            SoundOption.EZAN_KISA_MISHARY -> R.raw.ezan_kisa_mishary
            SoundOption.EZAN_KISA_SOBHI -> R.raw.ezan_kisa_sobhi
            SoundOption.EZAN_KISA_QATAMI -> R.raw.ezan_kisa_qatami
            SoundOption.EZAN_KISA_DOSARI -> R.raw.ezan_kisa_dosari
            SoundOption.EZAN_KISA_MEKKE -> R.raw.ezan_kisa_mekke
            SoundOption.EZAN_KISA_ABDULBASIT -> R.raw.ezan_kisa_abdulbasit
            SoundOption.EZAN_KISA_WADI -> R.raw.ezan_kisa_wadi
            SoundOption.EZAN_KISA_SEGAH -> R.raw.ezan_kisa_segah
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
