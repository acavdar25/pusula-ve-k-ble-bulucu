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

    @Volatile private var currentLoadedUrl: String? = null
    @Volatile private var isPrepared: Boolean = false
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
        startInternal(key = key, label = label, url = url, seekToMs = 0L, onCompleted = onCompleted)
    }

    /**
     * Kesintisiz sure (chapter) ses akışını istenen ayetin milisaniye başlangıcından (seekToMs) başlatır.
     * Aynı sure halihazırda yüklüyse yeniden indirmeden anında o ayete atlar!
     */
    fun playChapterUrl(
        context: Context,
        key: String,
        label: String,
        url: String,
        seekToMs: Long = 0L,
        onCompleted: (() -> Unit)? = null
    ) {
        val mp = mediaPlayer
        if (mp != null && isPrepared && currentLoadedUrl == url && _state.value.activeKey == key) {
            onCompleteCallback = onCompleted
            runCatching {
                val safeSeek = seekToMs.coerceAtLeast(0L)
                if (safeSeek > 0L || mp.currentPosition > 250) {
                    if (mp.isPlaying) mp.pause()
                    _state.value = _state.value.copy(label = label, isLoading = true, isPlaying = false, error = null)
                    mp.setOnSeekCompleteListener { p ->
                        p.setOnSeekCompleteListener(null)
                        if (_state.value.activeKey == key) {
                            if (!p.isPlaying) p.start()
                            startedAtRealtimeMs = SystemClock.elapsedRealtime()
                            _state.value = _state.value.copy(isLoading = false, isPlaying = true, error = null)
                        }
                    }
                    mp.seekTo(safeSeek, MediaPlayer.SEEK_CLOSEST)
                } else {
                    _state.value = _state.value.copy(label = label, isLoading = false, isPlaying = true, error = null)
                    if (!mp.isPlaying) mp.start()
                }
                return
            }
        }
        startInternal(key = key, label = label, url = url, seekToMs = seekToMs, onCompleted = onCompleted)
    }

    fun updateLabel(newLabel: String) {
        val cur = _state.value
        if (cur.activeKey != null && cur.label != newLabel) {
            _state.value = cur.copy(label = newLabel)
        }
    }

    /**
     * Hazır ve çalan tek ayet sesinin 0ms'den başlayan GERÇEK milisaniye konumunu döndürür.
     */
    fun currentPositionMs(): Long {
        val mp = mediaPlayer ?: return -1L
        val st = _state.value
        if (!isPrepared || st.activeKey == null || st.isLoading) return -1L
        val mpPos = runCatching { mp.currentPosition.toLong() }.getOrDefault(-1L)
        val liveElapsed = accumulatedPlayMs + if (st.isPlaying && startedAtRealtimeMs > 0L) {
            (SystemClock.elapsedRealtime() - startedAtRealtimeMs).coerceAtLeast(0L)
        } else 0L
        return if (mpPos >= 0L && kotlin.math.abs(mpPos - liveElapsed) < 1500L) mpPos else liveElapsed
    }

    private fun startInternal(
        key: String,
        label: String,
        url: String,
        seekToMs: Long,
        onCompleted: (() -> Unit)?
    ) {
        stop()
        onCompleteCallback = onCompleted
        currentLoadedUrl = url
        isPrepared = false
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
                        isPrepared = true
                        accumulatedPlayMs = 0L
                        val targetSeek = seekToMs.coerceAtLeast(0L)
                        if (targetSeek > 50L) {
                            player.setOnSeekCompleteListener { p ->
                                p.setOnSeekCompleteListener(null)
                                if (_state.value.activeKey == key) {
                                    startedAtRealtimeMs = SystemClock.elapsedRealtime()
                                    p.start()
                                    _state.value = _state.value.copy(
                                        isLoading = false,
                                        isPlaying = true,
                                        durationMs = dur,
                                        error = null
                                    )
                                }
                            }
                            player.seekTo(targetSeek, MediaPlayer.SEEK_CLOSEST)
                        } else {
                            startedAtRealtimeMs = SystemClock.elapsedRealtime()
                            player.start()
                            _state.value = _state.value.copy(
                                isLoading = false,
                                isPlaying = true,
                                durationMs = dur,
                                error = null
                            )
                        }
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

    private fun releaseOnly() {
        currentLoadedUrl = null
        isPrepared = false
        startedAtRealtimeMs = 0L
        accumulatedPlayMs = 0L
        cachedDurationMs = 0
        mediaPlayer?.let { mp ->
            runCatching {
                mp.setOnSeekCompleteListener(null)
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
