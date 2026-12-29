package id.mahdan.app.domain

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** Peran melekat pada setoran, bukan pada akun: ustadz pun bisa menyetor hafalannya sendiri. */
enum class Box { MINE, REVIEW }

enum class Status(val label: String) {
    DRAFT("Belum dikirim"),
    SENT("Menunggu disimak"),
    NEEDS_FIX("Perlu perbaikan"),
    ACCEPTED("Diterima"),
}

enum class Verdict { NEEDS_FIX, ACCEPTED }

enum class AiState { NONE, QUEUED, RUNNING, DONE, FAILED }

/**
 * Tingkat kesalahan bacaan. Rujukan pembagiannya ada di docs/riset/speech-ai.md.
 * Jali mengubah bentuk kata (huruf atau harakat); khafi melanggar kaidah tajwid tanpa mengubahnya.
 */
enum class Lahn(val label: String) { JALI("Lahn jali"), KHAFI("Lahn khafi") }

enum class NoteKind(val label: String, val lahn: Lahn?) {
    LETTER("Huruf", Lahn.JALI),
    HARAKAT("Harakat", Lahn.JALI),
    MAD("Mad", Lahn.KHAFI),
    GHUNNAH("Ghunnah", Lahn.KHAFI),
    TAJWID("Hukum tajwid", Lahn.KHAFI),
    MAKHRAJ("Makhraj & sifat", null),
    WAQF("Waqaf & ibtida'", null),
    FLUENCY("Kelancaran", null),
    OTHER("Catatan", null),
}

enum class NoteAuthor { REVIEWER, AI }

@Entity(tableName = "setoran", indices = [Index("driveFileId", unique = true)])
data class Setoran(
    @PrimaryKey val id: String,
    val box: Box,
    val createdAt: Long,
    val durationMs: Long = 0,
    val surah: Int? = null,
    val ayahFrom: Int? = null,
    val ayahTo: Int? = null,
    /** Lokasi rekaman di penyimpanan aplikasi; null bila hanya ada di Drive. */
    val audioPath: String? = null,
    val peaks: List<Int> = emptyList(),
    val status: Status = Status.DRAFT,
    val ownerName: String? = null,
    /** Id berkas Drive dari setoran yang diperbaiki rekaman ini; dikenal di HP santri maupun ustadz. */
    val revisionOf: String? = null,
    val driveFileId: String? = null,
    /** Surat/ayat berubah setelah rekaman diunggah. */
    val metaDirty: Boolean = false,
    val sharedWith: List<String> = emptyList(),
    /** Email yang dipilih tetapi izinnya belum dibuat di Drive. */
    val pendingShare: List<String> = emptyList(),
    /** Keputusan pembimbing yang belum terkirim ke Drive. */
    val pendingVerdict: Verdict? = null,
    val syncError: String? = null,
    val aiState: AiState = AiState.NONE,
    val aiMessage: String? = null,
) {
    val passage get() = Passage(surah, ayahFrom, ayahTo)
    val title get() = passage.label ?: "Setoran tanpa surat"
}

@Entity(
    tableName = "note",
    foreignKeys = [
        ForeignKey(Setoran::class, ["id"], ["setoranId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("setoranId")],
)
data class Note(
    @PrimaryKey val id: String,
    val setoranId: String,
    val author: NoteAuthor,
    val authorName: String? = null,
    /** Null bila komentar ditulis langsung di Drive tanpa stempel waktu. */
    val startMs: Long? = null,
    val endMs: Long? = null,
    val kind: NoteKind = NoteKind.OTHER,
    val text: String = "",
    val driveCommentId: String? = null,
    val createdAt: Long,
    val done: Boolean = false,
)

enum class Relation(val label: String) { USTADZ("Ustadz/ustadzah"), PARENT("Orang tua") }

@Entity(tableName = "mentor")
data class Mentor(@PrimaryKey val email: String, val name: String, val relation: Relation)

fun formatTime(ms: Long): String {
    val total = ms.coerceAtLeast(0) / 1000
    val h = total / 3600
    val m = total % 3600 / 60
    val s = total % 60
    fun two(n: Long) = n.toString().padStart(2, '0')
    return if (h > 0) "$h:${two(m)}:${two(s)}" else "${two(m)}:${two(s)}"
}
