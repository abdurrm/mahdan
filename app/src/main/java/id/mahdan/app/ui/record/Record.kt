package id.mahdan.app.ui.record

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import id.mahdan.app.Container
import id.mahdan.app.R
import id.mahdan.app.audio.AudioDecoder
import id.mahdan.app.audio.Recorder
import id.mahdan.app.audio.SPEECH_RATE
import id.mahdan.app.audio.toPeaks
import id.mahdan.app.domain.Box
import id.mahdan.app.domain.Passage
import id.mahdan.app.domain.Setoran
import id.mahdan.app.domain.formatTime
import id.mahdan.app.ui.BackButton
import id.mahdan.app.ui.PassageSheet
import id.mahdan.app.ui.theme.TimerStyle
import id.mahdan.app.work.Work
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class RecordPhase { IDLE, RECORDING, PAUSED, SAVING }

data class RecordState(
    val phase: RecordPhase = RecordPhase.IDLE,
    val elapsedMs: Long = 0,
    val levels: List<Float> = emptyList(),
    val passage: Passage = Passage(),
    val isRevision: Boolean = false,
    val message: String? = null,
    val savedId: String? = null,
)

class RecordViewModel(
    private val container: Container,
    private val context: Context,
    private val revisionOf: String?,
) : ViewModel() {
    private val recorder = Recorder(context)
    private val id = UUID.randomUUID().toString()
    private val _state = MutableStateFlow(RecordState(isRevision = revisionOf != null))
    val state = _state.asStateFlow()

    init {
        viewModelScope.launch {
            // Perbaikan memakai surat/ayat yang sama dengan setoran asalnya.
            revisionOf?.let { container.db.setoran().getByDriveId(it) }?.let { original ->
                _state.update { it.copy(passage = original.passage) }
            }
        }
        viewModelScope.launch {
            while (true) {
                if (_state.value.phase == RecordPhase.RECORDING) {
                    val level = recorder.level()
                    _state.update {
                        it.copy(elapsedMs = recorder.elapsedMs, levels = (it.levels + level).takeLast(LEVEL_COUNT))
                    }
                }
                delay(80)
            }
        }
    }

    fun setPassage(passage: Passage) = _state.update { it.copy(passage = passage) }

    fun toggle() {
        when (_state.value.phase) {
            RecordPhase.IDLE -> try {
                recorder.start(File(container.audioDir, "$id.m4a"))
                _state.update { it.copy(phase = RecordPhase.RECORDING, message = null) }
            } catch (_: Exception) {
                _state.update { it.copy(message = "Mikrofon tidak bisa dipakai. Tutup aplikasi lain yang sedang merekam.") }
            }
            RecordPhase.RECORDING -> pause()
            RecordPhase.PAUSED -> {
                recorder.resume()
                _state.update { it.copy(phase = RecordPhase.RECORDING) }
            }
            RecordPhase.SAVING -> Unit
        }
    }

    /** Android memutus mikrofon saat aplikasi di latar, jadi rekaman dijeda agar tidak berisi hening. */
    fun pause() {
        if (_state.value.phase != RecordPhase.RECORDING) return
        recorder.pause()
        _state.update { it.copy(phase = RecordPhase.PAUSED, elapsedMs = recorder.elapsedMs) }
    }

    fun permissionDenied() = _state.update {
        it.copy(message = "Izin mikrofon diperlukan untuk merekam. Aktifkan di Setelan > Aplikasi > Mahdan.")
    }

    fun save() {
        if (_state.value.phase == RecordPhase.SAVING) return
        val file = recorder.stop()
        if (file == null) {
            _state.update { it.copy(phase = RecordPhase.IDLE, elapsedMs = 0, message = "Rekaman terlalu pendek, coba lagi.") }
            return
        }
        _state.update { it.copy(phase = RecordPhase.SAVING) }
        viewModelScope.launch {
            val samples = try {
                AudioDecoder.decode(file)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Gelombang hanya hiasan; rekamannya tetap disimpan.
                ShortArray(0)
            }
            val passage = _state.value.passage
            container.db.setoran().insert(
                Setoran(
                    id = id,
                    box = Box.MINE,
                    createdAt = System.currentTimeMillis(),
                    durationMs = if (samples.isEmpty()) recorder.elapsedMs else samples.size * 1000L / SPEECH_RATE,
                    surah = passage.surah,
                    ayahFrom = passage.ayahFrom,
                    ayahTo = passage.ayahTo,
                    audioPath = file.path,
                    peaks = samples.toPeaks(PEAK_COUNT),
                    revisionOf = revisionOf,
                ),
            )
            Work.syncNow(context)
            _state.update { it.copy(savedId = id) }
        }
    }

    override fun onCleared() {
        recorder.discard()
    }

    companion object {
        const val LEVEL_COUNT = 48
        const val PEAK_COUNT = 160
    }
}

