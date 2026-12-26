package app.tubenest.ui.tube

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tubenest.core.Site
import app.tubenest.tube.About
import app.tubenest.tube.Comment
import app.tubenest.tube.Deck
import app.tubenest.tube.Item
import app.tubenest.tube.Tube
import java.io.IOException

/** What the person did with a video on this phone. */
class Marks(val liked: Boolean, val subscribed: Boolean, val onLike: () -> Unit, val onSubscribe: (Item) -> Unit, val onSave: () -> Unit, val onShare: () -> Unit, val onDownload: () -> Unit)

/** Everything under the picture. */
@Composable
fun VideoPage(deck: Deck, tube: Tube, actions: Actions, marks: Marks, bottom: Dp, shorts: Boolean, modifier: Modifier = Modifier) {
    val q = deck.queue ?: return
    val about = deck.about
    val item = q.item
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val related = remember(about) { about?.let { a -> FeedState(scope, { a.related }, { tube.more(Site.YOUTUBE, "next", it) }) } }
    var details by remember(item.id) { mutableStateOf(false) }
    var comments by remember(item.id) { mutableStateOf(false) }
    LaunchedEffect(item.id) { list.scrollToItem(0) }
    if (related != null) LoadMore(list, related)
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag("videoPage")) {
        LazyColumn(Modifier.weight(1f), list, PaddingValues(bottom = bottom)) {
            item("head") { Head(item, about, marks, actions, { details = true }, { comments = true }) }
            // The rest of a playlist comes before suggestions.
            if (q.list != null && q.items.size > 1) {
                item("list") { Text(q.name.ifEmpty { "Playlist" } + "  ·  ${q.at + 1}/${q.items.size}", Modifier.padding(12.dp, 12.dp, 12.dp, 4.dp), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                itemsIndexed(q.items.drop(q.at + 1).take(20), { i, v -> "q$i ${v.id}" }) { i, v -> VideoRow(v, Actions({ deck.jump(q.at + 1 + i) }, actions.channel, actions.menu)) }
            }
            val feed = related?.feed
            if (feed != null) shelves(feed, actions, true, shorts) else item("wait") { Skeleton(true) }
        }
    }
    if (details && about != null) Description(about) { details = false }
    if (comments && about?.comments != null) CommentsSheet(tube, about.comments, about.commentCount) { comments = false }
}

@Composable
private fun Head(item: Item, about: About?, marks: Marks, actions: Actions, onDetails: () -> Unit, onComments: () -> Unit) = Column {
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().clickable(about != null, onClick = onDetails).padding(16.dp, 14.dp, 16.dp, 6.dp)) {
        Text(about?.title?.ifEmpty { null } ?: item.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge)
        Text(
            (about?.let { listOf(it.views, it.age) } ?: listOf(item.info)).filter { it.isNotEmpty() }.joinToString("  ") + if (about != null) "  ...more" else "",
            Modifier.padding(top = 4.dp), c.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
        )
    }
    val channel = about?.channel ?: item.byId?.let { Item(app.tubenest.tube.What.CHANNEL, it, item.by, byId = it, image = item.avatar) }
    Row(Modifier.fillMaxWidth().clickable(channel != null) { channel?.let(actions.open) }.padding(16.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Avatar(channel?.image, channel?.title ?: item.by, 36.dp)
        Text(channel?.title ?: item.by, Modifier.weight(1f, fill = false).padding(start = 12.dp), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(channel?.info.orEmpty(), Modifier.weight(1f).padding(horizontal = 8.dp), c.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = 1)
        if (channel != null) Pill(if (marks.subscribed) "Subscribed" else "Subscribe", strong = !marks.subscribed) { marks.onSubscribe(channel) }
    }
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp), Arrangement.spacedBy(8.dp)) {
        Pill(about?.likes?.ifEmpty { null } ?: "Like", icon = if (marks.liked) Icons.Rounded.ThumbUp else Icons.Outlined.ThumbUp, onClick = marks.onLike)
        Pill("Download", icon = Icons.Outlined.Download, onClick = marks.onDownload)
        Pill("Share", icon = Icons.Outlined.Share, onClick = marks.onShare)
        Pill("Save", icon = Icons.Outlined.BookmarkAdd, onClick = marks.onSave)
    }
    if (about?.comments != null) Column(Modifier.fillMaxWidth().padding(16.dp, 8.dp, 16.dp, 14.dp).clip(RoundedCornerShape(12.dp)).background(c.surfaceVariant).clickable(onClick = onComments).padding(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Comments", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(about.commentCount, color = c.onSurfaceVariant, style = MaterialTheme.typography.titleSmall)
        }
        about.firstComment?.let { f ->
            Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                Avatar(f.avatar, f.by, 24.dp)
                Text(f.text, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Description(about: About, onClose: () -> Unit) = ModalBottomSheet(onClose, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
    LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(20.dp, 0.dp, 20.dp, 40.dp)) {
        item {
            Text("Description", style = MaterialTheme.typography.titleLarge)
            Text(about.title, Modifier.padding(top = 14.dp), style = MaterialTheme.typography.titleMedium)
            Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), Arrangement.SpaceEvenly) {
                listOf(about.likes to "Likes", about.views.removeSuffix(" views") to "Views", about.date.ifEmpty { about.age } to "Published").filter { it.first.isNotEmpty() }.forEach { (value, name) ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) { Text(value, style = MaterialTheme.typography.titleMedium); Text(name, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
                }
            }
            androidx.compose.foundation.text.selection.SelectionContainer { Text(about.description, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CommentsSheet(tube: Tube, first: String, count: String, onClose: () -> Unit) {
    val all = remember { mutableStateListOf<Comment>() }
    var next by remember { mutableStateOf<String?>(first) }
    var failed by remember { mutableStateOf(false) }
    val list = rememberLazyListState()
    // As many as are in sight, and a few more.
    val short by remember { androidx.compose.runtime.derivedStateOf { next != null && !failed && (list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= all.size - 4 } }
    LaunchedEffect(short, all.size, failed) {
        val token = next
        if (short && token != null) try { tube.comments(token).let { c -> all += c.items.filter { n -> all.none { it.id == n.id } }; next = c.next } } catch (e: IOException) { failed = true }
    }
    ModalBottomSheet(onClose, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Comments  $count", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            Box(Modifier.size(48.dp).clickable(onClick = onClose), Alignment.Center) { Icon(Icons.Rounded.Close, "Close") }
        }
        LazyColumn(Modifier.fillMaxWidth().testTag("comments"), list, PaddingValues(bottom = 32.dp)) {
            itemsIndexed(all, { i, c -> "$i ${c.id}" }) { i, c -> CommentRow(tube, c) }
            if (failed) item { Notice("Comments can't be loaded", "", "Try again") { failed = false } }
            else if (next != null) item { Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp) } }
        }
    }
}

@Composable
private fun CommentRow(tube: Tube, c: Comment, inset: Dp = 0.dp) {
    var whole by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf(false) }
    var replies by remember { mutableStateOf<List<Comment>?>(null) }
    val grey = MaterialTheme.colorScheme.onSurfaceVariant
    Row(Modifier.fillMaxWidth().padding(start = 20.dp + inset, end = 20.dp, top = 10.dp, bottom = 6.dp)) {
        Avatar(c.avatar, c.by, if (inset > 0.dp) 24.dp else 32.dp)
        Column(Modifier.padding(start = 12.dp)) {
            Text("${c.by} · ${c.age}", color = grey, style = MaterialTheme.typography.bodySmall)
            Text(c.text, Modifier.padding(top = 2.dp).clickable { whole = !whole }, style = MaterialTheme.typography.bodyMedium, maxLines = if (whole) Int.MAX_VALUE else 4, overflow = TextOverflow.Ellipsis)
            if (c.likes.isNotEmpty()) Row(Modifier.padding(top = 6.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { Icon(Icons.Outlined.ThumbUp, "Likes", Modifier.size(14.dp), grey); Text(c.likes, color = grey, style = MaterialTheme.typography.bodySmall) }
            if (c.more != null && c.replies.isNotEmpty()) Text(if (open) "Hide replies" else c.replies, Modifier.clickable { open = !open }.padding(vertical = 10.dp), MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelLarge)
        }
    }
    if (open) {
        LaunchedEffect(Unit) { if (replies == null) replies = try { tube.comments(c.more!!).items } catch (e: IOException) { emptyList() } }
        replies?.forEach { CommentRow(tube, it, 44.dp) } ?: Box(Modifier.fillMaxWidth().padding(8.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) }
    }
}
