package app.tubenest.ui

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.size
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tubenest.App
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tubenest.core.FileNames
import app.tubenest.core.Links
import app.tubenest.core.MP3_BITRATES
import app.tubenest.core.PlaylistDetails
import app.tubenest.core.VIDEO_QUALITIES
import app.tubenest.core.formatBytes
import app.tubenest.core.formatDuration
import app.tubenest.core.qualityName
import app.tubenest.core.roughBytes
import app.tubenest.data.AppSettings
import app.tubenest.data.DownloadItem
import app.tubenest.data.Kind

/** One quality for the whole playlist, and a tick for every entry. */
@Composable
fun PlaylistPicker(p: PlaylistDetails, music: Boolean, settings: AppSettings, onClose: () -> Unit, onStart: (List<DownloadItem>) -> Unit) {
    val context = LocalContext.current
    var kind by rememberSaveable { mutableStateOf(if (music) Kind.AUDIO else Kind.VIDEO) }
    var sound by rememberSaveable { mutableStateOf(true) }
    var quality by rememberSaveable { mutableIntStateOf(settings.videoQuality) }
    var kbps by rememberSaveable { mutableIntStateOf(settings.mp3Bitrate) }
    var off by rememberSaveable { mutableStateOf(setOf<String>()) }

    val q = if (kind == Kind.AUDIO) kbps else quality
    val withSound = sound || kind == Kind.AUDIO
    val picked = remember(p, off) { p.entries.filter { it.videoId !in off } }
    fun size(quality: Int) = picked.sumOf { roughBytes(kind, quality, it.durationSec, withSound) }
    val space = remember { context.filesDir.usableSpace }
    val fits = size(q) < space

    fun build(): List<DownloadItem> {
        val folder = FileNames.folder(p.title)
        val now = System.currentTimeMillis()
        return p.entries.mapIndexedNotNull { i, e ->
                if (e.videoId in off) null else DownloadItem(
                    videoId = e.videoId, title = e.title, author = e.author, thumbnail = Links.thumbnail(e.videoId), durationSec = e.durationSec,
                    kind = kind, quality = q, withSound = withSound, format = "", expectedBytes = roughBytes(kind, q, e.durationSec, withSound),
                    createdAt = now + i, folder = folder, track = FileNames.track(i + 1, p.entries.size),
                )
            }
    }
    val mine by App.of(context).queue.items.collectAsStateWithLifecycle()
    // Any quality counts, because a video without the chosen one is saved in a lower one.
    val owned = remember(mine, kind, withSound) {
        mine.orEmpty().filter { !it.missing && it.kind == kind && it.withSound == withSound && it.clip == null }.map { it.videoId }.toSet()
    }
    var again by remember { mutableStateOf(false) }
    val start = withStoragePermission { onStart(build().filter { again || it.videoId !in owned }) }
    val old = picked.count { it.videoId in owned }
    var ask by remember { mutableStateOf(false) }
    if (ask) BackDialog(
        { ask = false }, if (old == picked.size) "Already downloaded" else "$old of ${picked.size} already downloaded",
        "They are in your downloads. Downloading them again saves second copies.",
        confirm = { if (old < picked.size) TextButton({ ask = false; again = false; start() }) { Text("Skip them, download ${picked.size - old}") } },
        dismiss = {
            TextButton({ ask = false; again = true; start() }) { Text("Download all again") }
            TextButton({ ask = false }) { Text("Cancel") }
        },
    )

    val top: @Composable () -> Unit = {
        SheetTop(onClose) { Column {
            Text(p.title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                listOf(p.author, "${p.entries.size} videos", formatDuration(p.entries.sumOf { it.durationSec })).filter { it.isNotEmpty() }.joinToString(", "),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } }
    }
    val head: @Composable () -> Unit = {
        Segmented(
            Kind.entries, kind, { if (it == Kind.VIDEO) "Video" else "MP3" }, { kind = it }, Modifier.fillMaxWidth(),
            icon = { if (it == Kind.VIDEO) Icons.Rounded.Movie else Icons.Rounded.MusicNote },
        )
        if (kind == Kind.VIDEO) Segmented(
            listOf(true, false), sound, { if (it) "With sound" else "No sound" }, { sound = it }, Modifier.fillMaxWidth(),
            icon = { if (it) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff },
        )
        if (kind == Kind.VIDEO) Tiles(VIDEO_QUALITIES, { it == quality }, { quality = it }) { Triple("${it}p", qualityName(it).orEmpty(), "~" + formatBytes(size(it))) }
        else Tiles(MP3_BITRATES, { it == kbps }, { kbps = it }) { Triple("$it kbps", "", "~" + formatBytes(size(it))) }
        if (kind == Kind.VIDEO) Text(
            "Videos that don't have this quality are saved in the next lower one.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    val button: @Composable () -> Unit = {
        PrimaryButton(
            when {
                picked.isEmpty() -> "Nothing selected"
                !fits -> "Not enough free space"
                else -> "Download ${picked.size}, about ${formatBytes(size(q))}"
            },
            { if (old > 0) ask = true else { again = false; start() } }, Modifier.fillMaxWidth(), Icons.Rounded.Download, enabled = fits && picked.isNotEmpty(),
        )
    }
    fun LazyListScope.entries() {
        item("select") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${picked.size} of ${p.entries.size} selected", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                TextButton({ off = if (off.isEmpty()) p.entries.map { it.videoId }.toSet() else emptySet() }) {
                    Text(if (off.isEmpty()) "Select none" else "Select all", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        itemsIndexed(p.entries, { _, e -> e.videoId }) { i, e ->
            val on = e.videoId !in off
            Row(
                Modifier.fillMaxWidth().toggleable(on, role = Role.Checkbox) { off = if (it) off - e.videoId else off + e.videoId }.heightIn(min = 60.dp).padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ThumbBox(Links.thumbnail(e.videoId), Modifier.width(84.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("${i + 1}. ${e.title}", style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOfNotNull(e.author.ifEmpty { null }, e.durationSec.takeIf { it > 0 }?.let(::formatDuration)).joinToString(", "),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                if (e.videoId in owned) Icon(Icons.Rounded.DownloadDone, "Already downloaded", Modifier.padding(start = 8.dp).size(20.dp), MaterialTheme.colorScheme.secondary)
                Checkbox(on, null, Modifier.padding(start = 8.dp))
            }
        }
    }

    val left = rememberScrollState()
    val list = rememberLazyListState()
    val scrolled = { if (list.firstVisibleItemIndex > 0) Int.MAX_VALUE else list.firstVisibleItemScrollOffset }
    Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 16.dp)) {
        top()
        BoxWithConstraints(Modifier.weight(1f, fill = false)) {
            if (maxWidth >= 600.dp) Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Column(Modifier.weight(1f).fadeTop { left.value }.verticalScroll(left).padding(top = UNDER_TOP), Arrangement.spacedBy(12.dp)) { head(); button() }
                LazyColumn(Modifier.weight(1f).fadeTop(scrolled), list, PaddingValues(top = UNDER_TOP)) { entries() }
            } else Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                LazyColumn(Modifier.weight(1f, fill = false).fadeTop(scrolled), list, PaddingValues(top = UNDER_TOP)) {
                    item("head") { Column(Modifier.padding(bottom = 6.dp), Arrangement.spacedBy(14.dp)) { head() } }
                    entries()
                }
                button()
            }
        }
    }
}
