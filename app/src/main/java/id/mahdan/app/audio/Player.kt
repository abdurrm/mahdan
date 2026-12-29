package id.mahdan.app.audio

import android.content.Context
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player as MediaPlayer
import androidx.media3.exoplayer.ExoPlayer
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlin.coroutines.coroutineContext

data class PlayerState(
    val playing: Boolean = false,
    val positionMs: Long = 0,
    val speed: Float = 1f,
    val error: String? = null,
)

class Player(context: Context) {
    private val exo = ExoPlayer.Builder(context)
        .setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).build(),
            true,
        )
        .setHandleAudioBecomingNoisy(true)
        .build()
    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    /** Bila terisi, pemutaran berhenti di titik ini (memutar satu potongan catatan). */
    private var stopAtMs: Long? = null
    private var loaded: String? = null

    init {
        exo.addListener(object : MediaPlayer.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) = _state.update { it.copy(playing = isPlaying) }
            override fun onPlayerError(error: PlaybackException) =
                _state.update { it.copy(error = "Rekaman tidak bisa diputar (${error.errorCodeName})") }
        })
    }

    fun load(file: File) {
        if (loaded == file.path) return
        loaded = file.path
        exo.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
        exo.prepare()
    }

    fun toggle() {
        stopAtMs = null
        if (exo.isPlaying) {
            exo.pause()
        } else {
            if (exo.playbackState == MediaPlayer.STATE_ENDED) exo.seekTo(0)
            exo.play()
        }
    }

    fun seekTo(ms: Long) {
        stopAtMs = null
        exo.seekTo(ms.coerceAtLeast(0))
        _state.update { it.copy(positionMs = ms.coerceAtLeast(0)) }
    }

    fun playRange(startMs: Long, endMs: Long) {
        seekTo(startMs)
        stopAtMs = endMs
        exo.play()
    }

    fun setSpeed(speed: Float) {
        exo.setPlaybackSpeed(speed)
        _state.update { it.copy(speed = speed) }
    }

    /** Memperbarui posisi selama layar terlihat. Panggil dari coroutine milik ViewModel. */
    suspend fun trackPosition() {
        while (coroutineContext.isActive) {
            val position = exo.currentPosition
            stopAtMs?.let {
                if (position >= it) {
                    exo.pause()
                    stopAtMs = null
                }
            }
            _state.update { it.copy(positionMs = position) }
            delay(50)
        }
    }

    fun release() = exo.release()
}
