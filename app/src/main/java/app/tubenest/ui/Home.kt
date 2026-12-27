package app.tubenest.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.media3.session.MediaController
import app.tubenest.App
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import app.tubenest.core.Links
import app.tubenest.core.Site
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tubenest.data.AppSettings
import app.tubenest.data.DownloadItem
import app.tubenest.data.Status

const val NOT_A_LINK = "That isn't a YouTube video link. In YouTube tap Share, then Copy link."
const val PLAYLIST = "This list is personal or never ends (Watch later, Liked or a mix), so it can't be downloaded. Share one video from it."

fun linkProblem(text: String?) = if (Links.isPlaylist(text)) PLAYLIST else NOT_A_LINK

@Composable
fun Home(
    s: AppSettings, items: List<DownloadItem>, controller: MediaController?,
    onLink: (text: String) -> Unit, onWatch: (Site) -> Unit, onSeeAll: () -> Unit, onHelp: () -> Unit, bottom: PaddingValues,
) {
    val active = remember(items) { items.filter { it.status != Status.DONE }.sortedWith(compareBy({ it.status != Status.RUNNING }, { it.createdAt })) }
    val done = remember(items) { items.filter { it.status == Status.DONE }.sortedByDescending { it.finishedAt }.take(6) }
    val shape = LocalWindowShape.current
    val list = rememberLazyListState()
    val update by App.of(LocalContext.current).updater.state.collectAsStateWithLifecycle()
    val offer = !update.waits(s)
    LaunchedEffect(offer) { if (offer && list.firstVisibleItemIndex <= 1) list.animateScrollToItem(0) } // it comes in above
    // New downloads are added above whatever was on screen, so bring them into view.
    val newest = active.maxOfOrNull { it.id } ?: 0
    var seen by rememberSaveable { mutableLongStateOf(newest) }
    LaunchedEffect(newest) {
        if (newest > seen) list.animateScrollToItem(0)
        seen = maxOf(seen, newest)
    }

    fun LazyListScope.news() { if (offer) item("update") { UpdateCard(update, Modifier.animateItem().padding(bottom = 8.dp)) } }
    fun LazyListScope.lists() {
        if (active.isNotEmpty()) {
            item("active") { ActiveHeading(active, Modifier.animateItem()) }
            items(active.take(HOME_LIMIT), { "a${it.id}" }) { ActiveCard(it, Modifier.animateItem()) }
            if (active.size > HOME_LIMIT) item("more") { QuietButton("See ${active.size - HOME_LIMIT} more", onSeeAll, Modifier.fillMaxWidth().animateItem()) }
        }
        if (done.isNotEmpty()) {
            item("done") {
                Row(Modifier.animateItem(), verticalAlignment = Alignment.CenterVertically) {
                    Heading("Completed", Modifier.weight(1f))
                    TextButton(onSeeAll) { Text("See all", style = MaterialTheme.typography.labelLarge) }
                }
            }
            items(done, { "d${it.id}" }) { DoneCard(it, controller, Modifier.animateItem()) }
        }
        if (active.isEmpty() && done.isEmpty()) item("steps") { Steps(onHelp, Modifier.animateItem()) }
    }

    val pad = PaddingValues(start = 20.dp, end = 20.dp, top = if (shape.short) 12.dp else 20.dp, bottom = bottom.calculateBottomPadding() + 20.dp)
    if (shape.twoPane) TwoPane(
        { Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(pad), if (shape.short) Arrangement.Top else Arrangement.Center) { Hero(onLink, onWatch, showBrand = !shape.rail) } },
        { LazyColumn(Modifier.fillMaxSize(), list, contentPadding = pad, verticalArrangement = Arrangement.spacedBy(12.dp)) { news(); lists() } },
    ) else LazyColumn(Modifier.fillMaxSize(), list, contentPadding = pad, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        news()
        item("hero") { Hero(onLink, onWatch, showBrand = !shape.rail && !shape.short) }
        lists()
    }
}

@Composable
fun Heading(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.padding(top = 8.dp, bottom = 2.dp), style = MaterialTheme.typography.titleLarge)

private const val HOME_LIMIT = 8

/** With several downloads waiting, one tap pauses, resumes or cancels all of them. */
@Composable
fun ActiveHeading(active: List<DownloadItem>, modifier: Modifier = Modifier) {
    val queue = App.of(LocalContext.current).queue
    var ask by remember { mutableStateOf(false) }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Heading("In progress, ${active.size}", Modifier.weight(1f))
        if (active.size > 1) {
            val going = active.any { it.status == Status.RUNNING || it.status == Status.QUEUED }
            TextButton({ if (going) queue.pauseAll() else queue.resumeAll() }) { Text(if (going) "Pause all" else "Resume all", style = MaterialTheme.typography.labelLarge) }
            TextButton({ ask = true }) { Text("Cancel all", style = MaterialTheme.typography.labelLarge) }
        }
    }
    if (ask) BackDialog(
        { ask = false }, "Cancel all downloads?", "Files that are already finished stay on your phone.",
        confirm = { TextButton({ ask = false; queue.cancelAll() }) { Text("Cancel ${active.size} downloads") } },
        dismiss = { TextButton({ ask = false }) { Text("Keep them") } },
    )
}

