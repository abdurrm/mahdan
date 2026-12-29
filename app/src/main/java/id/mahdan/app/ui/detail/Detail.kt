package id.mahdan.app.ui.detail

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.mahdan.app.R
import id.mahdan.app.audio.PlayerState
import id.mahdan.app.domain.AiState
import id.mahdan.app.domain.Box
import id.mahdan.app.domain.Mentor
import id.mahdan.app.domain.Note
import id.mahdan.app.domain.NoteAuthor
import id.mahdan.app.domain.NoteKind
import id.mahdan.app.domain.Passage
import id.mahdan.app.domain.Setoran
import id.mahdan.app.domain.Status
import id.mahdan.app.domain.Verdict
import id.mahdan.app.domain.formatTime
import id.mahdan.app.ui.BackButton
import id.mahdan.app.ui.PassageSheet
import id.mahdan.app.ui.StatusPill
import id.mahdan.app.ui.home.formatDate
import id.mahdan.app.ui.settings.MentorDialog

class DetailActions(
    val onBack: () -> Unit = {},
    val onToggle: () -> Unit = {},
    val onSeek: (Long) -> Unit = {},
    val onSpeed: (Float) -> Unit = {},
    val onPause: () -> Unit = {},
    val onPlayNote: (Note) -> Unit = {},
    val onPlayRange: (Long, Long) -> Unit = { _, _ -> },
    val onRetryAudio: () -> Unit = {},
    val onPassage: (Passage) -> Unit = {},
    val onShare: (List<String>) -> Unit = {},
    val onShareLink: () -> Unit = {},
    val onSaveMentor: (Mentor) -> Unit = {},
    val onAnalyze: () -> Unit = {},
    val onAddNote: (Long, Long, NoteKind, String) -> Unit = { _, _, _, _ -> },
    val onDeleteNote: (Note) -> Unit = {},
    val onDone: (Note, Boolean) -> Unit = { _, _ -> },
    val onDecide: (Verdict) -> Unit = {},
    val onDelete: (Boolean) -> Unit = {},
    val onRecordRevision: (String) -> Unit = {},
    val onOpen: (String) -> Unit = {},
    val onConnectDrive: () -> Unit = {},
)

