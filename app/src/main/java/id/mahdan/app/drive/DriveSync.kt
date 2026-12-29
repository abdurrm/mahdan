package id.mahdan.app.drive

import id.mahdan.app.data.MahdanDatabase
import id.mahdan.app.domain.Box
import id.mahdan.app.domain.CommentBody
import id.mahdan.app.domain.CommentCodec
import id.mahdan.app.domain.Note
import id.mahdan.app.domain.NoteAuthor
import id.mahdan.app.domain.Setoran
import id.mahdan.app.domain.ShareLink
import id.mahdan.app.domain.Status
import id.mahdan.app.domain.Verdict
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Menyelaraskan basis data lokal dengan Drive. Aman diulang bila koneksi putus di tengah jalan. */
class DriveSync(
    private val db: MahdanDatabase,
    private val drive: DriveApi,
    private val audioDir: File,
    private val linkBase: String,
) {
    private val lock = Mutex()

    /** Mengembalikan setoran milik pengguna yang baru mendapat masukan pembimbing. */
    suspend fun syncAll(): List<Setoran> = lock.withLock {
        val updated = mutableListOf<Setoran>()
        for (item in db.setoran().all()) {
            try {
                val hasNews = if (item.box == Box.MINE) syncMine(item) else syncReview(item)
                db.setoran().change(item.id) { it.copy(syncError = null) }
                if (hasNews) db.setoran().get(item.id)?.let(updated::add)
            } catch (e: DriveException) {
                if (e.isRetryable) throw e
                // Kesalahan pada satu berkas tidak boleh menahan setoran lain.
                db.setoran().change(item.id) { it.copy(syncError = e.message) }
            }
        }
        updated
    }

    private suspend fun syncMine(start: Setoran): Boolean {
        val fileId = start.driveFileId ?: upload(start)
        if (start.driveFileId != null && start.metaDirty) {
            drive.updateMeta(fileId, start.fileName(), start.toProperties())
            db.setoran().change(start.id) { if (it.passage == start.passage) it.copy(metaDirty = false) else it }
        }
        for (email in start.pendingShare) {
            val message = "Assalamu'alaikum. Mohon disimak setoran hafalan: ${start.title}.\n" +
                "Buka di aplikasi Mahdan: ${ShareLink.create(linkBase, fileId)}"
            drive.shareWithMentor(fileId, email, message)
            db.setoran().change(start.id) {
                it.copy(
                    pendingShare = it.pendingShare - email,
                    sharedWith = (it.sharedWith + email).distinct(),
                    status = if (it.status == Status.DRAFT) Status.SENT else it.status,
                )
            }
        }
        val isPrivate = db.setoran().get(start.id)?.status == Status.DRAFT
        return !isPrivate && pullComments(start.id, fileId, drive.listComments(fileId), fromMe = false)
    }

    private suspend fun upload(item: Setoran): String {
        val audio = File(requireNotNull(item.audioPath) { "Setoran ${item.id} tidak punya rekaman" })
        val file = drive.upload(audio, item.fileName(), drive.ensureFolder(), item.toProperties())
        db.setoran().change(item.id) {
            it.copy(driveFileId = file.id, metaDirty = it.passage != item.passage)
        }
        return file.id
    }

    private suspend fun syncReview(item: Setoran): Boolean {
        val fileId = requireNotNull(item.driveFileId)
        val remote = drive.listComments(fileId)
        val sent = remote.mapNotNull { (CommentCodec.decode(it.content) as? CommentBody.NoteBody)?.id }.toSet()
        val created = mutableListOf<DriveComment>()
        for (note in db.notes().forSetoran(item.id)) {
            // Id catatan ikut di komentar, jadi unggahan yang jawabannya hilang tidak terkirim dua kali.
            if (note.author != NoteAuthor.REVIEWER || note.driveCommentId != null || note.id in sent) continue
            created += drive.createComment(fileId, CommentCodec.encode(note))
        }
        item.pendingVerdict?.let { verdict ->
            created += drive.createComment(fileId, CommentCodec.encode(verdict))
            db.setoran().change(item.id) {
                if (it.pendingVerdict == verdict) it.copy(pendingVerdict = null) else it
            }
        }
        pullComments(item.id, fileId, remote + created, fromMe = true)
        return false
    }

    /**
     * Menyalin komentar Drive ke catatan lokal. Untuk setoran sendiri, keputusan hanya diterima
     * dari orang lain, sehingga santri tidak bisa menerima setorannya sendiri lewat Drive.
     */
    private suspend fun pullComments(
        setoranId: String,
        fileId: String,
        comments: List<DriveComment>,
        fromMe: Boolean,
    ): Boolean {
        val local = db.notes().forSetoran(setoranId)
        val known = local.mapNotNull { it.driveCommentId }.toSet()
        var hasNews = false
        var verdict: Verdict? = null
        for (comment in comments.sortedBy { it.createdTime }) {
            val mine = comment.author?.me == true
            when (val body = CommentCodec.decode(comment.content)) {
                is CommentBody.VerdictBody -> if (fromMe || !mine) verdict = body.verdict
                is CommentBody.NoteBody -> {
                    if (comment.id in known || (!fromMe && mine)) continue
                    val existing = local.find { it.id == body.id }
                    val note = existing?.copy(driveCommentId = comment.id) ?: Note(
                        // Id dari komentar tidak dipercaya sebagai kunci: bisa menimpa catatan setoran lain.
                        id = "drive:${comment.id}",
                        setoranId = setoranId,
                        author = NoteAuthor.REVIEWER,
                        authorName = comment.author?.displayName,
                        startMs = body.startMs,
                        endMs = body.endMs,
                        kind = body.kind,
                        text = body.text,
                        driveCommentId = comment.id,
                        createdAt = comment.createdTime?.toEpochMs() ?: System.currentTimeMillis(),
                    )
                    db.notes().upsert(note)
                    if (existing == null) hasNews = true
                }
            }
        }
        val status = when (verdict) {
            Verdict.ACCEPTED -> Status.ACCEPTED
            Verdict.NEEDS_FIX -> Status.NEEDS_FIX
            null -> return hasNews
        }
        val before = db.setoran().get(setoranId)?.status
        // Jangan timpa keputusan yang baru dibuat di layar dan belum sempat terkirim.
        db.setoran().change(setoranId) { if (it.pendingVerdict == null) it.copy(status = status) else it }
        return hasNews || before != status
    }

    /** Memasukkan setoran yang dibagikan orang lain ke kotak Periksa, lalu mengunduh rekamannya. */
    suspend fun openShared(fileId: String): String {
        db.setoran().getByDriveId(fileId)?.let { return it.id }
        val file = drive.getFile(fileId)
        val item = file.toSetoran(if (file.owners.any { it.me }) Box.MINE else Box.REVIEW)
        db.setoran().insert(item)
        ensureAudio(item.id)
        return item.id
    }

    suspend fun ensureAudio(id: String): File {
        val item = requireNotNull(db.setoran().get(id))
        item.audioPath?.let(::File)?.takeIf { it.exists() }?.let { return it }
        val target = File(audioDir, "$id.m4a")
        drive.download(requireNotNull(item.driveFileId), target)
        db.setoran().change(id) { it.copy(audioPath = target.path) }
        return target
    }

    /** Mengembalikan daftar setoran dari Drive, misalnya setelah ganti HP. Audio diunduh saat dibuka. */
    suspend fun restore(): Int {
        val known = db.setoran().all().mapNotNull { it.driveFileId }.toSet()
        val files = drive.listSetoran().filter { it.id !in known }
        return files.count { db.setoran().insert(it.toSetoran(Box.MINE)) != -1L }
    }

    private fun Setoran.fileName(): String {
        val date = Instant.ofEpochMilli(createdAt).atZone(ZoneId.systemDefault()).toLocalDate()
        return "$title · $date.m4a"
    }

    /** Nilai kosong ditulis apa adanya, supaya PATCH menghapus surat yang dibatalkan pengguna. */
    private fun Setoran.toProperties() = mapOf(
        "surah" to surah?.toString().orEmpty(),
        "dari" to ayahFrom?.toString().orEmpty(),
        "sampai" to ayahTo?.toString().orEmpty(),
        "perbaikan" to revisionOf.orEmpty(),
        "durasi" to durationMs.toString(),
    )

    private fun DriveFile.toSetoran(box: Box) = Setoran(
        id = UUID.randomUUID().toString(),
        box = box,
        createdAt = createdTime?.toEpochMs() ?: System.currentTimeMillis(),
        durationMs = appProperties["durasi"]?.toLongOrNull() ?: 0,
        surah = appProperties["surah"]?.toIntOrNull()?.takeIf { it in 1..114 },
        ayahFrom = appProperties["dari"]?.toIntOrNull(),
        ayahTo = appProperties["sampai"]?.toIntOrNull(),
        revisionOf = appProperties["perbaikan"]?.ifEmpty { null },
        ownerName = owners.firstOrNull()?.displayName,
        status = if (box == Box.REVIEW || shared) Status.SENT else Status.DRAFT,
        driveFileId = id,
    )

    private fun String.toEpochMs() = runCatching { Instant.parse(this).toEpochMilli() }.getOrNull()
}