@Composable
fun RecordRoute(viewModel: RecordViewModel, onBack: () -> Unit, onSaved: (String) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val view = LocalView.current
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.toggle() else viewModel.permissionDenied()
    }

    LaunchedEffect(state.savedId) { state.savedId?.let(onSaved) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.pause() }
    // Santri membaca dari hafalan tanpa menyentuh layar; jangan biarkan layar padam.
    DisposableEffect(state.phase) {
        view.keepScreenOn = state.phase == RecordPhase.RECORDING
        onDispose { view.keepScreenOn = false }
    }

    RecordScreen(
        state = state,
        onToggle = {
            val granted = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            if (granted) viewModel.toggle() else permission.launch(Manifest.permission.RECORD_AUDIO)
        },
        onSave = viewModel::save,
        onPassage = viewModel::setPassage,
        onBack = onBack,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordScreen(
    state: RecordState,
    onToggle: () -> Unit = {},
    onSave: () -> Unit = {},
    onPassage: (Passage) -> Unit = {},
    onBack: () -> Unit = {},
) {
    var editing by rememberSaveable { mutableStateOf(false) }
    var confirming by rememberSaveable { mutableStateOf(false) }
    val started = state.phase == RecordPhase.RECORDING || state.phase == RecordPhase.PAUSED
    val leave = { if (started) confirming = true else onBack() }
    BackHandler(enabled = started) { confirming = true }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (state.isRevision) "Rekam perbaikan" else "Rekam setoran") },
                navigationIcon = { BackButton(leave) },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AssistChip(onClick = { editing = true }, label = { Text(state.passage.label ?: "Tambah surat (opsional)") })
            Spacer(Modifier.weight(1f))
            Text(formatTime(state.elapsedMs), style = TimerStyle)
            Text(
                when (state.phase) {
                    RecordPhase.IDLE -> "Siap merekam"
                    RecordPhase.RECORDING -> "Sedang merekam"
                    RecordPhase.PAUSED -> "Dijeda"
                    RecordPhase.SAVING -> "Menyimpan"
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyLarge,
            )
            LevelBars(state.levels, Modifier.fillMaxWidth().height(120.dp).padding(vertical = 24.dp))
            Text(
                state.message ?: "Letakkan HP sejengkal dari mulut, di tempat yang tenang.",
                color = if (state.message != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.weight(1f))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(32.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.Top,
            ) {
                val recording = state.phase == RecordPhase.RECORDING
                LabeledButton(if (recording) "Jeda" else if (started) "Lanjut" else "Mulai") {
                    FilledIconButton(
                        onToggle,
                        Modifier.size(88.dp),
                        enabled = state.phase != RecordPhase.SAVING,
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = if (recording) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        ),
                    ) {
                        Icon(
                            painterResource(if (recording) R.drawable.ic_pause else R.drawable.ic_mic),
                            contentDescription = null,
                            modifier = Modifier.size(40.dp),
                        )
                    }
                }
                if (started) {
                    LabeledButton("Selesai") {
                        FilledTonalIconButton(onSave, Modifier.size(88.dp), shape = CircleShape) {
                            Icon(painterResource(R.drawable.ic_check), null, Modifier.size(40.dp))
                        }
                    }
                }
            }
        }
    }

    if (editing) {
        PassageSheet(state.passage, onDismiss = { editing = false }) {
            editing = false
            onPassage(it)
        }
    }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text("Buang rekaman ini?") },
            text = { Text("Rekaman ${formatTime(state.elapsedMs)} belum disimpan.") },
            confirmButton = { TextButton({ confirming = false; onBack() }) { Text("Buang") } },
            dismissButton = { TextButton({ confirming = false }) { Text("Lanjut merekam") } },
        )
    }
}

@Composable
private fun LabeledButton(label: String, button: @Composable () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        button()
        Text(label, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun LevelBars(levels: List<Float>, modifier: Modifier) {
    val color = MaterialTheme.colorScheme.primary
    val rest = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier) {
        val count = RecordViewModel.LEVEL_COUNT
        val step = size.width / count
        for (i in 0 until count) {
            val level = levels.getOrNull(levels.size - count + i)
            // Akar kuadrat menaikkan suara pelan supaya bacaan lirih pun tampak terekam.
            val h = if (level == null) 4f else (kotlin.math.sqrt(level) * size.height).coerceAtLeast(4f)
            drawRoundRect(
                color = if (level == null) rest else color,
                topLeft = Offset(i * step + step * 0.2f, (size.height - h) / 2),
                size = Size(step * 0.6f, h),
                cornerRadius = CornerRadius(step * 0.3f),
            )
        }
    }
}
