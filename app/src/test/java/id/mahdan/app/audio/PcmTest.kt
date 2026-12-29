package id.mahdan.app.audio

import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PcmTest {
    private val random = Random(7)

    /** Nada sebagai bacaan, derau pelan sebagai jeda. Panjang dalam milidetik. */
    private fun audio(vararg parts: Pair<Boolean, Int>): ShortArray = parts.flatMap { (voiced, ms) ->
        List(ms * SPEECH_RATE / 1000) { i ->
            val noise = random.nextGaussian() * 40
            val voice = if (voiced) 8_000 * sin(2 * PI * 220 * i / SPEECH_RATE) else 0.0
            (voice + noise).toInt().toShort()
        }
    }.toShortArray()

    @Test
    fun `memotong di waqaf`() {
        val segments = PauseSplitter().split(audio(true to 5_000, false to 800, true to 6_000, false to 600, true to 4_000))
        assertEquals(3, segments.size)
        assertTrue(segments.all { it.atPause })
        assertEquals(5_150.0, segments[0].endMs.toDouble(), 60.0)
        assertEquals(5_650.0, segments[1].startMs.toDouble(), 60.0)
    }

    @Test
    fun `ruas tidak pernah melewati batas mesin`() {
        val segments = PauseSplitter().split(audio(true to 40_000))
        assertTrue(segments.size >= 3)
        assertTrue(segments.all { it.durationMs <= 14_500 })
        assertEquals(0L, segments.first().startMs)
        segments.zipWithNext { a, b -> assertEquals("tidak ada bacaan yang hilang", a.endMs, b.startMs) }
        assertTrue(segments.dropLast(1).none { it.atPause })
    }

    @Test
    fun `jeda pendek tidak dianggap waqaf`() {
        assertEquals(1, PauseSplitter().split(audio(true to 3_000, false to 200, true to 3_000)).size)
    }

    @Test
    fun `ruas sangat pendek digabung`() {
        assertEquals(1, PauseSplitter().split(audio(true to 700, false to 500, true to 4_000)).size)
    }

    @Test
    fun `rekaman hening tidak menghasilkan ruas`() {
        assertEquals(emptyList<Segment>(), PauseSplitter().split(audio(false to 5_000)))
        assertEquals(emptyList<Segment>(), PauseSplitter().split(ShortArray(0)))
    }

    @Test
    fun `resampler menjaga durasi dan nada`() {
        val stereo = ShortArray(44_100 * 2) { i -> (10_000 * sin(2 * PI * 440 * (i / 2) / 44_100)).toInt().toShort() }
        val r = Resampler(44_100, 2)
        for (from in stereo.indices step 4_096) r.push(stereo.copyOfRange(from, minOf(from + 4_096, stereo.size)))
        val out = r.finish()
        assertEquals(SPEECH_RATE.toDouble(), out.size.toDouble(), 2.0)
        val worst = out.indices.maxOf { abs(out[it] - 10_000 * sin(2 * PI * 440 * it / SPEECH_RATE)) }
        assertTrue("selisih $worst", worst < 60)
    }

    @Test
    fun `resampler dengan laju sama tidak mengubah apa pun`() {
        val input = ShortArray(1_000) { (it * 7 % 3_000 - 1_500).toShort() }
        val r = Resampler(SPEECH_RATE, 1)
        r.push(input)
        assertArrayEquals(input, r.finish())
    }

    @Test
    fun `wav berukuran benar`() {
        val wav = ShortArray(100) { it.toShort() }.toWav()
        assertEquals(244, wav.size)
        assertEquals("RIFF", String(wav, 0, 4))
        assertEquals("WAVE", String(wav, 8, 4))
    }
}