@Composable
private fun Hero(onLink: (String) -> Unit, onWatch: (Site) -> Unit, showBrand: Boolean) {
    val c = MaterialTheme.colorScheme
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    var text by rememberSaveable { mutableStateOf("") }
    var problem by rememberSaveable { mutableStateOf<String?>(null) }
    fun submit(value: String) {
        val ok = Links.shared(value) != null
        problem = if (ok) null else linkProblem(value)
        if (ok) { focus.clearFocus(); text = ""; onLink(value) }
    }

    Column {
        if (showBrand) Row(Modifier.padding(bottom = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            BrandTile(40.dp)
            Spacer(Modifier.width(12.dp))
            Text("PlayNKeep", style = MaterialTheme.typography.titleLarge)
        }
        Text("Watch it here,\nkeep what you like", style = if (LocalWindowShape.current.short) MaterialTheme.typography.titleLarge else MaterialTheme.typography.displaySmall)
        Spacer(Modifier.height(if (LocalWindowShape.current.short) 10.dp else 18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SiteTile(Site.YOUTUBE, Icons.Rounded.SmartDisplay, Color(0xFFD32F2F), Modifier.weight(1f)) { onWatch(Site.YOUTUBE) }
            SiteTile(Site.MUSIC, Icons.Rounded.MusicNote, Color(0xFF8E24AA), Modifier.weight(1f)) { onWatch(Site.MUSIC) }
        }
        Text("Or paste a link", Modifier.padding(top = 22.dp, bottom = 10.dp), style = MaterialTheme.typography.titleMedium)
        Row(
            Modifier.fillMaxWidth().height(60.dp).background(c.surfaceContainerLow, MaterialTheme.shapes.medium)
                .border(1.dp, if (problem != null) c.error else c.outlineVariant, MaterialTheme.shapes.medium).padding(start = 16.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Link, null, tint = c.onSurfaceVariant)
            BasicTextField(
                text, {
                    val pasted = it.length - text.length > 10 // a playlist id typed by hand has no recognisable end
                    text = it; problem = null
                    if (it.length > 15 && (Links.videoId(it) != null || pasted && Links.shared(it) != null)) submit(it)
                },
                Modifier.weight(1f).padding(horizontal = 12.dp), singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.onSurface), cursorBrush = SolidColor(c.primary),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { submit(text) }),
                decorationBox = { field ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (text.isEmpty()) Text("YouTube link", style = MaterialTheme.typography.bodyLarge, color = c.onSurfaceVariant)
                        field()
                    }
                },
            )
            if (text.isNotEmpty()) RoundIconButton(Icons.Rounded.Close, "Clear", { text = ""; problem = null }, filled = false)
        }
        AnimatedVisibility(problem != null) {
            Text(problem.orEmpty(), Modifier.padding(top = 8.dp, start = 4.dp), c.error, style = MaterialTheme.typography.bodyMedium)
        }
        Spacer(Modifier.height(12.dp))
        PrimaryButton(
            if (text.isBlank()) "Paste link" else "Find it",
            {
                if (text.isNotBlank()) submit(text) else {
                    val clip = context.getSystemService(android.content.ClipboardManager::class.java).primaryClip
                    val pasted = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
                    if (pasted.isNullOrBlank()) problem = "Nothing copied yet. In YouTube tap Share, then Copy link." else submit(pasted)
                }
            },
            Modifier.fillMaxWidth(), Icons.Rounded.ContentPaste,
        )
        Spacer(Modifier.height(12.dp))
    }
}

/** Opens one of the sites. Large, with its name, so it can't be missed. */
@Composable
private fun SiteTile(site: Site, icon: ImageVector, color: Color, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.pressable(MaterialTheme.shapes.large, onClick = onClick).card().defaultMinSize(minHeight = 116.dp).padding(16.dp),
        Arrangement.SpaceBetween,
    ) {
        Box(Modifier.size(44.dp).background(color, RoundedCornerShape(14.dp)), Alignment.Center) { Icon(icon, null, Modifier.size(26.dp), Color.White) }
        Text(site.label, Modifier.padding(top = 14.dp), style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun Steps(onHelp: () -> Unit, modifier: Modifier) = Column(modifier.fillMaxWidth().card().padding(20.dp), Arrangement.spacedBy(16.dp)) {
    Text("The quick way", style = MaterialTheme.typography.titleLarge)
    listOf("Tap YouTube or YouTube Music above", "Play a video or a song", "Tap Download").forEachIndexed { i, s ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(32.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape), Alignment.Center) {
                Text("${i + 1}", color = MaterialTheme.colorScheme.onPrimaryContainer, style = MaterialTheme.typography.titleSmall)
            }
            Spacer(Modifier.width(14.dp))
            Text(s, style = MaterialTheme.typography.bodyLarge)
        }
    }
    QuietButton("Open the app guide", onHelp)
}
