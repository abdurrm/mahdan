package id.mahdan.app.audio

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

const val SPEECH_RATE = 16_000

/** Ruas bacaan di antara dua waqaf. [atPause] salah bila terpaksa dipotong di tengah bacaan. */
data class Segment(val startMs: Long, val endMs: Long, val atPause: Boolean) {
    val durationMs get() = endMs - startMs
}

/**
 * Memotong bacaan di jeda (waqaf). Mesin Muaalem menolak audio di atas 15 detik dan memang
 * mengharapkan potongan di waqaf, karena hukum bacaan di akhir ruas dinilai sebagai berhenti.
 */
class PauseSplitter(
    private val maxMs: Long = 14_500,
    private val minPauseMs: Long = 350,
    private val minSegmentMs: Long = 1_500,
    private val padMs: Long = 150,
) {
    fun split(samples: ShortArray, rate: Int = SPEECH_RATE): List<Segment> {
        val frame = rate * FRAME_MS / 1000
        val levels = DoubleArray(samples.size / frame) { i -> rms(samples, i * frame, frame) }
        if (levels.isEmpty()) return emptyList()

        val sorted = levels.sortedArray()
        val floor = sorted[sorted.size / 10]
        val loud = sorted[(sorted.size * 9 / 10).coerceAtMost(sorted.size - 1)]
        if (loud < SILENCE_RMS) return emptyList()
        // Rekaman tanpa jeda membuat persentil bawah pun berisi suara; batasi ambangnya.
        val threshold = min(floor + (loud - floor) * 0.12, loud * 0.25)

        val totalMs = levels.size * FRAME_MS.toLong()
        val phrases = mutableListOf<LongRange>()
        var start = -1
        var quiet = 0
        for (i in levels.indices) {
            if (levels[i] > threshold) {
                if (start < 0) start = i
                quiet = 0
            } else if (start >= 0 && ++quiet * FRAME_MS >= minPauseMs) {
                phrases += start * FRAME_MS.toLong()..(i - quiet + 1) * FRAME_MS.toLong()
                start = -1
                quiet = 0
            }
        }
        if (start >= 0) phrases += start * FRAME_MS.toLong()..totalMs

        // Ruas yang terlalu pendek sulit dikenali letaknya; gabungkan dengan ruas sebelumnya.
        val merged = mutableListOf<LongRange>()
        for (p in phrases) {
            val prev = merged.lastOrNull()
            val short = p.last - p.first < minSegmentMs || (prev != null && prev.last - prev.first < minSegmentMs)
            if (prev != null && short && p.last - prev.first + 2 * padMs <= maxMs) {
                merged[merged.lastIndex] = prev.first..p.last
            } else {
                merged += p
            }
        }

        return merged.flatMap { p ->
            cut(max(0, p.first - padMs), min(totalMs, p.last + padMs), levels)
        }
    }

    private fun cut(startMs: Long, endMs: Long, levels: DoubleArray): List<Segment> {
        val out = mutableListOf<Segment>()
        var from = startMs
        while (endMs - from > maxMs) {
            val lo = ((from + maxMs * 2 / 3) / FRAME_MS).toInt()
            val hi = ((from + maxMs) / FRAME_MS).toInt().coerceAtMost(levels.size)
            val at = (lo until hi).minBy { levels[it] } * FRAME_MS.toLong()
            out += Segment(from, at, atPause = false)
            from = at
        }
        out += Segment(from, endMs, atPause = true)
        return out
    }

    private fun rms(samples: ShortArray, offset: Int, count: Int): Double {
        var sum = 0.0
        for (i in offset until offset + count) sum += samples[i].toDouble() * samples[i]
        return sqrt(sum / count)
    }

    private companion object {
        const val FRAME_MS = 20
        const val SILENCE_RMS = 60.0
    }
}

fun ShortArray.slice(segment: Segment, rate: Int = SPEECH_RATE): ShortArray {
    val from = (segment.startMs * rate / 1000).toInt().coerceIn(0, size)
    val to = (segment.endMs * rate / 1000).toInt().coerceIn(from, size)
    return copyOfRange(from, to)
}

/** WAV PCM 16-bit mono. */
fun ShortArray.toWav(rate: Int = SPEECH_RATE): ByteArray {
    val dataSize = size * 2
    val buffer = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)
    buffer.put("RIFF".toByteArray()).putInt(36 + dataSize).put("WAVE".toByteArray())
    buffer.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(1)
    buffer.putInt(rate).putInt(rate * 2).putShort(2).putShort(16)
    buffer.put("data".toByteArray()).putInt(dataSize)
    for (s in this) buffer.putShort(s)
    return buffer.array()
}

/** Puncak gelombang 0..100 untuk digambar, dinormalkan ke bagian terkeras. */
fun ShortArray.toPeaks(count: Int): List<Int> {
    if (isEmpty()) return emptyList()
    val bucket = max(1, size / count)
    val peaks = (0 until min(count, size)).map { b ->
        var peak = 0
        for (i in b * bucket until min(size, (b + 1) * bucket)) peak = max(peak, abs(this[i].toInt()))
        peak
    }
    val top = max(1, peaks.max())
    return peaks.map { it * 100 / top }
}

/** Mencampur kanal lalu mengubah laju cuplik dengan interpolasi linear, sepotong demi sepotong. */
class Resampler(private val fromRate: Int, private val channels: Int, private val toRate: Int = SPEECH_RATE) {
    private val out = ByteArrayOutputStream()
    private var consumed = 0L
    private var produced = 0L
    private var last = 0

    fun push(interleaved: ShortArray) {
        for (f in 0 until interleaved.size / channels) {
            var sum = 0
            for (c in 0 until channels) sum += interleaved[f * channels + c]
            val current = sum / channels
            // Cuplikan keluaran ke-n berada di posisi n * fromRate / toRate pada masukan.
            while (produced * fromRate <= consumed * toRate) {
                val position = produced.toDouble() * fromRate / toRate
                val t = position - (consumed - 1)
                val value = if (consumed == 0L) current else (last + (current - last) * t).toInt()
                out.write(value and 0xff)
                out.write(value shr 8 and 0xff)
                produced++
            }
            last = current
            consumed++
        }
    }

    fun finish(): ShortArray {
        val bytes = out.toByteArray()
        val shorts = ShortArray(bytes.size / 2)
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(shorts)
        return shorts
    }
}
