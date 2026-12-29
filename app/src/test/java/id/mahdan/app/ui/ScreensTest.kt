package id.mahdan.app.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import id.mahdan.app.audio.PlayerState
import id.mahdan.app.domain.AiState
import id.mahdan.app.domain.Box
import id.mahdan.app.domain.Note
import id.mahdan.app.domain.NoteAuthor
import id.mahdan.app.domain.NoteKind
import id.mahdan.app.domain.Passage
import id.mahdan.app.domain.Setoran
import id.mahdan.app.domain.Status
import id.mahdan.app.domain.Verdict
import id.mahdan.app.ui.detail.DetailActions
import id.mahdan.app.ui.detail.DetailScreen
import id.mahdan.app.ui.detail.DetailState
import id.mahdan.app.ui.home.HomeScreen
import id.mahdan.app.ui.home.HomeState
import id.mahdan.app.ui.record.RecordPhase
import id.mahdan.app.ui.record.RecordScreen
import id.mahdan.app.ui.record.RecordState
import id.mahdan.app.ui.settings.SettingsScreen
import id.mahdan.app.ui.settings.SettingsState
import id.mahdan.app.ui.theme.MahdanTheme
import java.io.File
import kotlin.math.abs
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Merender tiap layar dengan data contoh. Gambarnya ditulis ke app/build/screenshots. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [35], qualifiers = "id-w411dp-h891dp-xhdpi")
class ScreensTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val day = 86_400_000L
    private val base = 1_766_900_000_000L
    private val peaks = List(160) { i -> (abs(sin(i * 0.31) * sin(i * 0.07)) * 85).toInt() + if (i % 27 < 3) 2 else 12 }

    private fun setoran(id: String, box: Box, surah: Int?, from: Int?, to: Int?, status: Status, ageDays: Int = 0) =
        Setoran(
            id = id, box = box, createdAt = base - ageDays * day, durationMs = 94_000, surah = surah,
            ayahFrom = from, ayahTo = to, status = status, peaks = peaks, ownerName = "Fulan bin Fulan",
            driveFileId = "drive-$id", sharedWith = listOf("ustadz@example.com"),
        )

    private fun note(id: String, author: NoteAuthor, at: Long, kind: NoteKind, text: String) = Note(
        id = id, setoranId = "a", author = author, startMs = at, endMs = at + 3_000, kind = kind, text = text,
        authorName = if (author == NoteAuthor.REVIEWER) "Ustadz Fulan" else null, createdAt = at,
    )

    private val notes = listOf(
        note("1", NoteAuthor.REVIEWER, 12_000, NoteKind.MAD, "Mad wajib di sini kurang panjang, tahan 4 harakat."),
        note("2", NoteAuthor.REVIEWER, 47_000, NoteKind.HARAKAT, "Terbaca fathah, seharusnya kasrah."),
        note("3", NoteAuthor.AI, 71_000, NoteKind.GHUNNAH, "Ghunnah: terdengar 1, seharusnya 2"),
    )

    private fun shot(name: String, dark: Boolean = false, content: @Composable () -> Unit) {
        compose.setContent { MahdanTheme(dark, content) }
        compose.waitForIdle()
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        File("build/screenshots").apply { mkdirs() }.resolve("$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test
    fun beranda() = shot("beranda") {
        HomeScreen(
            HomeState(
                mine = listOf(
                    setoran("a", Box.MINE, 67, 1, 10, Status.NEEDS_FIX),
                    setoran("b", Box.MINE, null, null, null, Status.DRAFT, 1),
                    setoran("c", Box.MINE, 78, 1, 20, Status.SENT, 2),
                    setoran("d", Box.MINE, 79, null, null, Status.ACCEPTED, 4),
                ),
                driveConnected = true,
                loading = false,
            ),
        )
    }

    @Test
    fun berandaKosong() = shot("beranda-kosong") { HomeScreen(HomeState(loading = false)) }

    @Test
    fun rekam() = shot("rekam") {
        RecordScreen(
            RecordState(
                phase = RecordPhase.RECORDING,
                elapsedMs = 42_000,
                levels = List(48) { abs(sin(it * 0.4f) * sin(it * 0.13f)) * 0.6f },
                passage = Passage(67, 1, 10),
            ),
        )
    }

    @Test
    fun detailSantri() = shot("detail-santri") {
        DetailScreen(
            DetailState(
                item = setoran("a", Box.MINE, 67, 1, 10, Status.NEEDS_FIX).copy(aiState = AiState.DONE),
                notes = notes, driveConnected = true, aiEnabled = true, audioReady = true,
            ),
            PlayerState(positionMs = 30_000),
        )
    }

    @Test
    fun simakUstadz() = shot("simak-ustadz", dark = true) {
        DetailScreen(
            DetailState(
                item = setoran("a", Box.REVIEW, 67, 1, 10, Status.SENT),
                notes = notes.take(2), driveConnected = true, audioReady = true,
            ),
            PlayerState(playing = true, positionMs = 52_000),
        )
    }

    @Test
    fun pengaturan() = shot("pengaturan") { SettingsScreen(SettingsState()) }

    @Test
    fun `keputusan ustadz meminta konfirmasi`() {
        val decisions = mutableListOf<Verdict>()
        compose.setContent {
            MahdanTheme {
                DetailScreen(
                    DetailState(setoran("a", Box.REVIEW, 67, 1, 10, Status.SENT), audioReady = true),
                    PlayerState(),
                    DetailActions(onDecide = { decisions += it }),
                )
            }
        }
        compose.onNodeWithText("Terima").performClick()
        assertEquals(emptyList<Verdict>(), decisions)
        compose.onNode(hasText("Santri akan melihat setorannya diterima.")).assertExists()
        compose.onAllNodes(hasText("Terima"))[1].performClick()
        assertEquals(listOf(Verdict.ACCEPTED), decisions)
    }

    @Test
    fun `AI tidak ditawarkan saat dimatikan atau pada setoran orang lain`() {
        compose.setContent {
            MahdanTheme {
                DetailScreen(DetailState(setoran("a", Box.REVIEW, 67, 1, 10, Status.SENT), aiEnabled = true), PlayerState())
            }
        }
        compose.onNodeWithText("Periksa dengan AI").assertDoesNotExist()
    }
}
