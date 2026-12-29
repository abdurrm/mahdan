package id.mahdan.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class DomainTest {
    @Test
    fun `daftar surat lengkap`() {
        assertEquals(114, SurahIndex.all.size)
        assertEquals(6236, SurahIndex.all.sumOf { it.ayahCount })
        assertEquals("Al-Mulk", SurahIndex[67]?.name)
        assertEquals("An-Nas", SurahIndex[114]?.name)
        assertNull(SurahIndex[0])
        assertNull(SurahIndex[115])
    }

    @Test
    fun `pencarian surat mengabaikan tanda baca`() {
        assertEquals(listOf(67), SurahIndex.search("almulk").map { it.number })
        assertEquals(listOf(3), SurahIndex.search("ali imran").map { it.number })
        assertEquals(listOf(36), SurahIndex.search("36").map { it.number })
    }

    @Test
    fun `surat dan ayat opsional`() {
        assertNull(Passage().label)
        assertNull(Passage().validate())
        assertEquals("Al-Mulk", Passage(67).label)
        assertEquals("Al-Mulk ayat 1–10", Passage(67, 1, 10).label)
        assertEquals("Al-Mulk ayat 5", Passage(67, 5, 5).label)
        assertNull(Passage(67, 1, 30).validate())
        assertNotNull(Passage(67, 1, 31).validate())
        assertNotNull(Passage(67, 0).validate())
        assertNotNull(Passage(67, 10, 5).validate())
        assertNotNull(Passage(67, null, 5).validate())
    }

    private val note = Note(
        id = "n1", setoranId = "s1", author = NoteAuthor.REVIEWER, startMs = 12_300, endMs = 15_000,
        kind = NoteKind.MAD, text = "Kurang panjang.\nHarusnya 6 harakat.", createdAt = 0,
    )

    @Test
    fun `catatan bertahan utuh lewat komentar Drive`() {
        val content = CommentCodec.encode(note)
        assertEquals("[00:12–00:15] Mad · Lahn khafi", content.lines().first())
        assertEquals(
            CommentBody.NoteBody("n1", 12_300, 15_000, NoteKind.MAD, note.text),
            CommentCodec.decode(content),
        )
        val bare = note.copy(startMs = null, endMs = null, text = "")
        assertEquals(CommentBody.NoteBody("n1", null, null, NoteKind.MAD, ""), CommentCodec.decode(CommentCodec.encode(bare)))
    }

    @Test
    fun `keputusan bertahan lewat komentar Drive`() {
        for (v in Verdict.entries) {
            assertEquals(CommentBody.VerdictBody(v), CommentCodec.decode(CommentCodec.encode(v)))
        }
    }

    @Test
    fun `komentar yang ditulis tangan di Drive tetap terbaca`() {
        assertEquals(
            CommentBody.NoteBody(null, 65_000, null, NoteKind.OTHER, "ghunnahnya kurang"),
            CommentCodec.decode("1:05 ghunnahnya kurang"),
        )
        assertEquals(
            CommentBody.NoteBody(null, 65_000, 70_000, NoteKind.OTHER, "ulangi"),
            CommentCodec.decode("[01:05-01:10] ulangi"),
        )
        assertEquals(
            CommentBody.NoteBody(null, null, null, NoteKind.OTHER, "Bagus, lanjutkan"),
            CommentCodec.decode("Bagus, lanjutkan"),
        )
        // Tag rusak tidak boleh menghilangkan komentarnya.
        val broken = CommentCodec.decode("Halo\n#mahdan1 k=APA") as CommentBody.NoteBody
        assertEquals(NoteKind.OTHER, broken.kind)
    }

    @Test
    fun `tautan setoran`() {
        val id = "1AbCdEfGhIjKlMnOpQrStUvWx_-9"
        val link = ShareLink.create("https://contoh.id/buka/", id)
        assertEquals(id, ShareLink.parse("Assalamu'alaikum, mohon disimak:\n$link"))
        assertEquals(id, ShareLink.parse("mahdan://buka?f=$id"))
        assertEquals(id, ShareLink.parse("https://drive.google.com/file/d/$id/view?usp=sharing"))
        assertEquals(id, ShareLink.parse(" $id "))
        assertNull(ShareLink.parse("tidak ada tautan"))
    }

    @Test
    fun `format waktu`() {
        assertEquals("00:00", formatTime(-5))
        assertEquals("01:05", formatTime(65_900))
        assertEquals("1:00:01", formatTime(3_601_000))
    }
}
