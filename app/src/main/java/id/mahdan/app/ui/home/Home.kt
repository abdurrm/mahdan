package id.mahdan.app.ui.home

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import id.mahdan.app.Container
import id.mahdan.app.R
import id.mahdan.app.domain.Box
import id.mahdan.app.domain.Setoran
import id.mahdan.app.domain.formatTime
import id.mahdan.app.ui.EmptyState
import id.mahdan.app.ui.StatusPill
import id.mahdan.app.work.Work
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class HomeState(
    val mine: List<Setoran> = emptyList(),
    val review: List<Setoran> = emptyList(),
    val driveConnected: Boolean = false,
    val loading: Boolean = true,
)

class HomeViewModel(container: Container, private val context: Context) : ViewModel() {
    val state = combine(
        container.db.setoran().observe(Box.MINE),
        container.db.setoran().observe(Box.REVIEW),
        container.settings.settings,
    ) { mine, review, settings ->
        HomeState(mine, review, settings.driveConnected, loading = false)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeState())

    fun refresh() = Work.syncNow(context)
}

@Composable
fun HomeRoute(
    viewModel: HomeViewModel,
    busy: Boolean,
    onRecord: () -> Unit,
    onOpen: (String) -> Unit,
    onSettings: () -> Unit,
    onOpenLink: (String) -> Unit,
    onConnectDrive: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.refresh() }
    HomeScreen(state, busy, onRecord, onOpen, onSettings, onOpenLink, onConnectDrive)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: HomeState,
    busy: Boolean = false,
    onRecord: () -> Unit = {},
    onOpen: (String) -> Unit = {},
    onSettings: () -> Unit = {},
    onOpenLink: (String) -> Unit = {},
    onConnectDrive: () -> Unit = {},
    initialBox: Box = Box.MINE,
) {
    var box by rememberSaveable { mutableStateOf(initialBox) }
    var pasting by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (box == Box.MINE) "Setoran saya" else "Perlu disimak") },
                actions = {
                    IconButton(onSettings) { Icon(painterResource(R.drawable.ic_tune), "Pengaturan") }
                },
            )
        },
        floatingActionButton = {
            if (box == Box.MINE) {
                ExtendedFloatingActionButton(
                    onClick = onRecord,
                    icon = { Icon(painterResource(R.drawable.ic_mic), null) },
                    text = { Text("Rekam setoran") },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                )
            }
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = box == Box.MINE,
                    onClick = { box = Box.MINE },
                    icon = { Icon(painterResource(R.drawable.ic_list), null) },
                    label = { Text("Setoran") },
                )
                NavigationBarItem(
                    selected = box == Box.REVIEW,
                    onClick = { box = Box.REVIEW },
                    icon = { Icon(painterResource(R.drawable.ic_listen), null) },
                    label = { Text("Simak") },
                )
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            val items = if (box == Box.MINE) state.mine else state.review
            when {
                state.loading -> Unit
                items.isEmpty() && box == Box.MINE -> EmptyState(
                    R.drawable.ic_mark,
                    "Belum ada setoran",
                    "Rekam hafalan pertamamu. Nama surat boleh diisi nanti.",
                )
                items.isEmpty() -> EmptyState(
                    R.drawable.ic_listen,
                    "Belum ada yang perlu disimak",
                    "Buka tautan yang dikirim santri lewat WhatsApp atau email, atau tempel di sini.",
                ) {
                    Button({ pasting = true }, enabled = !busy) { Text("Tempel tautan") }
                }
                else -> LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
                    if (box == Box.MINE && !state.driveConnected) {
                        item { DriveBanner(onConnectDrive, enabled = !busy) }
                    }
                    if (box == Box.REVIEW) {
                        item {
                            TextButton({ pasting = true }, Modifier.padding(horizontal = 12.dp), enabled = !busy) {
                                Text("Tempel tautan setoran")
                            }
                        }
                    }
                    items(items, key = { it.id }) {
                        SetoranRow(it) { onOpen(it.id) }
                        HorizontalDivider(Modifier.padding(horizontal = 20.dp))
                    }
                }
            }
        }
    }
    if (pasting) {
        PasteDialog(onDismiss = { pasting = false }) {
            pasting = false
            onOpenLink(it)
        }
    }
}

@Composable
private fun DriveBanner(onConnect: () -> Unit, enabled: Boolean) {
    Card(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
    ) {
        Column(Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 8.dp)) {
            Text("Rekaman baru ada di HP ini", style = MaterialTheme.typography.titleMedium)
            Text("Hubungkan Google Drive untuk mencadangkan dan mengirimnya ke ustadz.")
            TextButton(onConnect, enabled = enabled) { Text("Hubungkan Drive") }
        }
    }
}

@Composable
private fun SetoranRow(item: Setoran, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(item.title, style = MaterialTheme.typography.titleMedium)
            val who = item.ownerName?.takeIf { item.box == Box.REVIEW }
            Text(
                listOfNotNull(who, formatDate(item.createdAt), formatTime(item.durationMs)).joinToString(" · "),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
            item.syncError?.let {
                Text(
                    "Gagal disinkronkan: $it",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        StatusPill(item.status)
    }
}

@Composable
private fun PasteDialog(onDismiss: () -> Unit, onOpen: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Buka setoran") },
        text = {
            OutlinedTextField(text, { text = it }, label = { Text("Tautan atau pesan dari santri") }, maxLines = 4)
        },
        confirmButton = { TextButton({ onOpen(text) }, enabled = text.isNotBlank()) { Text("Buka") } },
        dismissButton = { TextButton(onDismiss) { Text("Batal") } },
    )
}

private val dateFormat = DateTimeFormatter.ofPattern("d MMM, HH.mm", Locale.forLanguageTag("id"))

fun formatDate(ms: Long): String = dateFormat.format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))
