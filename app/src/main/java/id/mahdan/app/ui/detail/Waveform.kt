package id.mahdan.app.ui.detail

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import id.mahdan.app.domain.Lahn
import id.mahdan.app.domain.Note
import id.mahdan.app.domain.NoteAuthor

@Composable
fun noteColor(note: Note): Color = when {
    note.kind.lahn == Lahn.JALI -> MaterialTheme.colorScheme.error
    else -> MaterialTheme.colorScheme.secondary
}

/**
 * Gelombang rekaman dengan penanda catatan di atasnya. Catatan pembimbing berupa segitiga penuh,
 * dugaan AI berupa titik, sehingga asalnya terbaca tanpa mengandalkan warna.
 */
@Composable
fun Waveform(
    peaks: List<Int>,
    durationMs: Long,
    positionMs: Long,
    notes: List<Note>,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val played = MaterialTheme.colorScheme.primary
    val unplayed = MaterialTheme.colorScheme.outlineVariant
    val markers = notes.mapNotNull { n -> n.startMs?.let { Triple(it, n.author, noteColor(n)) } }
    val seek by rememberUpdatedState(onSeek)
    val total = durationMs.coerceAtLeast(1)
    val fraction = (positionMs.toFloat() / total).coerceIn(0f, 1f)

    Canvas(
        modifier
            .semantics {
                contentDescription = "Posisi rekaman, ${notes.size} catatan"
                progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
                setProgress { seek((it * total).toLong()); true }
            }
            .pointerInput(total) {
                detectTapGestures { seek((it.x / size.width * total).toLong()) }
            }
            .pointerInput(total) {
                detectHorizontalDragGestures { change, _ ->
                    seek((change.position.x / size.width).coerceIn(0f, 1f).times(total).toLong())
                }
            },
    ) {
        val top = 18.dp.toPx()
        val area = size.height - top
        val values = peaks.ifEmpty { List(80) { 4 } }
        val step = size.width / values.size
        values.forEachIndexed { i, peak ->
            val h = (peak / 100f * area).coerceAtLeast(3.dp.toPx())
            drawRoundRect(
                color = if ((i + 0.5f) / values.size <= fraction) played else unplayed,
                topLeft = Offset(i * step + step * 0.15f, top + (area - h) / 2),
                size = Size(step * 0.7f, h),
                cornerRadius = CornerRadius(step * 0.35f),
            )
        }
        for ((at, author, color) in markers) {
            val x = (at.toFloat() / total).coerceIn(0f, 1f) * size.width
            val r = 5.dp.toPx()
            val cx = x.coerceIn(r, size.width - r)
            if (author == NoteAuthor.AI) {
                drawCircle(color, r * 0.7f, Offset(cx, r))
            } else {
                drawPath(
                    Path().apply {
                        moveTo(cx - r, 0f)
                        lineTo(cx + r, 0f)
                        lineTo(cx, r * 2)
                        close()
                    },
                    color,
                )
            }
        }
        val x = fraction * size.width
        drawLine(played, Offset(x, top), Offset(x, size.height), 2.dp.toPx())
    }
}
