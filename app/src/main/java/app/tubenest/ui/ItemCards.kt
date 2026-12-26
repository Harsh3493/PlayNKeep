package app.tubenest.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.session.MediaController
import app.tubenest.App
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transform
import androidx.compose.runtime.derivedStateOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tubenest.core.formatBytes
import app.tubenest.core.formatEta
import app.tubenest.data.DownloadItem
import app.tubenest.data.Kind
import app.tubenest.data.Status
import app.tubenest.playback.play

/** A download that isn't finished: running, waiting, paused or failed. The card itself fills up. */
@Composable
fun ActiveCard(item: DownloadItem, modifier: Modifier = Modifier) {
    val brushes = LocalBrushes.current
    val queue = App.of(LocalContext.current).queue
    // Each card listens to its own download only, ten times a second at most, so the rest of the screen stays still.
    val live by remember(item.id) {
        queue.live.map { it[item.id] }.distinctUntilChanged().conflate().transform { emit(it); delay(100) }
    }.collectAsStateWithLifecycle(queue.live.value[item.id])
    val c = MaterialTheme.colorScheme
    val failed = item.status == Status.FAILED
    val running = item.status == Status.RUNNING
    val target = maxOf(if (running) live?.fraction ?: 0f else 0f, item.savedFraction) // no dip while a resumed download reconnects
    val fraction by animateFloatAsState(target, spring(1f, Spring.StiffnessLow), label = "progress")
    val percent by remember { derivedStateOf { (fraction * 100).toInt() } }
    val finishing = running && live?.finishing == true

    Column(
        modifier.fillMaxWidth().card()
            .drawBehind {
                if (!failed) drawRect(brushes.bright, size = Size(size.width * fraction, size.height), alpha = if (running) 0.13f else 0.07f)
            }
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Thumb(item, Modifier.width(112.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                Text(kindLine(item), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (!failed) Text(
                "$percent%", Modifier.padding(start = 10.dp),
                style = MaterialTheme.typography.titleLarge.tabular(), color = if (running) c.primary else c.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(12.dp))
        if (finishing) FinishingBar() else if (!failed) Box(
            Modifier.fillMaxWidth().height(6.dp).drawBehind {
                val r = CornerRadius(size.height / 2)
                drawRoundRect(c.surfaceContainerHighest, cornerRadius = r)
                if (fraction > 0) drawRoundRect(brushes.bright, size = Size((size.width * fraction).coerceAtLeast(size.height), size.height), cornerRadius = r, alpha = if (running) 1f else 0.5f)
            },
        )
        Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Text(
                when {
                    failed -> item.error ?: "The download didn't work."
                    item.status == Status.PAUSED -> "Paused"
                    item.status == Status.QUEUED -> "Waiting for a free slot"
                    finishing -> if (item.kind == Kind.AUDIO) "Converting to MP3 and saving" else if (item.withSound) "Joining picture and sound" else "Saving"
                    else -> live?.takeIf { it.speed > 0 }?.let { "${formatBytes(it.doneBytes)} of ${formatBytes(it.totalBytes)}\n${formatBytes(it.speed)}/s, ${formatEta(it.etaSec)}" } ?: "Connecting to YouTube"
                },
                Modifier.weight(1f), if (failed) c.error else c.onSurfaceVariant, style = MaterialTheme.typography.bodySmall.tabular(), minLines = if (running) 2 else 1,
            )
            AnimatedContent(item.status, label = "action") { s ->
                when (s) {
                    Status.RUNNING, Status.QUEUED -> RoundIconButton(Icons.Rounded.Pause, "Pause", { queue.pause(item.id) })
                    Status.PAUSED -> RoundIconButton(Icons.Rounded.PlayArrow, "Resume", { queue.resume(item.id) })
                    Status.FAILED -> RoundIconButton(Icons.Rounded.Refresh, "Try again", { queue.resume(item.id) })
                    Status.DONE -> Unit
                }
            }
            RoundIconButton(Icons.Rounded.Close, "Cancel download", { queue.remove(item.id, deleteFile = false) })
        }
    }
}

/** Its own composable so the endless animation only exists while it's needed. */
@Composable
private fun FinishingBar() {
    val brushes = LocalBrushes.current
    val x by rememberInfiniteTransition(label = "finishing").animateFloat(0f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "sweep")
    Box(
        Modifier.fillMaxWidth().height(6.dp).drawBehind {
            val r = CornerRadius(size.height / 2)
            val w = size.width * 0.3f
            drawRoundRect(brushes.bright, cornerRadius = r, alpha = 0.3f)
            drawRoundRect(brushes.bright, Offset((size.width - w) * x, 0f), Size(w, size.height), r)
        },
    )
}

@Composable
fun DoneCard(item: DownloadItem, controller: MediaController?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val app = App.of(context)
    val c = MaterialTheme.colorScheme
    var confirm by remember { mutableStateOf(false) }
    val menu = rememberMenu {
        listOf(
            Choice("Play", Icons.Rounded.PlayArrow) { if (item.stillThere(app)) play(context, controller, item) },
            Choice("Share file", Icons.Rounded.Share) { if (item.stillThere(app)) context.startActivity(Intent.createChooser(fileIntent(item, Intent.ACTION_SEND), null)) },
            Choice("Open with", Icons.Rounded.OpenInNew) { if (item.stillThere(app)) context.startActivity(Intent.createChooser(fileIntent(item, Intent.ACTION_VIEW), null)) },
            Choice("Delete", Icons.Rounded.Delete, danger = true) { confirm = true },
        )
    }

    Row(
        modifier.fillMaxWidth().pressable(MaterialTheme.shapes.large) {
            if (item.stillThere(app)) play(context, controller, item)
        }.card().padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Thumb(item, Modifier.width(120.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            Text("${item.tag}, ${formatBytes(item.fileBytes)}", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box {
            RoundIconButton(Icons.Rounded.MoreVert, "More options", { menu.open() }, Modifier.menuTrigger(menu).menuAnchor(menu), filled = false)
            PlainMenu(menu)
        }
    }
    if (confirm) BackDialog(
        { confirm = false }, "Delete this download?", "\"${item.title}\" will be deleted from your phone. This can't be undone.",
        confirm = { TextButton({ confirm = false; app.queue.remove(item.id, deleteFile = true) }) { Text("Delete file", color = c.error) } },
        dismiss = {
            TextButton({ confirm = false; app.queue.remove(item.id, deleteFile = false) }) { Text("Only remove from list") }
            TextButton({ confirm = false }) { Text("Keep") }
        },
    )
}

fun kindLine(item: DownloadItem) = when {
    item.kind == Kind.AUDIO -> "MP3, ${item.quality} kbps"
    item.surround -> "Video, ${item.quality}p, 5.1"
    item.withSound -> "Video, ${item.quality}p"
    else -> "Video, ${item.quality}p, no sound"
} + item.clip?.let { ", ${it.label}" }.orEmpty()

private fun fileIntent(item: DownloadItem, action: String): Intent {
    val uri = Uri.parse(item.fileUri)
    val mime = if (item.kind == Kind.AUDIO) "audio/mpeg" else "video/mp4"
    return Intent(action).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply {
        if (action == Intent.ACTION_SEND) setType(mime).putExtra(Intent.EXTRA_STREAM, uri) else setDataAndType(uri, mime)
    }
}

internal fun DownloadItem.stillThere(app: App): Boolean {
    val ok = fileUri != null && app.publisher.exists(fileUri)
    if (!ok) app.queue.refresh()
    if (!ok) Toast.makeText(app, "This file was moved or deleted.", Toast.LENGTH_SHORT).show()
    return ok
}
