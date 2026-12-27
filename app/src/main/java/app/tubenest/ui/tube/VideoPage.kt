package app.tubenest.ui.tube

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.lazy.LazyListScope
import app.tubenest.ui.LocalWindowShape
import kotlinx.coroutines.launch
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.Animatable
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
class Marks(val liked: Boolean, val subscribed: Boolean, val onLike: () -> Unit, val onSubscribe: (Item) -> Unit, val onShare: () -> Unit, val onDownload: () -> Unit)

/** Everything around the picture: below [under], or beside a picture of the width [beside] in wide windows. */
@Composable
fun VideoPage(deck: Deck, tube: Tube, actions: Actions, marks: Marks, bottom: Dp, shorts: Boolean, front: Boolean, modifier: Modifier = Modifier, under: Dp = 0.dp, beside: Dp? = null) {
    val q = deck.queue ?: return
    val about = deck.about
    val item = q.item
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val shape = LocalWindowShape.current
    val related = remember(about) { about?.let { a -> FeedState(scope, { a.related }, { tube.more(Site.YOUTUBE, "next", it) }) } }
    var details by remember(item.id) { mutableStateOf(false) }
    var comments by remember(item.id) { mutableStateOf(false) }
    LaunchedEffect(item.id) { list.scrollToItem(0) }
    if (related != null) LoadMore(list, related)
    fun LazyListScope.next(wide: Boolean) {
        // The rest of a playlist comes before suggestions.
        if (q.list != null && q.items.size > 1) {
            item("list") { Text(q.name.ifEmpty { "Playlist" } + "  ·  ${q.at + 1}/${q.items.size}", Modifier.padding(12.dp, 12.dp, 12.dp, 4.dp), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            itemsIndexed(q.items.drop(q.at + 1).take(20), { i, v -> "q$i ${v.id}" }) { i, v -> VideoRow(v, Actions({ deck.jump(q.at + 1 + i) }, actions.channel, actions.menu)) }
        }
        val feed = related?.feed
        val columns = if (wide) shape.columns(300.dp, 3) else 1
        if (feed != null) shelves(feed, actions, wide, shorts, columns = columns) else item("wait") { Skeleton(wide, columns) }
    }
    val head = @Composable { Head(item, about, marks, actions, { details = true }, { comments = true }) }
    val back = MaterialTheme.colorScheme.background
    Row(modifier.fillMaxSize().testTag("videoPage")) {
        Box((if (beside != null) Modifier.width(beside) else Modifier.weight(1f)).fillMaxHeight().padding(top = under).clipToBounds().background(back)) {
            if (beside != null) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = bottom)) { head() }
            else LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(bottom = bottom)) { item("head") { head() }; next(true) }
            // Over this page only, so that the video stays in sight.
            if (details && about != null) Under(front, { details = false }) { Description(about, bottom, it) }
            if (comments && about?.comments != null) Under(front, { comments = false }) { CommentsList(tube, about.comments, about.commentCount, bottom, it) }
        }
        if (beside != null) LazyColumn(Modifier.weight(1f).fillMaxHeight().background(back).statusBarsPadding().testTag("beside"), list, PaddingValues(bottom = bottom)) { next(false) }
    }
}

