package id.mahdan.app.ui.settings

import android.Manifest
import android.os.Build
import android.util.Patterns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import id.mahdan.app.Container
import id.mahdan.app.R
import id.mahdan.app.ai.MuaalemAnalyzer
import id.mahdan.app.data.Settings
import id.mahdan.app.domain.Mentor
import id.mahdan.app.domain.Relation
import id.mahdan.app.ui.BackButton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Teks resmi dari berkas NOTICE Quran Muaalem; lisensinya mewajibkan keduanya tampil. */
object AiNotice {
    const val ID = "Guru Al-Qur'an ini adalah model kecerdasan buatan yang dapat membuat kesalahan. Ia hanya " +
        "dimaksudkan untuk membantu dan tidak boleh diandalkan. Ia bukan pengganti guru yang mahir dan berwenang, " +
        "karena Al-Qur'an hanya diterima melalui transmisi lisan (musyafahah)."
    const val AR = "هذا المعلّم القرآني نموذج ذكاء اصطناعي قد يخطئ؛ فهو للإعانة فقط ولا يُعتمد عليه، وليس بديلاً عن " +
        "معلّمٍ مُتقِنٍ مُجاز؛ لأنّ القرآن لا يُؤخذ إلا بالمشافهة."
}

data class AiCheck(val running: Boolean = false, val error: String? = null)

data class SettingsState(
    val settings: Settings = Settings(),
    val mentors: List<Mentor> = emptyList(),
    val check: AiCheck = AiCheck(),
)

class SettingsViewModel(private val container: Container) : ViewModel() {
    private val check = MutableStateFlow(AiCheck())
    val state = combine(container.settings.settings, container.db.mentors().observe(), check, ::SettingsState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsState())

    /** AI baru menyala setelah servernya terbukti menjawab. */
    fun enableAi(address: String, apiKey: String) {
        val key = apiKey.trim()
        val url = MuaalemAnalyzer.parseUrl(address)
        if (url == null) {
            check.value = AiCheck(error = "Alamat harus diawali https://")
            return
        }
        check.value = AiCheck(running = true)
        viewModelScope.launch {
            check.value = try {
                MuaalemAnalyzer(url, container.http, key).checkHealth()
                container.settings.enableAi(url.toString(), key)
                AiCheck()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AiCheck(error = "Belum bisa diaktifkan: ${e.message}")
            }
        }
    }

    fun disableAi() {
        viewModelScope.launch { container.settings.disableAi() }
    }

    fun saveMentor(mentor: Mentor) {
        viewModelScope.launch { container.db.mentors().upsert(mentor) }
    }

    fun removeMentor(mentor: Mentor) {
        viewModelScope.launch { container.db.mentors().delete(mentor) }
    }
}

@Composable
fun SettingsRoute(viewModel: SettingsViewModel, busy: Boolean, onBack: () -> Unit, onConnectDrive: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    SettingsScreen(
        state = state,
        busy = busy,
        onBack = onBack,
        onConnectDrive = {
            // Notifikasi baru berguna setelah ada masukan yang bisa datang dari Drive.
            if (Build.VERSION.SDK_INT >= 33) notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            onConnectDrive()
        },
        onEnableAi = viewModel::enableAi,
        onDisableAi = viewModel::disableAi,
        onSaveMentor = viewModel::saveMentor,
        onRemoveMentor = viewModel::removeMentor,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: SettingsState,
    busy: Boolean = false,
    onBack: () -> Unit = {},
    onConnectDrive: () -> Unit = {},
    onEnableAi: (String, String) -> Unit = { _, _ -> },
    onDisableAi: () -> Unit = {},
    onSaveMentor: (Mentor) -> Unit = {},
    onRemoveMentor: (Mentor) -> Unit = {},
) {
    var addingMentor by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        topBar = { TopAppBar(title = { Text("Pengaturan") }, navigationIcon = { BackButton(onBack) }) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            Section("Google Drive") {
                if (state.settings.driveConnected) {
                    Text("Terhubung. Rekaman tersimpan di folder Mahdan di Drive kamu.")
                } else {
                    Text("Rekaman disimpan di Drive milikmu sendiri. Mahdan hanya bisa membuka berkas yang dibuatnya atau yang kamu pilih.")
                    Button(onConnectDrive, enabled = !busy) { Text("Hubungkan Drive") }
                }
            }
            Section("Pembimbing") {
                Text("Ustadz atau orang tua yang bisa kamu kirimi setoran. Pakai alamat akun Google mereka.")
                for (mentor in state.mentors) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(mentor.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${mentor.relation.label} · ${mentor.email}",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        IconButton({ onRemoveMentor(mentor) }) {
                            Icon(painterResource(R.drawable.ic_delete), "Hapus ${mentor.name}")
                        }
                    }
                }
                TextButton({ addingMentor = true }) { Text("Tambah pembimbing") }
            }
            Section("Bantuan AI") { AiSection(state, onEnableAi, onDisableAi) }
            Section("Tentang", last = true) {
                Text("Pemeriksaan bacaan memakai Quran Muaalem oleh obadx, di bawah Quran Muaalem License 1.1.")
            }
        }
    }
    if (addingMentor) {
        MentorDialog(onDismiss = { addingMentor = false }) {
            addingMentor = false
            onSaveMentor(it)
        }
    }
}

