package id.mahdan.app.domain

/**
 * Tautan setoran. Id berkas ditaruh di fragmen (#) supaya tidak pernah terkirim ke peladen
 * halaman pengalih. Tautan saja tidak memberi akses; Drive tetap memeriksa izin akun.
 */
object ShareLink {
    private val fileId = Regex("[A-Za-z0-9_-]{15,}")
    private val patterns = listOf(
        Regex("""#f=([A-Za-z0-9_-]{15,})"""),
        Regex("""mahdan://buka/?\?f=([A-Za-z0-9_-]{15,})"""),
        Regex("""drive\.google\.com/(?:file/d/|open\?id=)([A-Za-z0-9_-]{15,})"""),
    )

    fun create(base: String, driveFileId: String) = "$base#f=$driveFileId"

    /** Mengambil id berkas dari teks bebas, misalnya pesan WhatsApp yang ditempel utuh. */
    fun parse(text: String): String? =
        patterns.firstNotNullOfOrNull { it.find(text)?.groupValues?.get(1) }
            ?: text.trim().takeIf { fileId.matches(it) }
}
