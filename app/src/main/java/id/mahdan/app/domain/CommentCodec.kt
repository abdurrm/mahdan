package id.mahdan.app.domain

/** Isi komentar Drive yang dipahami Mahdan. */
sealed interface CommentBody {
    data class NoteBody(
        val id: String?,
        val startMs: Long?,
        val endMs: Long?,
        val kind: NoteKind,
        val text: String,
    ) : CommentBody

    data class VerdictBody(val verdict: Verdict) : CommentBody
}

/**
 * Catatan pembimbing dititipkan sebagai komentar pada berkas audio di Drive. Baris pertama dan
 * isinya terbaca manusia, sehingga komentar tetap berguna bagi orang yang membukanya di Drive;
 * baris terakhir (`#mahdan1 ...`) dibaca aplikasi. Komentar yang ditulis tangan di Drive juga
 * diterima, dan stempel seperti "1:05" di awalnya dikenali.
 */
object CommentCodec {
    private const val TAG = "#mahdan1"
    private val handTimestamp = Regex("""^\[?(?:(\d+):)?(\d{1,3}):(\d{2})(?:\s*[-–]\s*(?:(\d+):)?(\d{1,3}):(\d{2}))?]?\s*""")

    fun encode(note: Note): String = buildString {
        note.startMs?.let { start ->
            append('[').append(formatTime(start))
            note.endMs?.let { append('–').append(formatTime(it)) }
            append("] ")
        }
        append(note.kind.label)
        note.kind.lahn?.let { append(" · ").append(it.label) }
        if (note.text.isNotBlank()) append('\n').append(note.text.trim())
        append('\n').append(TAG).append(" id=").append(note.id).append(" k=").append(note.kind.name)
        note.startMs?.let { append(" s=").append(it) }
        note.endMs?.let { append(" e=").append(it) }
    }

    fun encode(verdict: Verdict): String {
        val sentence = when (verdict) {
            Verdict.ACCEPTED -> "Setoran diterima."
            Verdict.NEEDS_FIX -> "Mohon diperbaiki dan disetor ulang."
        }
        return "$sentence\n$TAG v=${verdict.name}"
    }

    fun decode(content: String): CommentBody {
        val lines = content.trim().lines()
        val tag = lines.last().trim()
        if (tag == TAG || tag.startsWith("$TAG ")) {
            val fields = tag.removePrefix(TAG).trim().split(' ')
                .mapNotNull { f -> f.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] } }
                .toMap()
            fields["v"]?.let { name ->
                Verdict.entries.find { it.name == name }?.let { return CommentBody.VerdictBody(it) }
            }
            val kind = NoteKind.entries.find { it.name == fields["k"] }
            if (kind != null) {
                return CommentBody.NoteBody(
                    id = fields["id"],
                    startMs = fields["s"]?.toLongOrNull(),
                    endMs = fields["e"]?.toLongOrNull(),
                    kind = kind,
                    text = lines.subList(1, lines.size - 1).joinToString("\n").trim(),
                )
            }
        }
        val match = handTimestamp.find(content.trimStart())
        fun time(from: Int): Long? {
            val g = match?.groupValues ?: return null
            if (g[from + 1].isEmpty()) return null
            val h = g[from].toLongOrNull() ?: 0
            return ((h * 60 + g[from + 1].toLong()) * 60 + g[from + 2].toLong()) * 1000
        }
        return CommentBody.NoteBody(
            id = null,
            startMs = time(1),
            endMs = time(4),
            kind = NoteKind.OTHER,
            text = content.trimStart().removePrefix(match?.value.orEmpty()).trim(),
        )
    }
}