@Composable
fun DetailRoute(
    viewModel: DetailViewModel,
    onBack: () -> Unit,
    onRecordRevision: (String) -> Unit,
    onOpen: (String) -> Unit,
    onConnectDrive: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val player by viewModel.playerState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(state.deleted) { if (state.deleted) onBack() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.pausePlayback() }
    DetailScreen(
        state,
        player,
        DetailActions(
            onBack = onBack,
            onToggle = viewModel::toggle,
            onSeek = viewModel::seekTo,
            onSpeed = viewModel::setSpeed,
            onPause = viewModel::pausePlayback,
            onPlayNote = viewModel::playNote,
            onPlayRange = viewModel::playRange,
            onRetryAudio = viewModel::loadAudio,
            onPassage = viewModel::setPassage,
            onShare = viewModel::share,
            onShareLink = {
                viewModel.shareLink()?.let { link ->
                    val text = "Assalamu'alaikum, mohon disimak setoran ${state.item?.title}:\n$link"
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
                    context.startActivity(Intent.createChooser(send, null))
                }
            },
            onSaveMentor = viewModel::saveMentor,
            onAnalyze = viewModel::analyze,
            onAddNote = viewModel::addNote,
            onDeleteNote = viewModel::deleteNote,
            onDone = viewModel::setDone,
            onDecide = viewModel::decide,
            onDelete = viewModel::delete,
            onRecordRevision = onRecordRevision,
            onOpen = onOpen,
            onConnectDrive = onConnectDrive,
        ),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScreen(state: DetailState, player: PlayerState, actions: DetailActions = DetailActions()) {
    val item = state.item
    var editingPassage by rememberSaveable { mutableStateOf(false) }
    var sharing by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    var deciding by rememberSaveable { mutableStateOf<Verdict?>(null) }
    // Titik saat pembimbing menekan "Tandai"; lembar catatan bekerja mundur dari sini.
    var markedAt by rememberSaveable { mutableStateOf<Long?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(item?.title.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { BackButton(actions.onBack) },
                actions = {
                    if (item != null) {
                        IconButton({ deleting = true }) { Icon(painterResource(R.drawable.ic_delete), "Hapus") }
                    }
                },
            )
        },
        bottomBar = {
            if (item != null) {
                BottomActions(
                    state = state,
                    positionMs = player.positionMs,
                    onShare = { sharing = true },
                    onMark = {
                        actions.onPause()
                        markedAt = player.positionMs
                    },
                    onDecide = { deciding = it },
                    actions = actions,
                )
            }
        },
    ) { padding ->
        if (item == null) return@Scaffold
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = 24.dp)) {
            item { Header(state, item, onEditPassage = { editingPassage = true }, actions) }
            item { PlayerPanel(state, item, player, actions) }

            val fromMentor = state.notes.filter { it.author == NoteAuthor.REVIEWER }
            val fromAi = state.notes.filter { it.author == NoteAuthor.AI }
            item { SectionTitle(if (item.box == Box.MINE) "Catatan pembimbing" else "Catatanmu") }
            if (fromMentor.isEmpty()) {
                item {
                    Hint(
                        when {
                            item.box == Box.REVIEW -> "Putar rekaman, lalu tekan Tandai begitu mendengar kesalahan."
                            item.status == Status.DRAFT -> "Kirim setoran ini agar bisa disimak pembimbing."
                            else -> "Belum ada catatan."
                        },
                    )
                }
            }
            items(fromMentor, key = { it.id }) { NoteRow(it, item.box, actions) }

            if (item.box == Box.MINE && (state.aiEnabled || fromAi.isNotEmpty())) {
                item { AiHeader(state, item, hasFindings = fromAi.isNotEmpty(), actions) }
                items(fromAi, key = { it.id }) { NoteRow(it, item.box, actions) }
            }
        }
    }

    if (editingPassage && item != null) {
        PassageSheet(item.passage, onDismiss = { editingPassage = false }) {
            editingPassage = false
            actions.onPassage(it)
        }
    }
    if (sharing && item != null) {
        ShareSheet(state, item, onDismiss = { sharing = false }, actions)
    }
    markedAt?.let { at ->
        NoteSheet(
            markedAtMs = at,
            durationMs = item?.durationMs ?: 0,
            onDismiss = { markedAt = null },
            onPlay = actions.onPlayRange,
            onSave = { start, end, kind, text ->
                markedAt = null
                actions.onAddNote(start, end, kind, text)
            },
        )
    }
    deciding?.let { verdict ->
        val accept = verdict == Verdict.ACCEPTED
        AlertDialog(
            onDismissRequest = { deciding = null },
            title = { Text(if (accept) "Terima setoran ini?" else "Minta perbaikan?") },
            text = {
                val count = state.notes.count { it.author == NoteAuthor.REVIEWER }
                Text(
                    when {
                        accept -> "Santri akan melihat setorannya diterima."
                        count == 0 -> "Kamu belum menandai bagian yang salah. Santri akan diminta menyetor ulang tanpa petunjuk."
                        else -> "Santri akan diminta menyetor ulang berdasarkan $count catatanmu."
                    },
                )
            },
            confirmButton = {
                TextButton({ deciding = null; actions.onDecide(verdict) }) {
                    Text(if (accept) "Terima" else "Minta perbaikan")
                }
            },
            dismissButton = { TextButton({ deciding = null }) { Text("Batal") } },
        )
    }
    if (deleting && item != null) {
        DeleteDialog(item, onDismiss = { deleting = false }) {
            deleting = false
            actions.onDelete(it)
        }
    }
}

