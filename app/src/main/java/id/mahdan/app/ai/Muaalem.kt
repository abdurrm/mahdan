package id.mahdan.app.ai

import id.mahdan.app.audio.PauseSplitter
import id.mahdan.app.audio.Segment
import id.mahdan.app.audio.slice
import id.mahdan.app.audio.toWav
import id.mahdan.app.domain.NoteKind
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Klien untuk `quran-muaalem-app` (github.com/obadx/quran-muaalem, versi 0.4 ke atas).
 * Hanya riwayat Hafs yang didukung mesin ini.
 *
 * Alamat yang berakhir dengan `/v1` dianggap gerbang bergaya OpenAI, misalnya New API. Gerbang itu
 * meneruskan `/v1/audio/transcriptions` ke `/correct-recitation` (docs/setup-ai.md).
 */
class MuaalemAnalyzer(
    private val baseUrl: HttpUrl,
    client: OkHttpClient,
    private val apiKey: String = "",
    private val splitter: PauseSplitter = PauseSplitter(),
) : RecitationAnalyzer {
    private val http = client.newBuilder().readTimeout(100, TimeUnit.SECONDS).build()
    private val viaGateway = baseUrl.pathSegments.lastOrNull { it.isNotEmpty() } == "v1"

    override suspend fun analyze(
        samples: ShortArray,
        onProgress: suspend (done: Int, total: Int) -> Unit,
    ): Analysis {
        val segments = splitter.split(samples)
        var unmatched = 0
        val findings = mutableListOf<Finding>()
        segments.forEachIndexed { index, segment ->
            onProgress(index, segments.size)
            val result = correct(samples.slice(segment).toWav())
            if (result == null) unmatched++ else findings += MuaalemMapper.map(result, segment)
        }
        return Analysis(findings, unmatched, segments.size)
    }

    /** Null bila bacaan tidak cocok dengan ayat mana pun (HTTP 404 dari peladen). */
    private suspend fun correct(wav: ByteArray): MuaalemResponse? = withContext(Dispatchers.IO) {
        val body = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("file", "ruas.wav", wav.toRequestBody("audio/wav".toMediaType()))
            .addFormDataPart("rewaya", "hafs")
            .apply { if (viaGateway) addFormDataPart("model", GATEWAY_MODEL) }
            .build()
        val path = if (viaGateway) "audio/transcriptions" else "correct-recitation"
        http.newCall(request(path).post(body).build()).execute().use { response ->
            val text = response.body.string()
            when {
                response.isSuccessful -> json.decodeFromString<MuaalemResponse>(text)
                // 404 juga muncul bila alamatnya keliru; peladen Muaalem selalu menyertakan fonemnya.
                // Gerbang membuang fonem itu dan hanya meneruskan pesannya.
                response.code == 404 && ("predicted_phonemes" in text || viaGateway && NO_MATCH in text) -> null
                else -> throw failure(response.code)
            }
        }
    }

    suspend fun checkHealth() = withContext(Dispatchers.IO) {
        http.newCall(request(if (viaGateway) "models" else "health").build()).execute().use {
            if (!it.isSuccessful) throw failure(it.code)
            if (viaGateway && "\"$GATEWAY_MODEL\"" !in it.body.string()) {
                throw IOException("kunci ini tidak punya akses ke model $GATEWAY_MODEL")
            }
        }
    }

    private fun request(path: String) = Request.Builder()
        .url(baseUrl.newBuilder().addPathSegments(path).build())
        .apply { if (apiKey.isNotEmpty()) header("Authorization", "Bearer $apiKey") }

    private fun failure(code: Int) = IOException(
        if (code == 401 || code == 403) "Kunci API ditolak server AI (HTTP $code)" else "Server AI menjawab HTTP $code",
    )

    companion object {
        const val GATEWAY_MODEL = "muaalem-model-v3_2"
        private const val NO_MATCH = "No results found"

        internal val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

        fun parseUrl(text: String): HttpUrl? = text.trim().trimEnd('/').toHttpUrlOrNull()
    }
}

@Serializable
data class MuaalemResponse(
    @SerialName("reference_phonemes") val referencePhonemes: String,
    @SerialName("uthmani_text") val uthmaniText: String,
    val errors: List<MuaalemError>,
    @SerialName("predicted_phonemes") val predictedPhonemes: String = "",
    val start: Position? = null,
) {
    @Serializable
    data class Position(
        @SerialName("sura_idx") val sura: Int,
        @SerialName("aya_idx") val aya: Int,
        @SerialName("uthmani_word_idx") val word: Int,
    )
}

@Serializable
data class MuaalemError(
    @SerialName("uthmani_pos") val uthmaniPos: List<Int>,
    @SerialName("ph_pos") val phPos: List<Int>,
    @SerialName("error_type") val errorType: String,
    @SerialName("speech_error_type") val speechErrorType: String,
    @SerialName("expected_ph") val expected: String = "",
    // Salah eja ini memang nama medan dari peladen.
    @SerialName("preditected_ph") val predicted: String = "",
    // Peladen kadang mengirim 1.0 untuk nilai bulat; -1 berarti tidak berlaku.
    @SerialName("expected_len") val expectedLen: Double? = null,
    @SerialName("predicted_len") val predictedLen: Double? = null,
    @SerialName("expected_tashkeel") val expectedTashkeel: String? = null,
    @SerialName("predicted_tashkeel") val predictedTashkeel: String? = null,
    @SerialName("ref_tajweed_rules") val refRules: List<Rule>? = null,
    @SerialName("missing_tajweed_rules") val missingRules: List<Rule>? = null,
) {
    @Serializable
    data class Rule(val name: Name)

    @Serializable
    data class Name(val ar: String = "", val en: String = "")
}

