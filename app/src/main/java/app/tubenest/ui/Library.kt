package app.tubenest.ui

import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.layout.widthIn
import kotlinx.coroutines.launch
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.media3.session.MediaController
import app.tubenest.data.DownloadItem
import app.tubenest.data.Kind
import app.tubenest.data.Status

private const val ACTIVE_LIMIT = 4

private enum class Show(val label: String) { ALL("All"), ACTIVE("In progress"), DONE("Completed") }

/** In progress and completed together, or one of them on its own, so a long queue never hides the finished files. */
@Composable
fun Library(items: List<DownloadItem>, controller: MediaController?, bottom: PaddingValues) {
    var filter by rememberSaveable { mutableStateOf<Kind?>(null) }
    var show by rememberSaveable { mutableStateOf(Show.ALL) }
    val shown = remember(items, filter) { items.filter { filter == null || it.kind == filter } }
    val active = remember(shown, show) { if (show == Show.DONE) emptyList() else shown.filter { it.status != Status.DONE }.sortedWith(compareBy({ it.status != Status.RUNNING }, { it.createdAt })) }
    val done = remember(shown, show) { if (show == Show.ACTIVE) emptyList() else shown.filter { it.status == Status.DONE }.sortedByDescending { it.finishedAt } }
    val inList = remember(items, show) { items.filter { show == Show.ALL || (it.status == Status.DONE) == (show == Show.DONE) } }
    val short = LocalWindowShape.current.short
    val grid = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val open = { s: Show -> show = s; scope.launch { grid.scrollToItem(0) }; Unit }

    LazyVerticalGrid(
        GridCells.Adaptive(330.dp), Modifier.fillMaxSize(), grid,
        contentPadding = PaddingValues(20.dp, if (short) 12.dp else 20.dp, 20.dp, bottom.calculateBottomPadding() + 20.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item("head", { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.padding(bottom = 6.dp), Arrangement.spacedBy(14.dp)) {
                Text("Downloads", style = MaterialTheme.typography.headlineLarge)
                Segmented(Show.entries, show, { it.label }, open, Modifier.widthIn(max = 560.dp).fillMaxWidth())
                Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                    listOf(null to "All", Kind.VIDEO to "Videos", Kind.AUDIO to "Music").forEach { (kind, name) ->
                        FilterPill("$name ${inList.count { kind == null || it.kind == kind }}", filter == kind) { filter = kind }
                    }
                }
            }
        }
        val some = show == Show.ALL && active.size > ACTIVE_LIMIT + 1
        if (active.isNotEmpty()) item("active", { GridItemSpan(maxLineSpan) }) {
            // The buttons act on every download, so they only show when every download is listed.
            if (filter == null) ActiveHeading(active, Modifier.animateItem()) else Heading("In progress, ${active.size}", Modifier.animateItem())
        }
        items(if (some) active.take(ACTIVE_LIMIT) else active, { "a${it.id}" }) { ActiveCard(it, Modifier.animateItem()) }
        if (some) item("more", { GridItemSpan(maxLineSpan) }) {
            QuietButton("See all ${active.size} in progress", { open(Show.ACTIVE) }, Modifier.fillMaxWidth().animateItem())
        }
        if (done.isNotEmpty()) item("done", { GridItemSpan(maxLineSpan) }) {
            Heading("Completed, ${done.size}", Modifier.padding(top = if (active.isNotEmpty()) 12.dp else 0.dp).animateItem())
        }
        items(done, { "d${it.id}" }) { DoneCard(it, controller, Modifier.animateItem()) }
        if (active.isEmpty() && done.isEmpty()) item("empty", { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.fillMaxWidth().padding(vertical = 48.dp).animateItem(), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) {
                BrandTile(72.dp)
                Text(
                    when {
                        show == Show.ACTIVE -> "Nothing is downloading"
                        filter == Kind.AUDIO -> "No music yet"
                        filter == Kind.VIDEO -> "No videos yet"
                        else -> "Nothing here yet"
                    }, style = MaterialTheme.typography.titleLarge,
                )
                Text("Share a video from YouTube to PlayNKeep and it shows up here.", textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun FilterPill(text: String, on: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (on) c.onSurface else if (LocalGlass.current) c.surfaceContainerHighest else c.surfaceContainerHigh, label = "pill")
    val fg by animateColorAsState(if (on) c.surface else c.onSurface, label = "pill text")
    Box(
        Modifier.pressable(CircleShape, role = Role.RadioButton, onClick = onClick).semantics { selected = on }.background(bg).rim(CircleShape)
            .defaultMinSize(minHeight = 48.dp).padding(horizontal = 18.dp),
        Alignment.Center,
    ) { Text(text, color = fg, maxLines = 1, style = MaterialTheme.typography.labelLarge.tabular()) }
}
