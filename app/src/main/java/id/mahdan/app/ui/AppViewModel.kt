package id.mahdan.app.ui

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.mahdan.app.Container
import id.mahdan.app.domain.ShareLink
import id.mahdan.app.drive.ConsentRequired
import id.mahdan.app.drive.DriveException
import id.mahdan.app.work.Work
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

sealed interface AppEvent {
    /** Layar persetujuan Google atau Google Picker harus ditampilkan. */
    data class Resolve(val intent: PendingIntent) : AppEvent
    data class Open(val setoranId: String) : AppEvent
    data class Message(val text: String) : AppEvent
}

/** Alur yang melibatkan layar Google: menghubungkan Drive dan membuka setoran kiriman orang lain. */
class AppViewModel(private val container: Container, private val appContext: Context) : ViewModel() {
    private sealed interface Task {
        data object Connect : Task
        data class OpenFile(val fileId: String, val picked: Boolean = false) : Task
    }

    private val events = Channel<AppEvent>(Channel.BUFFERED)
    val event = events.receiveAsFlow()

    private val _busy = MutableStateFlow(false)
    val busy = _busy.asStateFlow()

    private var waiting: Task? = null

    fun connectDrive() = run(Task.Connect)

    fun openLink(text: String) {
        val fileId = ShareLink.parse(text)
        if (fileId == null) {
            events.trySend(AppEvent.Message("Tautan setoran tidak ditemukan di teks itu"))
        } else {
            run(Task.OpenFile(fileId))
        }
    }

    fun openSetoran(id: String) {
        events.trySend(AppEvent.Open(id))
    }

    fun onResolved(data: Intent?) {
        val task = waiting ?: return
        waiting = null
        try {
            container.auth.finish(data)
        } catch (e: Exception) {
            events.trySend(AppEvent.Message("Izin Google Drive belum diberikan"))
            return
        }
        run(task)
    }

    private fun run(task: Task) {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            try {
                when (task) {
                    Task.Connect -> connect()
                    is Task.OpenFile -> open(task)
                }
            } catch (e: ConsentRequired) {
                waiting = task
                events.send(AppEvent.Resolve(e.intent))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                events.send(AppEvent.Message(e.message ?: "Terjadi kesalahan"))
            } finally {
                _busy.value = false
            }
        }
    }

    private suspend fun connect() {
        container.auth.token()
        container.settings.setDriveConnected(true)
        val restored = container.sync.restore()
        Work.syncNow(appContext)
        val extra = if (restored > 0) ", $restored setoran dipulihkan" else ""
        events.send(AppEvent.Message("Google Drive terhubung$extra"))
    }

    private suspend fun open(task: Task.OpenFile) {
        try {
            val id = container.sync.openShared(task.fileId)
            container.settings.setDriveConnected(true)
            Work.syncNow(appContext)
            events.send(AppEvent.Open(id))
        } catch (e: DriveException) {
            if (!e.isNotGranted) throw e
            // Akses drive.file baru berlaku setelah berkasnya dipilih sekali di Google Picker.
            val picker = if (task.picked) null else container.auth.pickerIntent(task.fileId)
            if (picker == null) {
                events.send(
                    AppEvent.Message("Setoran tidak bisa dibuka. Pastikan santri membagikannya ke akun Google di HP ini."),
                )
            } else {
                waiting = task.copy(picked = true)
                events.send(AppEvent.Resolve(picker))
            }
        }
    }
}