@Composable
private fun Head(item: Item, about: About?, marks: Marks, actions: Actions, onDetails: () -> Unit, onComments: () -> Unit) = Column {
    val c = MaterialTheme.colorScheme
    val channel = about?.channel ?: item.byId?.let { Item(app.tubenest.tube.What.CHANNEL, it, item.by, byId = it, image = item.avatar) }
    Column(Modifier.fillMaxWidth().clickable(about != null, onClick = onDetails).padding(12.dp, 14.dp, 12.dp, 6.dp)) {
        Text(about?.title?.ifEmpty { null } ?: item.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge.copy(fontSize = 17.sp))
        Row(Modifier.padding(top = 6.dp)) {
            Text(channel?.title ?: item.by, Modifier.weight(1f, false), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
            Text(
                (about?.let { listOf(it.views, if (it.likes.any(Char::isDigit)) it.likes + " likes" else "", it.age) } ?: listOf(item.info)).filter { it.isNotEmpty() }.joinToString("  "),
                Modifier.weight(1.6f, false).padding(horizontal = 8.dp), c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall,
            )
            if (about != null) Text("more", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
        }
    }
    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Avatar(channel?.image, channel?.title ?: item.by, 32.dp, Modifier.clickable(channel != null, "Open the channel") { channel?.let(actions.open) })
        Box(Modifier.weight(1f).padding(horizontal = 8.dp)) { if (channel != null) Pill(if (marks.subscribed) "Subscribed" else "Subscribe", strong = !marks.subscribed) { marks.onSubscribe(channel) } }
        Sign(if (marks.liked) Icons.Rounded.ThumbUp else Icons.Outlined.ThumbUp, if (marks.liked) "Liked" else "Like", marks.onLike)
        Sign(Icons.Outlined.Share, "Share", marks.onShare)
        Sign(Icons.Outlined.Download, "Download", marks.onDownload)
        Sign(Icons.Rounded.MoreHoriz, "More actions") { actions.menu(item) }
    }
    if (about?.comments != null) Column(Modifier.fillMaxWidth().padding(12.dp, 8.dp, 12.dp, 16.dp).clip(RoundedCornerShape(12.dp)).background(c.surfaceVariant).clickable(onClick = onComments).padding(12.dp)) {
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

@Composable
private fun Sign(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) = Box(Modifier.size(if (LocalWindowShape.current.width < 350.dp) 36.dp else 44.dp, 48.dp).clip(CircleShape).clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick), Alignment.Center) { Icon(icon, label, Modifier.size(24.dp)) }

/** Comes up over the page under the video. Pulled down, by its head or by a list that is at its top, it goes again. */
@Composable
private fun Under(front: Boolean, onClose: () -> Unit, content: @Composable ColumnScope.(close: () -> Unit) -> Unit) {
    val scope = rememberCoroutineScope()
    val down = remember { Animatable(1f) }
    var high by remember { mutableIntStateOf(1) }
    fun close() { scope.launch { down.animateTo(1f, spring(stiffness = Spring.StiffnessMediumLow)); onClose() } }
    fun drag(px: Float) { scope.launch { down.snapTo((down.value + px / high).coerceIn(0f, 1f)) } }
    fun release(v: Float) { if (v > 1000 || v > -1000 && down.value > 0.25f) close() else scope.launch { down.animateTo(0f) } }
    LaunchedEffect(Unit) { down.animateTo(0f, spring(Spring.DampingRatioNoBouncy, 420f)) }
    if (front) BackHandler { close() }
    val pull = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset = if (source == NestedScrollSource.UserInput && available.y < 0 && down.value > 0f) { drag(available.y); Offset(0f, available.y) } else Offset.Zero
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset = if (source == NestedScrollSource.UserInput && available.y > 0) { drag(available.y); Offset(0f, available.y) } else Offset.Zero
            override suspend fun onPreFling(available: Velocity): Velocity = if (down.value > 0f) { release(available.y); available } else Velocity.Zero
        }
    }
    Column(
        Modifier.fillMaxSize().onSizeChanged { high = it.height.coerceAtLeast(1) }.graphicsLayer { translationY = down.value * size.height }.background(MaterialTheme.colorScheme.background).pointerInput(Unit) {}
            .draggable(rememberDraggableState { drag(it) }, Orientation.Vertical, onDragStopped = { release(it) }).nestedScroll(pull).testTag("under"),
    ) {
        Box(Modifier.align(Alignment.CenterHorizontally).padding(vertical = 6.dp).size(40.dp, 4.dp).background(MaterialTheme.colorScheme.outline, CircleShape))
        content(::close)
    }
}

@Composable
private fun Description(about: About, bottom: Dp, onClose: () -> Unit) {
    var whole by remember { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize().testTag("description"), contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, bottom)) {
        item {
            Row {
                Text(about.title, Modifier.weight(1f).padding(top = 8.dp), style = MaterialTheme.typography.titleLarge)
                Press(Icons.Rounded.Close, "Close", onClick = onClose)
            }
            about.channel?.let { ch -> Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Avatar(ch.image, ch.title, 24.dp); Text(ch.title, style = MaterialTheme.typography.bodyMedium) } }
            Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), Arrangement.SpaceEvenly) {
                listOf(about.likes to "Likes", about.views.removeSuffix(" views") to "Views", about.date.ifEmpty { about.age } to "Published").filter { it.first.isNotEmpty() }.forEach { (value, name) ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) { Text(value, style = MaterialTheme.typography.titleMedium); Text(name, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
                }
            }
            if (about.description.isNotEmpty()) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant).clickable(!whole) { whole = true }.padding(12.dp)) {
                if (whole) androidx.compose.foundation.text.selection.SelectionContainer { Text(about.description, style = MaterialTheme.typography.bodyMedium) }
                else { Text(about.description, maxLines = 6, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium); Text("more", Modifier.padding(top = 4.dp), style = MaterialTheme.typography.titleSmall) }
            }
        }
    }
}

/** Over a Short, which has no page below it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommentsSheet(tube: Tube, first: String, count: String, onClose: () -> Unit) = ModalBottomSheet(onClose, containerColor = MaterialTheme.colorScheme.surfaceContainer) { CommentsList(tube, first, count, 32.dp, onClose) }

@Composable
private fun CommentsList(tube: Tube, first: String, count: String, bottom: Dp, onClose: () -> Unit) {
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
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Comments  $count", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        Press(Icons.Rounded.Close, "Close", onClick = onClose)
    }
    androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    LazyColumn(Modifier.fillMaxWidth().testTag("comments"), list, PaddingValues(bottom = bottom)) {
        itemsIndexed(all, { i, c -> "$i ${c.id}" }) { i, c -> CommentRow(tube, c) }
        if (failed) item { Notice("Comments can't be loaded", "", "Try again") { failed = false } }
        else if (next != null) item { Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp) } }
    }
}

@Composable
private fun CommentRow(tube: Tube, c: Comment, inset: Dp = 0.dp) {
    var whole by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf(false) }
    var replies by remember { mutableStateOf<List<Comment>?>(null) }
    val grey = MaterialTheme.colorScheme.onSurfaceVariant
    Row(Modifier.fillMaxWidth().padding(start = 12.dp + inset, end = 16.dp, top = 10.dp, bottom = 6.dp)) {
        Avatar(c.avatar, c.by, 24.dp)
        Column(Modifier.padding(start = 12.dp)) {
            Text("${c.by} • ${c.age}", color = grey, style = MaterialTheme.typography.bodySmall)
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
