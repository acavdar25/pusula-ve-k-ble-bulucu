package com.acavdar.mikat.notifications

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class StreamPlaybackState(
    val activeKey: String? = null,
    val label: String = "",
    val isLoading: Boolean = false,
    val isPlaying: Boolean = false,
    val durationMs: Int = 0,
    val error: String? = null
)

/**
 * Kur'an-ı Kerim ayet ayet tilaveti ve Cevşen-i Kebir (İshak Danış) çevrimiçi ses akışı için
 * tekil, güvenilir ve canlı kelime takip ilerlemesi sunan MediaPlayer yöneticisi.
 */
object StreamAudioPlayer {
    private var mediaPlayer: MediaPlayer? = null
    private var onCompleteCallback: (() -> Unit)? = null

    @Volatile private var startedAtRealtimeMs: Long = 0L
    @Volatile private var accumulatedPlayMs: Long = 0L
    @Volatile private var cachedDurationMs: Int = 0

    private val _state = MutableStateFlow(StreamPlaybackState())
    val state: StateFlow<StreamPlaybackState> = _state.asStateFlow()

    fun playUrl(
        context: Context,
        key: String,
        label: String,
        url: String,
        onCompleted: (() -> Unit)? = null
    ) {
        if (_state.value.activeKey == key && _state.value.isPlaying) {
            stop()
            return
        }
        stop()
        onCompleteCallback = onCompleted
        startedAtRealtimeMs = 0L
        accumulatedPlayMs = 0L
        cachedDurationMs = 0
        _state.value = StreamPlaybackState(
            activeKey = key,
            label = label,
            isLoading = true,
            isPlaying = false,
            durationMs = 0,
            error = null
        )

        runCatching {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(url)
                setOnPreparedListener { player ->
                    if (_state.value.activeKey == key) {
                        val dur = runCatching { player.duration }.getOrDefault(0).coerceAtLeast(0)
                        cachedDurationMs = dur
                        accumulatedPlayMs = 0L
                        startedAtRealtimeMs = SystemClock.elapsedRealtime()
                        player.start()
                        _state.value = _state.value.copy(
                            isLoading = false,
                            isPlaying = true,
                            durationMs = dur,
                            error = null
                        )
                    } else {
                        runCatching { player.release() }
                    }
                }
                setOnCompletionListener {
                    val cb = onCompleteCallback
                    releaseOnly()
                    _state.value = StreamPlaybackState()
                    cb?.invoke()
                }
                setOnErrorListener { _, _, _ ->
                    releaseOnly()
                    _state.value = StreamPlaybackState(
                        activeKey = null,
                        label = label,
                        isLoading = false,
                        isPlaying = false,
                        error = "Ses yüklenemedi. İnternet bağlantınızı kontrol edin."
                    )
                    true
                }
                prepareAsync()
            }
            mediaPlayer = mp
        }.onFailure {
            releaseOnly()
            _state.value = StreamPlaybackState(
                error = "Ses oynatıcı başlatılamadı."
            )
        }
    }

    fun togglePauseResume() {
        val mp = mediaPlayer ?: return
        runCatching {
            if (mp.isPlaying) {
                if (startedAtRealtimeMs > 0L) {
                    accumulatedPlayMs += (SystemClock.elapsedRealtime() - startedAtRealtimeMs).coerceAtLeast(0L)
                    startedAtRealtimeMs = 0L
                }
                mp.pause()
                _state.value = _state.value.copy(isPlaying = false)
            } else {
                startedAtRealtimeMs = SystemClock.elapsedRealtime()
                mp.start()
                _state.value = _state.value.copy(isPlaying = true)
            }
        }
    }

    /**
     * Çalan sesin 0f..1f aralığındaki canlı ilerleme oranını döndürür.
     * MediaPlayer streaming MP3'te duration=-1/0 veya gecikmeli currentPosition verirse
     * kesintisiz gerçek zaman (elapsedRealtime) yedeğiyle imlecin akıcı ilerlemesini garanti eder.
     */
    fun currentProgress(estimatedDurationMs: Long = 4500L): Float {
        val mp = mediaPlayer ?: return 0f
        val st = _state.value
        if (st.activeKey == null || st.isLoading) return 0f

        val liveElapsed = accumulatedPlayMs + if (st.isPlaying && startedAtRealtimeMs > 0L) {
            (SystemClock.elapsedRealtime() - startedAtRealtimeMs).coerceAtLeast(0L)
        } else 0L

        val mpDur = runCatching { mp.duration }.getOrDefault(0).let { if (it in 500..180_000) it else cachedDurationMs }
        val mpPos = runCatching { mp.currentPosition }.getOrDefault(-1)

        if (mpDur in 500..180_000) {
            val pos = if (mpPos > 0 && kotlin.math.abs(mpPos.toLong() - liveElapsed) < 2500L) {
                mpPos.toLong()
            } else {
                liveElapsed
            }
            return (pos.toFloat() / mpDur.toFloat()).coerceIn(0f, 0.995f)
        }

        val fallbackDur = estimatedDurationMs.coerceAtLeast(1800L)
        return (liveElapsed.toFloat() / fallbackDur.toFloat()).coerceIn(0f, 0.98f)
    }

    private fun releaseOnly() {
        startedAtRealtimeMs = 0L
        accumulatedPlayMs = 0L
        cachedDurationMs = 0
        mediaPlayer?.let { mp ->
            runCatching {
                if (mp.isPlaying) mp.stop()
                mp.release()
            }
        }
        mediaPlayer = null
    }

    fun stop() {
        onCompleteCallback = null
        releaseOnly()
        _state.value = StreamPlaybackState()
    }
}
