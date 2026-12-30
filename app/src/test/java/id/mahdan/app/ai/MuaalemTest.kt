package id.mahdan.app.ai

import id.mahdan.app.audio.SPEECH_RATE
import id.mahdan.app.audio.Segment
import id.mahdan.app.domain.NoteKind
import java.io.IOException
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class MuaalemTest {
    private val server = MockWebServer()

    /** Contoh jawaban dari README quran-muaalem 0.4: alif lam mim dengan mad yang kependekan. */
    private val sample = javaClass.getResource("/muaalem-alif-lam-mim.json")!!.readText()

    @Before fun start() = server.start()

    @After fun stop() = server.close()

    @Test
    fun `memetakan jawaban ke dugaan bacaan`() {
        val response = MuaalemAnalyzer.json.decodeFromString<MuaalemResponse>(sample)
        val findings = MuaalemMapper.map(response, Segment(10_000, 14_000, true))
        assertEquals(listOf(NoteKind.MAD, NoteKind.TAJWID, NoteKind.MAD), findings.map { it.kind })
        assertEquals("الٓمٓ — المد اللازم: terdengar 2, seharusnya 6", findings[0].text)
        assertTrue(findings.all { it.startMs in 10_000..14_000 && it.endMs in it.startMs..14_000 })
        assertEquals(findings.map { it.startMs }.sorted(), findings.map { it.startMs })
    }

    /** Jawaban server untuk Al-Fatihah ayat 3 yang dibaca benar, dengan mad 'aridh 2 harakat. */
    private val fatihah3 = MuaalemAnalyzer.json.decodeFromString<MuaalemResponse>(
        javaClass.getResource("/muaalem-fatihah-3.json")!!.readText(),
    )

    private fun texts(response: MuaalemResponse) =
        MuaalemMapper.map(response, Segment(0, 5_000, true)).map { it.text }

    @Test
    fun `ayat 3 Al-Fatihah yang dikira basmalah tidak dianggap salah`() {
        assertEquals(4, fatihah3.errors.size)
        assertEquals(emptyList<String>(), texts(fatihah3))
    }

    @Test
    fun `basmalah yang kehilangan lafaz Allah tetap dicatat`() {
        assertEquals(3, texts(fatihah3.copy(predictedPhonemes = "بِسمِ" + fatihah3.predictedPhonemes)).size)
        assertEquals(3, texts(fatihah3.copy(start = fatihah3.start!!.copy(word = 0))).size)
    }

    @Test
    fun `mad aridh hanya diterima pada panjang yang sah`() {
        val madd = fatihah3.errors.last()
        fun count(length: Double) = texts(fatihah3.copy(errors = listOf(madd.copy(predictedLen = length)))).size
        assertEquals(listOf(1, 0, 1, 0, 1, 0), (1..6).map { count(it.toDouble()) })
    }

    @Test
    fun `kesalahan lain di ayat 3 tetap dicatat`() {
        val letter = fatihah3.errors[2].copy(phPos = listOf(12, 13), speechErrorType = "replace", predicted = "ه")
        assertEquals(1, texts(fatihah3.copy(errors = fatihah3.errors + letter)).size)
    }

    private fun speech(seconds: Int) =
        ShortArray(seconds * SPEECH_RATE) { (8_000 * sin(2 * PI * 200 * it / SPEECH_RATE)).toInt().toShort() }

    private fun analyzer(path: String = "/", key: String = "") =
        MuaalemAnalyzer(server.url(path), OkHttpClient(), key)

    @Test
    fun `ruas yang tidak dikenali dihitung, bukan dianggap benar`() = runTest {
        server.enqueue(MockResponse.Builder().body(sample).build())
        server.enqueue(MockResponse.Builder().code(404).body("""{"predicted_phonemes":"x","message":"-"}""").build())
        val analysis = analyzer("/api").analyze(speech(20)) { _, _ -> }
        assertEquals(2, analysis.totalSegments)
        assertEquals(1, analysis.unmatchedSegments)
        assertEquals(3, analysis.findings.size)
        val request = server.takeRequest()
        assertEquals("/api/correct-recitation", request.url.encodedPath)
        assertEquals(null, request.headers["Authorization"])
        assertTrue(request.headers["Content-Type"]!!.startsWith("multipart/form-data"))
    }

    @Test
    fun `lewat gerbang memakai jalur transkripsi dan kunci`() = runTest {
        server.enqueue(MockResponse.Builder().body(sample).build())
        server.enqueue(
            MockResponse.Builder().code(404)
                .body("""{"error":{"message":"No results found. Try increasing error_ratio."}}""").build(),
        )
        val analysis = analyzer("/v1", "sk-uji").analyze(speech(20)) { _, _ -> }
        assertEquals(1, analysis.unmatchedSegments)
        assertEquals(3, analysis.findings.size)
        val request = server.takeRequest()
        assertEquals("/v1/audio/transcriptions", request.url.encodedPath)
        assertEquals("Bearer sk-uji", request.headers["Authorization"])
        assertTrue(MuaalemAnalyzer.GATEWAY_MODEL in request.body!!.utf8())
    }

    @Test
    fun `gerbang diperiksa lewat daftar model`() = runTest {
        server.enqueue(MockResponse.Builder().body("""{"data":[{"id":"muaalem-model-v3_2"}]}""").build())
        analyzer("/v1", "sk-uji").checkHealth()
        assertEquals("/v1/models", server.takeRequest().url.encodedPath)
    }

    @Test
    fun `kunci tanpa akses model dan kunci keliru adalah galat`() {
        server.enqueue(MockResponse.Builder().body("""{"data":[{"id":"model-lain"}]}""").build())
        server.enqueue(MockResponse.Builder().code(401).build())
        repeat(2) { assertThrows(IOException::class.java) { runTest { analyzer("/v1", "x").checkHealth() } } }
    }

    @Test
    fun `404 dari alamat keliru adalah galat`() {
        server.enqueue(MockResponse.Builder().code(404).body("Not Found").build())
        assertThrows(IOException::class.java) { runTest { analyzer().analyze(speech(3)) { _, _ -> } } }
    }
}
