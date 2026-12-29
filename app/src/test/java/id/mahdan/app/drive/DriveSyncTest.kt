package id.mahdan.app.drive

import android.app.Application
import androidx.room.Room
import id.mahdan.app.data.MahdanDatabase
import id.mahdan.app.domain.Box
import id.mahdan.app.domain.CommentCodec
import id.mahdan.app.domain.Note
import id.mahdan.app.domain.NoteAuthor
import id.mahdan.app.domain.NoteKind
import id.mahdan.app.domain.Setoran
import id.mahdan.app.domain.Status
import id.mahdan.app.domain.Verdict
import java.io.File
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Dua HP (santri dan ustadz) dengan basis data masing-masing, berbagi satu Drive tiruan. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class DriveSyncTest {
    @get:Rule val temp = TemporaryFolder()
    private val fake = FakeDrive()
    private val server = MockWebServer().apply { dispatcher = fake }
    private lateinit var student: Phone
    private lateinit var teacher: Phone

    private inner class Phone(user: String) {
        val db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), MahdanDatabase::class.java).build()
        val api = DriveApi(OkHttpClient(), { user }, server.url("/"))
        val sync = DriveSync(db, api, temp.newFolder(), "https://contoh.id/buka/")
    }

    @Before
    fun setUp() {
        server.start()
        student = Phone("santri")
        teacher = Phone("ustadz")
    }

    @After
    fun tearDown() {
        student.db.close()
        teacher.db.close()
        server.close()
    }

    private suspend fun recorded(id: String = "s1", share: List<String> = listOf("ustadz@contoh.id")) {
        val audio = File(temp.newFolder(), "$id.m4a").apply { writeText("suara") }
        student.db.setoran().insert(
            Setoran(
                id = id, box = Box.MINE, createdAt = 0, durationMs = 60_000, surah = 67, ayahFrom = 1, ayahTo = 5,
                audioPath = audio.path, pendingShare = share,
            ),
        )
    }

    private fun note(setoranId: String) = Note(
        id = "n1", setoranId = setoranId, author = NoteAuthor.REVIEWER, startMs = 12_000, endMs = 15_000,
        kind = NoteKind.MAD, text = "Kurang panjang", createdAt = 1,
    )

    @Test
    fun `setoran sampai ke ustadz dan catatannya kembali ke santri`() = runBlocking {
        recorded()
        assertTrue(student.sync.syncAll().isEmpty())
        val sent = student.db.setoran().get("s1")!!
        assertEquals(Status.SENT, sent.status)
        assertEquals(listOf("ustadz@contoh.id"), sent.sharedWith)

        val received = teacher.sync.openShared(sent.driveFileId!!)
        val item = teacher.db.setoran().get(received)!!
        assertEquals(Box.REVIEW, item.box)
        assertEquals("Al-Mulk ayat 1–5", item.title)
        assertEquals("suara", File(item.audioPath!!).readText())

        teacher.db.notes().upsert(note(received))
        teacher.db.setoran().change(received) { it.copy(pendingVerdict = Verdict.NEEDS_FIX, status = Status.NEEDS_FIX) }
        teacher.sync.syncAll()
        assertNull(teacher.db.setoran().get(received)!!.pendingVerdict)

        assertEquals(listOf("s1"), student.sync.syncAll().map { it.id })
        assertEquals(Status.NEEDS_FIX, student.db.setoran().get("s1")!!.status)
        val arrived = student.db.notes().forSetoran("s1").single()
        assertEquals(NoteKind.MAD, arrived.kind)
        assertEquals(12_000L, arrived.startMs)
        assertEquals("ustadz", arrived.authorName)

        assertTrue("tidak ada kabar baru, tidak ada notifikasi", student.sync.syncAll().isEmpty())
        assertEquals(1, student.db.notes().forSetoran("s1").size)
    }

    @Test
    fun `catatan yang jawabannya hilang tidak terkirim dua kali`() = runBlocking {
        recorded()
        student.sync.syncAll()
        val id = teacher.sync.openShared(student.db.setoran().get("s1")!!.driveFileId!!)
        teacher.db.notes().upsert(note(id))
        fake.failAfterNextComment = true
        runCatching { teacher.sync.syncAll() }
        teacher.sync.syncAll()
        assertEquals(1, fake.comments.size)
        assertEquals(1, teacher.db.notes().forSetoran(id).size)
        assertTrue(teacher.db.notes().forSetoran(id).single().driveCommentId != null)
    }

    @Test
    fun `santri tidak bisa menerima setorannya sendiri`() = runBlocking {
        recorded()
        student.sync.syncAll()
        student.api.createComment(student.db.setoran().get("s1")!!.driveFileId!!, CommentCodec.encode(Verdict.ACCEPTED))
        student.sync.syncAll()
        assertEquals(Status.SENT, student.db.setoran().get("s1")!!.status)
    }

    @Test
    fun `rekaman pribadi dicadangkan tanpa dibagikan, lalu pulih di HP baru`() = runBlocking {
        recorded(share = emptyList())
        student.sync.syncAll()
        assertEquals(Status.DRAFT, student.db.setoran().get("s1")!!.status)
        assertTrue(fake.permissions.isEmpty())

        val newPhone = Phone("santri")
        assertEquals(1, newPhone.sync.restore())
        assertEquals(0, newPhone.sync.restore())
        val item = newPhone.db.setoran().all().single()
        assertEquals("Al-Mulk ayat 1–5", item.title)
        assertEquals(Status.DRAFT, item.status)
        newPhone.db.close()
    }

    @Test
    fun `mengganti surat setelah diunggah ikut memperbarui Drive`() = runBlocking {
        recorded()
        student.sync.syncAll()
        student.db.setoran().change("s1") { it.copy(surah = null, ayahFrom = null, ayahTo = null, metaDirty = true) }
        student.sync.syncAll()
        val id = teacher.sync.openShared(student.db.setoran().get("s1")!!.driveFileId!!)
        assertNull(teacher.db.setoran().get(id)!!.surah)
    }
}