@Composable
private fun Header(state: DetailState, item: Setoran, onEditPassage: () -> Unit, actions: DetailActions) {
    Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FlowRow(
            itemVerticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            StatusPill(item.status)
            Text(
                listOfNotNull(item.ownerName?.takeIf { item.box == Box.REVIEW }, formatDate(item.createdAt))
                    .joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (item.pendingShare.isNotEmpty() || item.pendingVerdict != null) {
            Text("Menunggu koneksi untuk dikirim.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item.syncError?.let { Text("Gagal disinkronkan: $it", color = MaterialTheme.colorScheme.error) }
        state.original?.let { original ->
            TextButton({ actions.onOpen(original.id) }, contentPadding = PaddingValues(0.dp)) {
                Text("Perbaikan dari setoran ${formatDate(original.createdAt)}")
            }
        }
        if (item.box == Box.MINE) {
            TextButton(onEditPassage, contentPadding = PaddingValues(0.dp)) {
                Text(if (item.surah == null) "Tambah surat dan ayat" else "Ubah surat dan ayat")
            }
        }
    }
}

@Composable
private fun PlayerPanel(state: DetailState, item: Setoran, player: PlayerState, actions: DetailActions) {
    Surface(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.large,
    ) {
        Column(Modifier.padding(16.dp)) {
            Waveform(
                peaks = item.peaks,
                durationMs = item.durationMs,
                positionMs = player.positionMs,
                notes = state.notes,
                onSeek = actions.onSeek,
                modifier = Modifier.fillMaxWidth().height(104.dp),
            )
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(formatTime(player.positionMs), style = MaterialTheme.typography.labelLarge)
                Text(formatTime(item.durationMs), style = MaterialTheme.typography.labelLarge)
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton({ actions.onSeek(player.positionMs - 5_000) }, enabled = state.audioReady) { Text("−5 dtk") }
                FilledIconButton(actions.onToggle, Modifier.size(64.dp), enabled = state.audioReady) {
                    Icon(
                        painterResource(if (player.playing) R.drawable.ic_pause else R.drawable.ic_play),
                        if (player.playing) "Jeda" else "Putar",
                        Modifier.size(32.dp),
                    )
                }
                // Mad dan ghunnah lebih mudah dinilai saat diperlambat.
                TextButton({ actions.onSpeed(nextSpeed(player.speed)) }, enabled = state.audioReady) {
                    Text("${player.speed.toString().removeSuffix(".0").replace('.', ',')}×")
                }
            }
            (state.audioError ?: player.error)?.let {
                Text(it, color = MaterialTheme.colorScheme.error)
                TextButton(actions.onRetryAudio) { Text("Coba lagi") }
            }
        }
    }
}

private fun nextSpeed(current: Float) = when (current) {
    1f -> 0.75f
    0.75f -> 0.5f
    0.5f -> 1.25f
    else -> 1f
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        Modifier.padding(start = 20.dp, top = 12.dp, end = 20.dp, bottom = 4.dp),
        style = MaterialTheme.typography.titleLarge,
    )
}

@Composable
private fun Hint(text: String) {
    Text(
        text,
        Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodyLarge,
    )
}

@Composable
private fun AiHeader(state: DetailState, item: Setoran, hasFindings: Boolean, actions: DetailActions) {
    Column {
        SectionTitle("Dugaan AI")
        val working = item.aiState == AiState.QUEUED || item.aiState == AiState.RUNNING
        val text = when (item.aiState) {
            AiState.NONE -> "AI bisa menandai mad, ghunnah, atau huruf yang mungkin keliru sebelum kamu menyetor."
            AiState.QUEUED -> "Menunggu koneksi"
            AiState.RUNNING -> item.aiMessage ?: "Memeriksa"
            AiState.FAILED -> "Pemeriksaan gagal: ${item.aiMessage}"
            AiState.DONE -> listOfNotNull(
                if (hasFindings) "AI bisa keliru dan waktunya perkiraan. Pastikan ke ustadz." else "Tidak ada dugaan kesalahan. Tetap setorkan ke ustadz.",
                item.aiMessage,
            ).joinToString(" ")
        }
        Hint(text)
        if (working) {
            CircularProgressIndicator(Modifier.padding(horizontal = 20.dp).size(24.dp))
        } else if (state.aiEnabled) {
            TextButton(actions.onAnalyze, Modifier.padding(horizontal = 8.dp)) {
                Text(if (item.aiState == AiState.NONE) "Periksa dengan AI" else "Periksa ulang")
            }
        }
    }
}

@Composable
private fun NoteRow(note: Note, box: Box, actions: DetailActions) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = note.startMs != null, onClickLabel = "Putar bagian ini") { actions.onPlayNote(note) }
            .padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
    ) {
        Text(
            note.startMs?.let(::formatTime) ?: "–",
            Modifier.width(60.dp),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                listOfNotNull(note.kind.label, note.kind.lahn?.label).joinToString(" · "),
                style = MaterialTheme.typography.titleSmall,
                color = noteColor(note),
            )
            if (note.text.isNotEmpty()) {
                Text(
                    note.text,
                    style = MaterialTheme.typography.bodyLarge,
                    textDecoration = if (note.done) TextDecoration.LineThrough else null,
                )
            }
            note.authorName?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (box == Box.MINE) {
            Checkbox(note.done, { actions.onDone(note, it) })
        } else if (note.driveCommentId == null) {
            // Setelah terkirim, catatan sudah dibaca santri dan tidak ditarik diam-diam.
            IconButton({ actions.onDeleteNote(note) }) { Icon(painterResource(R.drawable.ic_delete), "Hapus catatan") }
        }
    }
    HorizontalDivider(Modifier.padding(horizontal = 20.dp))
}

