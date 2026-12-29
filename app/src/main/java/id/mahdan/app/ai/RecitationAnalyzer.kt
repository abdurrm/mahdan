package id.mahdan.app.ai

import id.mahdan.app.domain.NoteKind

/** Satu dugaan kesalahan. Waktunya perkiraan, relatif terhadap awal rekaman. */
data class Finding(val startMs: Long, val endMs: Long, val kind: NoteKind, val text: String)

data class Analysis(
    val findings: List<Finding>,
    /** Ruas yang letaknya di mushaf tidak dikenali, sehingga tidak dinilai. */
    val unmatchedSegments: Int,
    val totalSegments: Int,
)

/** Batas antara aplikasi dan mesin AI, agar mesin di perangkat (LiteRT) bisa menyusul. */
interface RecitationAnalyzer {
    /** @param samples PCM 16 kHz mono. */
    suspend fun analyze(samples: ShortArray, onProgress: suspend (done: Int, total: Int) -> Unit): Analysis
}
