package id.mahdan.app.audio

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import java.io.File

/** AAC mono 44,1 kHz 96 kbps: sekitar 0,7 MB per menit dan masih jernih untuk menilai makhraj. */
class Recorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var file: File? = null
    private var accumulated = 0L
    private var resumedAt = 0L

    val isActive get() = recorder != null
    var isPaused = false
        private set

    val elapsedMs: Long
        get() = accumulated + if (isActive && !isPaused) SystemClock.elapsedRealtime() - resumedAt else 0

    fun start(target: File) {
        check(recorder == null) { "Perekaman sudah berjalan" }
        @Suppress("DEPRECATION")
        val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else MediaRecorder()
        try {
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioChannels(1)
            r.setAudioSamplingRate(44_100)
            r.setAudioEncodingBitRate(96_000)
            r.setOutputFile(target.path)
            r.prepare()
            r.start()
        } catch (e: Exception) {
            r.release()
            target.delete()
            throw e
        }
        recorder = r
        file = target
        accumulated = 0
        resumedAt = SystemClock.elapsedRealtime()
        isPaused = false
    }

    fun pause() {
        val r = recorder ?: return
        if (isPaused) return
        r.pause()
        accumulated = elapsedMs
        isPaused = true
    }

    fun resume() {
        val r = recorder ?: return
        if (!isPaused) return
        r.resume()
        resumedAt = SystemClock.elapsedRealtime()
        isPaused = false
    }

    /** Kekerasan suara 0..1 sejak pembacaan terakhir. */
    fun level(): Float = if (isPaused) 0f else (recorder?.maxAmplitude ?: 0) / 32_767f

    /** Mengembalikan berkas rekaman, atau null bila terlalu pendek untuk disimpan. */
    fun stop(): File? {
        val r = recorder ?: return null
        val target = file
        accumulated = elapsedMs
        recorder = null
        file = null
        return try {
            r.stop()
            target
        } catch (_: RuntimeException) {
            // MediaRecorder melempar bila belum ada data yang tertulis.
            target?.delete()
            null
        } finally {
            r.release()
        }
    }

    fun discard() {
        stop()?.delete()
    }
}
