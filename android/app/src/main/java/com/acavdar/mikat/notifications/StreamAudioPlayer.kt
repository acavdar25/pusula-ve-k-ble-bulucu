package com.acavdar.mikat.notifications

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class StreamPlaybackState(
    val activeKey: String? = null,
    val label: String = "",
    val isLoading: Boolean = false,
    val isPlaying: Boolean = false,
    val error: String? = null
)

/**
 * Kur'an-ı Kerim ayet ayet tilaveti ve Cevşen-i Kebir (İshak Danış) çevrimiçi ses akışı için
 * tekil ve temiz yaşam döngülü MediaPlayer yöneticisi.
 */
object StreamAudioPlayer {
    private var mediaPlayer: MediaPlayer? = null
    private var onCompleteCallback: (() -> Unit)? = null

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
        _state.value = StreamPlaybackState(
            activeKey = key,
            label = label,
            isLoading = true,
            isPlaying = false,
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
                        player.start()
                        _state.value = _state.value.copy(isLoading = false, isPlaying = true, error = null)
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
                mp.pause()
                _state.value = _state.value.copy(isPlaying = false)
            } else {
                mp.start()
                _state.value = _state.value.copy(isPlaying = true)
            }
        }
    }

    /**
     * Çalan sesin 0f..1f aralığındaki canlı ilerleme oranını döndürür (kelime takip imleci için).
     */
    fun currentProgress(): Float {
        val mp = mediaPlayer ?: return 0f
        return runCatching {
            val dur = mp.duration
            if (dur <= 0) 0f else (mp.currentPosition.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
        }.getOrDefault(0f)
    }

    private fun releaseOnly() {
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