@Composable
private fun BottomActions(
    state: DetailState,
    positionMs: Long,
    onShare: () -> Unit,
    onMark: () -> Unit,
    onDecide: (Verdict) -> Unit,
    actions: DetailActions,
) {
    val item = state.item ?: return
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (item.box == Box.REVIEW) {
                Button(onMark, Modifier.fillMaxWidth().height(56.dp), enabled = state.audioReady) {
                    Text("Tandai di ${formatTime(positionMs)}", style = MaterialTheme.typography.titleMedium)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton({ onDecide(Verdict.NEEDS_FIX) }, Modifier.weight(1f)) { Text("Minta perbaikan") }
                    OutlinedButton({ onDecide(Verdict.ACCEPTED) }, Modifier.weight(1f)) { Text("Terima") }
                }
            } else if (item.status == Status.NEEDS_FIX && item.driveFileId != null) {
                Button({ actions.onRecordRevision(item.driveFileId) }, Modifier.fillMaxWidth().height(56.dp)) {
                    Text("Rekam perbaikan", style = MaterialTheme.typography.titleMedium)
                }
            } else if (!state.driveConnected) {
                Button(actions.onConnectDrive, Modifier.fillMaxWidth().height(56.dp)) {
                    Text("Hubungkan Drive untuk mengirim", style = MaterialTheme.typography.titleMedium)
                }
            } else {
                Button(onShare, Modifier.fillMaxWidth().height(56.dp)) {
                    Text(
                        if (item.status == Status.DRAFT) "Kirim ke pembimbing" else "Kirim ke pembimbing lain",
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                if (item.sharedWith.isNotEmpty()) {
                    TextButton(actions.onShareLink, Modifier.fillMaxWidth()) { Text("Bagikan tautan lewat WhatsApp") }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ShareSheet(state: DetailState, item: Setoran, onDismiss: () -> Unit, actions: DetailActions) {
    val already = item.sharedWith + item.pendingShare
    var selected by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var adding by rememberSaveable { mutableStateOf(false) }
    ModalBottomSheet(onDismiss, sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))) {
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 24.dp)) {
            Text("Kirim setoran", style = MaterialTheme.typography.titleLarge)
            Text(
                "Pembimbing mendapat email dari Google Drive dan bisa mendengarkan serta memberi catatan.",
                Modifier.padding(vertical = 8.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            for (mentor in state.mentors) {
                val sent = mentor.email in already
                Row(
                    Modifier.fillMaxWidth().toggleable(sent || mentor.email in selected, !sent, Role.Checkbox) {
                        selected = if (it) selected + mentor.email else selected - mentor.email
                    }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(sent || mentor.email in selected, null, enabled = !sent)
                    Column(Modifier.padding(start = 16.dp)) {
                        Text(mentor.name, style = MaterialTheme.typography.titleMedium)
                        Text(
                            if (sent) "Sudah dikirim" else mentor.relation.label,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
            TextButton({ adding = true }, contentPadding = PaddingValues(0.dp)) { Text("Tambah pembimbing") }
            Button(
                { onDismiss(); actions.onShare(selected) },
                Modifier.fillMaxWidth().padding(top = 8.dp),
                enabled = selected.isNotEmpty(),
            ) { Text("Kirim") }
        }
    }
    if (adding) {
        MentorDialog(onDismiss = { adding = false }) {
            adding = false
            selected = selected + it.email
            actions.onSaveMentor(it)
        }
    }
}

/** Ustadz menekan Tandai sesudah mendengar kesalahan, jadi potongannya dimulai sedikit sebelumnya. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun NoteSheet(
    markedAtMs: Long,
    durationMs: Long,
    onDismiss: () -> Unit,
    onPlay: (Long, Long) -> Unit,
    onSave: (Long, Long, NoteKind, String) -> Unit,
) {
    var start by rememberSaveable { mutableLongStateOf((markedAtMs - 3_000).coerceAtLeast(0)) }
    var end by rememberSaveable { mutableLongStateOf((markedAtMs).coerceAtLeast(500)) }
    var kind by rememberSaveable { mutableStateOf<NoteKind?>(null) }
    var text by rememberSaveable { mutableStateOf("") }
    ModalBottomSheet(onDismiss, sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))) {
        Column(
            Modifier.padding(horizontal = 24.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Bagian yang salah", style = MaterialTheme.typography.titleLarge)
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton({ start = (start - 1_000).coerceAtLeast(0) }) { Text("−1 dtk") }
                TextButton({ onPlay(start, end) }, Modifier.weight(1f)) {
                    Icon(painterResource(R.drawable.ic_play), null)
                    Text(" ${formatTime(start)}–${formatTime(end)}")
                }
                TextButton({ end = (end + 1_000).coerceAtMost(durationMs.coerceAtLeast(end)) }) { Text("+1 dtk") }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (option in NoteKind.entries) {
                    FilterChip(kind == option, { kind = option }, { Text(option.label) })
                }
            }
            kind?.lahn?.let { Text(it.label, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            OutlinedTextField(
                text,
                { text = it },
                Modifier.fillMaxWidth(),
                label = { Text("Penjelasan (opsional)") },
                minLines = 2,
            )
            Button(
                { onSave(start, end, kind ?: NoteKind.OTHER, text) },
                Modifier.fillMaxWidth(),
                enabled = kind != null || text.isNotBlank(),
            ) { Text("Simpan catatan") }
        }
    }
}

@Composable
private fun DeleteDialog(item: Setoran, onDismiss: () -> Unit, onDelete: (Boolean) -> Unit) {
    val canTrash = item.box == Box.MINE && item.driveFileId != null
    var alsoDrive by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Hapus setoran?") },
        text = {
            Column {
                Text("Rekaman dan catatannya dihapus dari HP ini.")
                if (canTrash) {
                    Row(
                        Modifier.fillMaxWidth().toggleable(alsoDrive, role = Role.Checkbox) { alsoDrive = it }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(alsoDrive, null)
                        Text("Pindahkan juga ke sampah Google Drive", Modifier.padding(start = 12.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton({ onDelete(alsoDrive) }) { Text("Hapus") } },
        dismissButton = { TextButton(onDismiss) { Text("Batal") } },
    )
}
