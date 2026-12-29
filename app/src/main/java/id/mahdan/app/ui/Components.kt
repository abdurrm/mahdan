package id.mahdan.app.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import id.mahdan.app.R
import id.mahdan.app.domain.Passage
import id.mahdan.app.domain.Status
import id.mahdan.app.domain.SurahIndex

@Composable
fun BackButton(onClick: () -> Unit) {
    IconButton(onClick) { Icon(painterResource(R.drawable.ic_back), "Kembali") }
}

@Composable
fun StatusPill(status: Status, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val (background, content) = when (status) {
        Status.DRAFT -> colors.surfaceVariant to colors.onSurfaceVariant
        Status.SENT -> colors.primaryContainer to colors.onPrimaryContainer
        Status.NEEDS_FIX -> colors.errorContainer to colors.onErrorContainer
        Status.ACCEPTED -> colors.primary to colors.onPrimary
    }
    Text(
        status.label,
        modifier.background(background, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 4.dp),
        color = content,
        style = MaterialTheme.typography.labelMedium,
    )
}

@Composable
fun EmptyState(
    @DrawableRes icon: Int,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    action: @Composable () -> Unit = {},
) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(painterResource(icon), null, Modifier.size(72.dp), tint = MaterialTheme.colorScheme.primary)
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(
            body,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        action()
    }
}

/** Memilih surat lalu rentang ayat. Semuanya boleh dikosongkan. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PassageSheet(initial: Passage, onDismiss: () -> Unit, onSave: (Passage) -> Unit) {
    var surah by rememberSaveable { mutableStateOf(initial.surah) }
    var query by rememberSaveable { mutableStateOf("") }
    var from by rememberSaveable { mutableStateOf(initial.ayahFrom?.toString().orEmpty()) }
    var to by rememberSaveable { mutableStateOf(initial.ayahTo?.toString().orEmpty()) }
    val selected = surah?.let { SurahIndex[it] }

    ModalBottomSheet(onDismiss, sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))) {
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 24.dp)) {
            Text("Surat dan ayat", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.size(16.dp))
            if (selected == null) {
                OutlinedTextField(
                    query,
                    { query = it },
                    Modifier.fillMaxWidth(),
                    label = { Text("Cari nama atau nomor surat") },
                    singleLine = true,
                )
                LazyColumn(Modifier.heightIn(max = 420.dp).padding(top = 8.dp)) {
                    items(SurahIndex.search(query), key = { it.number }) { item ->
                        Row(
                            Modifier.fillMaxWidth().clickable { surah = item.number }.padding(vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "${item.number}",
                                Modifier.width(44.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(item.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "${item.ayahCount} ayat",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
                if (initial.surah != null) {
                    TextButton({ onSave(Passage()) }) { Text("Simpan tanpa surat") }
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(selected.name, style = MaterialTheme.typography.titleMedium)
                        Text("${selected.ayahCount} ayat", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton({ surah = null; from = ""; to = "" }) { Text("Ganti") }
                }
                Row(Modifier.padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AyahField("Dari ayat", from, Modifier.weight(1f)) { from = it }
                    AyahField("Sampai ayat", to, Modifier.weight(1f)) { to = it }
                }
                val passage = Passage(surah, from.toIntOrNull(), to.toIntOrNull())
                val problem = passage.validate()
                Text(
                    problem ?: "Ayat boleh dikosongkan.",
                    color = if (problem != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Button(
                    { onSave(passage) },
                    Modifier.fillMaxWidth().padding(top = 16.dp),
                    enabled = problem == null,
                ) { Text("Simpan") }
            }
        }
    }
}

@Composable
private fun AyahField(label: String, value: String, modifier: Modifier, onChange: (String) -> Unit) {
    OutlinedTextField(
        value,
        { onChange(it.filter(Char::isDigit).take(3)) },
        modifier,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    )
}