object MuaalemMapper {
    private val harakat = mapOf("fatha" to "fathah", "dama" to "dammah", "kasra" to "kasrah", "skoon" to "sukun")

    fun map(response: MuaalemResponse, segment: Segment): List<Finding> {
        val length = response.referencePhonemes.length.coerceAtLeast(1)
        fun timeAt(phoneme: Int) =
            segment.startMs + segment.durationMs * phoneme.coerceIn(0, length) / length
        val skipped = basmalahPhonemesToSkip(response)
        return response.errors.filterNot { it.phPos.last() <= skipped || isValidAaredMadd(it) }.map { error ->
            val rule = ruleOf(error)
            // Mesin tidak memberi stempel waktu; posisi fonem dipakai sebagai perkiraan.
            val start = (timeAt(error.phPos.first()) - LEAD_MS).coerceAtLeast(segment.startMs)
            val end = (timeAt(error.phPos.last()) + LEAD_MS).coerceAtMost(segment.endMs)
            Finding(
                startMs = start,
                endMs = end.coerceAtLeast(start),
                kind = kindOf(error, rule),
                text = listOfNotNull(
                    wordAt(response.uthmaniText, error.uthmaniPos.first()).ifEmpty { null },
                    describe(error, rule),
                ).joinToString(" — "),
            )
        }
    }

    private fun ruleOf(error: MuaalemError) =
        (error.missingRules.orEmpty() + error.refRules.orEmpty()).firstOrNull()?.name

    /**
     * Al-Fatihah ayat 3 yang dibaca terpisah dicocokkan server dengan basmalah mulai lafaz Allah, lalu
     * lafaz itu dilaporkan hilang. Bila bacaan dimulai dengan "ar-", dugaan sebelum "ar-rahman" dibuang.
     * Nilainya panjang fonem yang dilewati, atau -1 bila aturan ini tidak berlaku.
     */
    private fun basmalahPhonemesToSkip(response: MuaalemResponse): Int {
        val start = response.start ?: return -1
        val fromAllah = start.sura == 1 && start.aya == 1 && start.word == 1
        if (!fromAllah || !response.predictedPhonemes.startsWith("ءَر")) return -1
        return response.referencePhonemes.indexOf("ررَح")
    }

    /** Server hanya menerima satu panjang, padahal mad 'aridh boleh 2, 4, atau 6 harakat. */
    private fun isValidAaredMadd(error: MuaalemError) =
        ruleOf(error)?.en == "Aared Madd" && error.predictedLen?.toInt() in setOf(2, 4, 6)

    private fun kindOf(error: MuaalemError, rule: MuaalemError.Name?): NoteKind = when (error.errorType) {
        "tashkeel" -> NoteKind.HARAKAT
        "tajweed" -> when {
            rule == null -> NoteKind.TAJWID
            "Madd" in rule.en || "المد" in rule.ar -> NoteKind.MAD
            "Ghonna" in rule.en || "غنة" in rule.ar -> NoteKind.GHUNNAH
            else -> NoteKind.TAJWID
        }
        else -> NoteKind.LETTER
    }

    private fun describe(error: MuaalemError, rule: MuaalemError.Name?): String {
        val expectedTashkeel = harakat[error.expectedTashkeel]
        val predictedTashkeel = harakat[error.predictedTashkeel]
        val expectedLen = error.expectedLen?.toInt()?.takeIf { it > 0 }
        val predictedLen = error.predictedLen?.toInt()?.takeIf { it >= 0 }
        return when {
            error.errorType == "tashkeel" && expectedTashkeel != null && predictedTashkeel != null ->
                "terdengar $predictedTashkeel, seharusnya $expectedTashkeel"
            error.errorType == "tajweed" && expectedLen != null && predictedLen != null ->
                "${rule?.ar ?: "panjang bacaan"}: terdengar $predictedLen, seharusnya $expectedLen"
            error.errorType == "tajweed" && rule != null -> "${rule.ar} belum tepat"
            error.speechErrorType == "delete" -> "ada bunyi yang tidak terdengar (${error.expected})"
            error.speechErrorType == "insert" -> "ada bunyi tambahan (${error.predicted})"
            else -> "terdengar ${error.predicted}, seharusnya ${error.expected}"
        }
    }

    private fun wordAt(text: String, index: Int): String {
        if (text.isEmpty()) return ""
        val at = index.coerceIn(0, text.length - 1)
        val from = text.lastIndexOf(' ', at) + 1
        val to = text.indexOf(' ', from).let { if (it < 0) text.length else it }
        return text.substring(from, to)
    }

    private const val LEAD_MS = 300L
}