@Composable
private fun AiSection(state: SettingsState, onEnable: (String, String) -> Unit, onDisable: () -> Unit) {
    var configuring by rememberSaveable { mutableStateOf(false) }
    // Tidak memakai kunci alamat: teks yang sedang diketik tidak boleh tertimpa.
    var address by rememberSaveable { mutableStateOf("") }
    // Sengaja bukan rememberSaveable, supaya kunci tidak ikut tertulis di status layar.
    var apiKey by remember { mutableStateOf("") }
    val enabled = state.settings.aiEnabled
    val open = !enabled && configuring

    Row(
        Modifier.fillMaxWidth().toggleable(enabled || open, role = Role.Switch) { on ->
            if (enabled) onDisable()
            if (on && address.isEmpty()) address = state.settings.aiServerUrl
            if (on && apiKey.isEmpty()) apiKey = state.settings.aiApiKey
            configuring = on
        },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text("Periksa bacaan dengan AI", style = MaterialTheme.typography.titleMedium)
            Text(
                if (enabled) "Aktif. Rekaman dikirim ke ${state.settings.aiServerUrl} hanya saat kamu menekan Periksa."
                else "Mati. Rekaman tidak dikirim ke server AI.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Switch(checked = enabled || open, onCheckedChange = null)
    }
    if (open) {
        OutlinedTextField(
            address,
            { address = it },
            Modifier.fillMaxWidth(),
            label = { Text("Alamat server Muaalem") },
            placeholder = { Text("https://") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        )
        OutlinedTextField(
            apiKey,
            { apiKey = it },
            Modifier.fillMaxWidth(),
            label = { Text("Kunci API") },
            isError = state.check.error != null,
            supportingText = { Text(state.check.error ?: "Kosongkan bila server tidak memintanya.") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        )
        Button({ onEnable(address, apiKey) }, enabled = address.isNotBlank() && !state.check.running) {
            Text(if (state.check.running) "Memeriksa server" else "Aktifkan")
        }
    }
    Text(AiNotice.ID, style = MaterialTheme.typography.bodyMedium)
    Text(
        AiNotice.AR,
        Modifier.fillMaxWidth(),
        style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Rtl),
    )
}

@Composable
private fun Section(title: String, last: Boolean = false, content: @Composable () -> Unit) {
    Column(Modifier.padding(horizontal = 20.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
        content()
    }
    if (!last) HorizontalDivider()
}

@Composable
fun MentorDialog(onDismiss: () -> Unit, onSave: (Mentor) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var relation by rememberSaveable { mutableStateOf(Relation.USTADZ) }
    val valid = name.isNotBlank() && Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tambah pembimbing") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (r in Relation.entries) {
                        FilterChip(relation == r, { relation = r }, { Text(r.label) })
                    }
                }
                OutlinedTextField(name, { name = it }, label = { Text("Nama") }, singleLine = true)
                OutlinedTextField(
                    email,
                    { email = it },
                    label = { Text("Email akun Google") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                )
            }
        },
        confirmButton = {
            TextButton({ onSave(Mentor(email.trim().lowercase(), name.trim(), relation)) }, enabled = valid) {
                Text("Simpan")
            }
        },
        dismissButton = { TextButton(onDismiss) { Text("Batal") } },
    )
}