/** Potongan Drive API secukupnya. Token dipakai sebagai nama pengguna. */
private class FakeDrive : Dispatcher() {
    class Entry(val owner: String, var meta: String, var content: ByteArray = ByteArray(0))
    class Comment(val id: String, val author: String, val content: String)

    val files = linkedMapOf<String, Entry>()
    val comments = mutableListOf<Comment>()
    val permissions = mutableListOf<String>()
    var failAfterNextComment = false

    override fun dispatch(request: RecordedRequest): MockResponse {
        val user = request.headers["Authorization"]!!.removePrefix("Bearer ")
        val path = request.url.encodedPath
        val body = request.body
        val fileId = Regex("/files/([^/]+)").find(path)?.groupValues?.get(1)
        return when {
            path.startsWith("/upload/") && request.method == "POST" -> {
                val id = newFile(user, body!!.utf8())
                MockResponse.Builder().addHeader("Location", request.url.resolve("/session/$id").toString()).build()
            }
            path.startsWith("/session/") -> {
                val id = path.removePrefix("/session/")
                files[id]!!.content = body!!.toByteArray()
                ok(describe(id, user))
            }
            path.endsWith("/permissions") -> {
                permissions += body!!.utf8()
                ok("{}")
            }
            path.endsWith("/comments") && request.method == "POST" -> {
                val content = Json.parseToJsonElement(body!!.utf8()).jsonObject["content"]!!.jsonPrimitive.content
                val comment = Comment("c${comments.size + 1}", user, content).also(comments::add)
                if (failAfterNextComment) {
                    failAfterNextComment = false
                    MockResponse.Builder().code(503).build()
                } else {
                    ok(describe(comment, user))
                }
            }
            path.endsWith("/comments") -> ok("""{"comments":[${comments.joinToString { describe(it, user) }}]}""")
            path == "/drive/v3/files" && request.method == "POST" -> ok(describe(newFile(user, body!!.utf8()), user))
            path == "/drive/v3/files" -> {
                val wanted = Regex("value='(\\w+)'").find(request.url.queryParameter("q")!!)!!.groupValues[1]
                val found = files.filter { it.value.owner == user && "\"mahdan\":\"$wanted\"" in it.value.meta }.keys
                ok("""{"files":[${found.joinToString { describe(it, user) }}]}""")
            }
            fileId != null && request.method == "PATCH" -> {
                files[fileId]!!.meta = body!!.utf8()
                ok(describe(fileId, user))
            }
            fileId != null && request.url.queryParameter("alt") == "media" ->
                MockResponse.Builder().body(okio.Buffer().write(files[fileId]!!.content)).build()
            fileId != null -> ok(describe(fileId, user))
            else -> MockResponse.Builder().code(500).build()
        }
    }

    private fun ok(json: String) = MockResponse.Builder().body(json).build()

    private fun newFile(owner: String, meta: String): String {
        val id = "berkas-${files.size + 1}"
        files[id] = Entry(owner, meta)
        return id
    }

    private fun describe(id: String, user: String): String {
        val entry = files[id]!!
        val meta = Json.parseToJsonElement(entry.meta).jsonObject
        return """{"id":"$id","name":${meta["name"]},"shared":${permissions.isNotEmpty()},
            "appProperties":${meta["appProperties"]},
            "owners":[{"displayName":"${entry.owner}","me":${entry.owner == user}}]}"""
    }

    private fun describe(c: Comment, user: String) =
        """{"id":"${c.id}","content":${JsonPrimitive(c.content)},"createdTime":"2026-01-01T00:00:0${c.id.drop(1)}Z",
            "author":{"displayName":"${c.author}","me":${c.author == user}}}"""
}
