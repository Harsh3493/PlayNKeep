package app.tubenest.ui.tube

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.automirrored.outlined.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.QueuePlayNext
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tubenest.core.Site
import app.tubenest.data.Mine
import app.tubenest.data.MineItem
import app.tubenest.tube.Deck
import app.tubenest.tube.Item
import app.tubenest.tube.Suggest
import app.tubenest.tube.What
import kotlinx.coroutines.CoroutineScope

/** One of the person's own lists, and what it's called. */
data class MyPage(val list: Long, val name: String)

@Composable
fun mineOf(mine: Mine, list: Long, site: Site): List<MineItem> {
    val all by mine.everything(site).collectAsStateWithLifecycle()
    return remember(all, list) { all.orEmpty().filter { it.list == list } }
}

/** Channels at the top, their newest videos below. */
@Composable
fun SubsPage(stop: Stop, mine: Mine, suggest: Suggest, scope: CoroutineScope, actions: Actions, shorts: Boolean) = Column(Modifier.fillMaxSize()) {
    val subs = mineOf(mine, Mine.SUBSCRIPTIONS, Site.YOUTUBE)
    if (subs.isEmpty()) return@Column Notice("No subscriptions yet", "Tap Subscribe under a video. The channel's new videos then show here. This stays on your phone and needs no account.")
    val key = subs.map { it.id }.sorted().joinToString(" ")
    val feed = stop.feeds.getOrPut(key) { FeedState(scope, suggest::subscriptions) { app.tubenest.tube.Feed(emptyList()) } }
    LazyRow(contentPadding = PaddingValues(horizontal = 8.dp)) {
        items(subs, { it.id }) { c ->
            Column(Modifier.width(76.dp).clickable { actions.open(c.item) }.padding(6.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
                Avatar(c.image, c.title, 56.dp)
                Text(c.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
            }
        }
    }
    FeedList(feed, stop.list(), actions, true, shorts)
}

/** History, playlists and likes, as under "You" in YouTube. */
@Composable
fun YouPage(mine: Mine, onOpen: (MyPage) -> Unit, actions: Actions, onSettings: () -> Unit, onDownloads: () -> Unit) {
    val history = mineOf(mine, Mine.HISTORY, Site.YOUTUBE)
    val lists by mine.lists(Site.YOUTUBE).collectAsStateWithLifecycle()
    LazyColumn(Modifier.fillMaxSize().testTag("you"), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Row(Modifier.fillMaxWidth().height(48.dp).padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("You", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                Press(Icons.Outlined.Settings, "YouTube settings", onClick = onSettings)
            }
            if (mine.isPaused(Mine.HISTORY, Site.YOUTUBE)) Text("Watch history is paused", Modifier.padding(horizontal = 16.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
        item {
            Row(Modifier.fillMaxWidth().clickable { onOpen(MyPage(Mine.HISTORY, "History")) }.padding(16.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("History", style = MaterialTheme.typography.titleLarge)
                Icon(Icons.Rounded.ChevronRight, "View all", Modifier.padding(start = 4.dp), MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (history.isEmpty()) Text("Videos you watch show up here. Everything on this page stays on your phone.", Modifier.padding(16.dp, 4.dp, 16.dp, 16.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            else LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(history.take(20), { it.id }) { h ->
                    Column(Modifier.width(150.dp).clickable { actions.open(h.item) }) {
                        Watched(h, Modifier.fillMaxWidth())
                        Text(h.title, Modifier.padding(top = 6.dp), maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                        Text(h.author, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        item { Text("Playlists", Modifier.padding(16.dp, 22.dp, 16.dp, 6.dp), style = MaterialTheme.typography.titleMedium) }
        item { YouRow(Icons.Outlined.AccessTime, "Watch later", null) { onOpen(MyPage(Mine.LATER, "Watch later")) } }
        item { YouRow(Icons.Outlined.ThumbUp, "Liked videos", null) { onOpen(MyPage(Mine.LIKES, "Liked videos")) } }
        items(lists, { it.id }) { l -> YouRow(Icons.AutoMirrored.Outlined.PlaylistPlay, l.name, null) { onOpen(MyPage(l.id, l.name)) } }
        item { YouRow(Icons.Outlined.Download, "Downloads", "In PlayNKeep, also without internet", onDownloads) }
    }
}

/** A picture with a red line for how much of it was seen. */
@Composable
fun Watched(h: MineItem, modifier: Modifier) = Box(modifier) {
    Still(h.item, Modifier.fillMaxWidth(), 8.dp)
    if (h.durationMs > 0) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth((h.positionMs.toFloat() / h.durationMs).coerceIn(0f, 1f)).height(3.dp).background(Red))
}

@Composable
private fun YouRow(icon: ImageVector, name: String, more: String?, onClick: () -> Unit) = Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 56.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
    Icon(icon, null, Modifier.size(24.dp))
    Column(Modifier.weight(1f).padding(horizontal = 18.dp)) {
        Text(name, style = MaterialTheme.typography.bodyLarge)
        if (more != null) Text(more, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
    Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun MyListPage(page: MyPage, stop: Stop, mine: Mine, deck: Deck, actions: Actions, onBack: () -> Unit) = Column(Modifier.fillMaxSize()) {
    val kept = mineOf(mine, page.list, Site.YOUTUBE)
    val lists by mine.lists(Site.YOUTUBE).collectAsStateWithLifecycle()
    var sure by remember { mutableStateOf(false) }
    val own = lists.firstOrNull { it.id == page.list }
    val playable = kept.map { it.item }
    fun play(items: List<Item>, at: Int = 0) { if (items.isNotEmpty()) { deck.play(Site.YOUTUBE, items, at, if (page.list == Mine.HISTORY) null else "own", page.name); actions.open(items[at]) } }
    Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
        Press(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onClick = onBack)
        Text(page.name, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (own != null || kept.isNotEmpty() && page.list == Mine.HISTORY) Press(Icons.Outlined.Delete, if (own != null) "Delete playlist" else "Clear history") { sure = true }
    }
    if (kept.isEmpty()) Notice("Nothing here yet", when (page.list) { Mine.LATER -> "Tap ⋮ next to a video, then Save to Watch later."; Mine.LIKES -> "Tap the thumb under a video you like."; else -> "" })
    else LazyColumn(Modifier.fillMaxSize(), stop.list(), PaddingValues(bottom = 24.dp)) {
        if (page.list != Mine.HISTORY) item {
            Row(Modifier.padding(16.dp, 8.dp), Arrangement.spacedBy(8.dp)) {
                Pill("Play all", Modifier.weight(1f), true, Icons.Rounded.PlayArrow) { play(playable) }
                Pill("Shuffle", Modifier.weight(1f), icon = Icons.Rounded.Shuffle) { play(playable.shuffled()) }
            }
        }
        items(kept, { it.id }) { k -> VideoRow(k.item, if (page.list == Mine.HISTORY) actions else Actions({ i -> play(playable, playable.indexOf(i)) }, actions.channel, actions.menu)) }
    }
    if (sure) AlertDialog(
        { sure = false }, title = { Text(if (own != null) "Delete “${own.name}”?" else "Clear the history?") }, text = { Text(if (own != null) "The videos themselves aren't touched." else "Home then starts from the beginning with its suggestions.") },
        confirmButton = { TextButton({ sure = false; if (own != null) { mine.deleteList(own); onBack() } else mine.clear(Mine.HISTORY, Site.YOUTUBE) }) { Text(if (own != null) "Delete" else "Clear") } }, dismissButton = { TextButton({ sure = false }) { Text("Cancel") } },
    )
}

/** What the three dots offer. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemMenu(item: Item, site: Site, mine: Mine, from: MyPage?, extra: List<Triple<ImageVector, String, () -> Unit>> = emptyList(), onNext: () -> Unit, onSave: () -> Unit, onDownload: () -> Unit, onShare: () -> Unit, onClose: () -> Unit) = ModalBottomSheet(onClose, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
    fun act(what: () -> Unit): () -> Unit = { what(); onClose() }
    Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 8.dp)) {
        Text(item.title, Modifier.padding(20.dp, 0.dp, 20.dp, 10.dp), maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
        extra.forEach { (icon, text, what) -> MenuRow(icon, text, act(what)) }
        if (item.playable) {
            MenuRow(Icons.Outlined.QueuePlayNext, "Play next in queue", act(onNext))
            if (site == Site.YOUTUBE) { val later = mine.has(Mine.LATER, site, item.id); MenuRow(Icons.Outlined.AccessTime, if (later) "Remove from Watch later" else "Save to Watch later", act { mine.toggle(Mine.LATER, site, item) }) }
            MenuRow(Icons.AutoMirrored.Outlined.PlaylistAdd, "Save to playlist", act(onSave))
        }
        if (item.what == What.CHANNEL) MenuRow(Icons.Outlined.Subscriptions, if (mine.has(Mine.SUBSCRIPTIONS, site, item.id)) "Unsubscribe" else "Subscribe", act { mine.toggle(Mine.SUBSCRIPTIONS, site, item) })
        else if (item.what != What.ARTIST) MenuRow(Icons.Outlined.Download, "Download", act(onDownload))
        MenuRow(Icons.Outlined.Share, "Share", act(onShare))
        if (from != null) MenuRow(Icons.Outlined.Delete, "Remove from ${from.name}", act { mine.remove(from.list, site, item.id) })
    }
}

@Composable
fun MenuRow(icon: ImageVector, text: String, onClick: () -> Unit) = Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 52.dp).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
    Icon(icon, null, Modifier.size(24.dp))
    Text(text, Modifier.padding(start = 20.dp), style = MaterialTheme.typography.bodyLarge)
}

/** Ticks for every list the video can be in, and a new one. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SaveSheet(item: Item, site: Site, mine: Mine, onClose: () -> Unit) {
    val all by mine.everything(site).collectAsStateWithLifecycle()
    val lists by mine.lists(site).collectAsStateWithLifecycle()
    var naming by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    ModalBottomSheet(onClose, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 8.dp)) {
            Text("Save to...", Modifier.padding(20.dp, 0.dp, 20.dp, 8.dp), style = MaterialTheme.typography.titleMedium)
            ((if (site == Site.YOUTUBE) listOf(Mine.LATER to "Watch later") else emptyList()) + lists.map { it.id to it.name }).forEach { (id, label) ->
                val on = all.orEmpty().any { it.list == id && it.id == item.id }
                Row(Modifier.fillMaxWidth().clickable(role = Role.Checkbox) { mine.toggle(id, site, item) }.heightIn(min = 52.dp).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (on) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank, if (on) "Saved" else "Not saved")
                    Text(label, Modifier.padding(start = 20.dp), style = MaterialTheme.typography.bodyLarge)
                }
            }
            MenuRow(Icons.Rounded.Add, "New playlist") { naming = true }
        }
    }
    if (naming) AlertDialog(
        { naming = false }, title = { Text("New playlist") }, text = { OutlinedTextField(name, { name = it.take(60) }, label = { Text("Name") }, singleLine = true) },
        confirmButton = { TextButton({ mine.newList(site, name.trim(), item); naming = false; onClose() }, enabled = name.isNotBlank()) { Text("Create") } }, dismissButton = { TextButton({ naming = false }) { Text("Cancel") } },
    )
}
