package id.mahdan.app.ui.detail

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.mahdan.app.BuildConfig
import id.mahdan.app.Container
import id.mahdan.app.audio.AudioDecoder
import id.mahdan.app.audio.Player
import id.mahdan.app.audio.PlayerState
import id.mahdan.app.audio.SPEECH_RATE
import id.mahdan.app.audio.toPeaks
import id.mahdan.app.domain.AiState
import id.mahdan.app.domain.Mentor
import id.mahdan.app.domain.Note
import id.mahdan.app.domain.NoteAuthor
import id.mahdan.app.domain.NoteKind
import id.mahdan.app.domain.Passage
import id.mahdan.app.domain.Setoran
import id.mahdan.app.domain.ShareLink
import id.mahdan.app.domain.Status
import id.mahdan.app.domain.Verdict
import id.mahdan.app.ui.record.RecordViewModel
import id.mahdan.app.work.Work
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DetailState(
    val item: Setoran? = null,
    val notes: List<Note> = emptyList(),
    val mentors: List<Mentor> = emptyList(),
    val driveConnected: Boolean = false,
    val aiEnabled: Boolean = false,
    /** Setoran asal, bila rekaman ini adalah perbaikan. */
    val original: Setoran? = null,
    val audioError: String? = null,
    val audioReady: Boolean = false,
    val deleted: Boolean = false,
)

private data class Local(
    val original: Setoran? = null,
    val audioError: String? = null,
    val audioReady: Boolean = false,
    val deleted: Boolean = false,
)

class DetailViewModel(
    private val container: Container,
    private val context: Context,
    private val id: String,
) : ViewModel() {
    private val db = container.db
    private val player = Player(context)
    private val local = MutableStateFlow(Local())
    val playerState: StateFlow<PlayerState> = player.state

    val state = combine(
        db.setoran().observe(id),
        db.notes().observe(id),
        db.mentors().observe(),
        container.settings.settings,
        local,
    ) { item, notes, mentors, settings, l ->
        DetailState(
            item, notes, mentors, settings.driveConnected, settings.aiEnabled,
            l.original, l.audioError, l.audioReady, l.deleted,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DetailState())

    init {
        viewModelScope.launch { player.trackPosition() }
        loadAudio()
        viewModelScope.launch {
            val original = db.setoran().get(id)?.revisionOf?.let { db.setoran().getByDriveId(it) }
            local.value = local.value.copy(original = original)
        }
    }

    fun loadAudio() {
        viewModelScope.launch {
            local.value = local.value.copy(audioError = null)
            try {
                val file = container.sync.ensureAudio(id)
                player.load(file)
                local.value = local.value.copy(audioReady = true)
                if (db.setoran().get(id)?.peaks?.isEmpty() == true) {
                    val samples = AudioDecoder.decode(file)
                    db.setoran().change(id) {
                        it.copy(
                            peaks = samples.toPeaks(RecordViewModel.PEAK_COUNT),
                            durationMs = samples.size * 1000L / SPEECH_RATE,
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                local.value = local.value.copy(audioError = "Rekaman belum bisa dimuat: ${e.message}")
            }
        }
    }

    fun toggle() = player.toggle()
    fun seekTo(ms: Long) = player.seekTo(ms)
    fun setSpeed(speed: Float) = player.setSpeed(speed)

    fun playNote(note: Note) {
        val start = note.startMs ?: return
        player.playRange(start, note.endMs ?: (start + 3_000))
    }

    fun playRange(startMs: Long, endMs: Long) = player.playRange(startMs, endMs)

    fun pausePlayback() {
        if (player.state.value.playing) player.toggle()
    }

    fun setPassage(passage: Passage) = change {
        it.copy(
            surah = passage.surah,
            ayahFrom = passage.ayahFrom,
            ayahTo = passage.ayahTo,
            metaDirty = it.driveFileId != null,
        )
    }

    fun share(emails: List<String>) = change {
        it.copy(pendingShare = (it.pendingShare + emails - it.sharedWith.toSet()).distinct())
    }

    fun shareLink(): String? = state.value.item?.driveFileId?.let { ShareLink.create(BuildConfig.LINK_BASE, it) }

    fun saveMentor(mentor: Mentor) {
        viewModelScope.launch { db.mentors().upsert(mentor) }
    }

    fun analyze() {
        viewModelScope.launch {
            db.setoran().change(id) { it.copy(aiState = AiState.QUEUED, aiMessage = null) }
            Work.analyze(context, id)
        }
    }

    fun addNote(startMs: Long, endMs: Long, kind: NoteKind, text: String) {
        viewModelScope.launch {
            db.notes().upsert(
                Note(
                    id = UUID.randomUUID().toString(),
                    setoranId = id,
                    author = NoteAuthor.REVIEWER,
                    startMs = startMs,
                    endMs = endMs,
                    kind = kind,
                    text = text.trim(),
                    createdAt = System.currentTimeMillis(),
                ),
            )
            Work.syncNow(context)
        }
    }

    fun deleteNote(note: Note) {
        viewModelScope.launch { db.notes().delete(note.id) }
    }

    fun setDone(note: Note, done: Boolean) {
        viewModelScope.launch { db.notes().setDone(note.id, done) }
    }

    fun decide(verdict: Verdict) = change {
        it.copy(
            pendingVerdict = verdict,
            status = if (verdict == Verdict.ACCEPTED) Status.ACCEPTED else Status.NEEDS_FIX,
        )
    }

    fun delete(alsoDrive: Boolean) {
        viewModelScope.launch {
            val item = db.setoran().get(id) ?: return@launch
            if (alsoDrive && item.driveFileId != null) {
                try {
                    container.drive.trash(item.driveFileId)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    local.value = local.value.copy(audioError = "Berkas di Drive belum terhapus: ${e.message}")
                    return@launch
                }
            }
            item.audioPath?.let { File(it).delete() }
            db.setoran().delete(id)
            local.value = local.value.copy(deleted = true)
        }
    }

    private fun change(block: (Setoran) -> Setoran) {
        viewModelScope.launch {
            db.setoran().change(id, block)
            Work.syncNow(context)
        }
    }

    override fun onCleared() = player.release()
}
