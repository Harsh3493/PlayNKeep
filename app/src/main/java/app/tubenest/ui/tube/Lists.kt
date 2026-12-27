package app.tubenest.ui.tube

import app.tubenest.ui.rim
import app.tubenest.ui.music.MUSIC_BAR
import app.tubenest.ui.LocalGlass
import app.tubenest.ui.GlassTab
import app.tubenest.ui.GlassSource
import app.tubenest.ui.GlassBar
import app.tubenest.core.Site
import androidx.compose.ui.graphics.Brush
import androidx.compose.runtime.compositionLocalOf
import app.tubenest.ui.RAIL
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tubenest.tube.Chip
import app.tubenest.tube.Feed
import app.tubenest.tube.Item
import app.tubenest.tube.Layout
import app.tubenest.tube.What
import coil3.compose.AsyncImage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.io.IOException
import kotlin.coroutines.EmptyCoroutineContext
import app.tubenest.tube.Fresh

/** A list that grows while it is scrolled. */
@Stable
class FeedState(private val scope: CoroutineScope, private val first: suspend () -> Feed, private val more: suspend (String) -> Feed) {
    var feed by mutableStateOf<Feed?>(null)
        private set
    var failed by mutableStateOf(false)
        private set
    private var job: Job? = null

    init { load() }

    /** [fresh] doesn't take what was kept from a moment ago. */
    fun load(fresh: Boolean = false) {
        job?.cancel()
        failed = false
        job = scope.launch(if (fresh) Fresh else EmptyCoroutineContext) { try { feed = first() } catch (e: IOException) { failed = feed == null } }
    }

    fun more() {
        val now = feed ?: return
        val next = now.next ?: return
        if (job?.isActive == true) return
        job = scope.launch {
            try {
                val got = more(next)
                val had = now.items.mapTo(HashSet()) { it.what to it.id }
                val fresh = got.shelves.map { s -> s.copy(items = s.items.filter { had.add(it.what to it.id) }) }.filter { it.items.isNotEmpty() }
                feed = now.copy(shelves = now.shelves + fresh, next = got.next.takeIf { fresh.isNotEmpty() })
            } catch (e: IOException) { /* the next scroll tries again */ }
        }
    }
}

/** What can be done with an entry anywhere in the lists. */
class Actions(val open: (Item) -> Unit, val channel: (Item) -> Unit, val menu: (Item) -> Unit, val save: ((Item) -> Unit)? = null)

@Composable
fun LoadMore(list: LazyListState, feed: FeedState) = LaunchedEffect(list, feed) {
    snapshotFlow { (list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) to list.layoutInfo.totalItemsCount }.distinctUntilChanged().collect { (last, all) -> if (all > 0 && last >= all - 5) feed.more() }
}

/** All shelves of a feed. [wide] shows videos in large, otherwise in rows. Entries of one kind share a line where [columns] allow it. */
fun LazyListScope.shelves(feed: Feed, actions: Actions, wide: Boolean, shorts: Boolean, cards: Boolean = false, columns: Int = 1) {
    val rows = if (wide) (columns + 1) / 2 else columns
    feed.shelves.forEachIndexed { n, shelf ->
        val items = shelf.items.filter { shorts || it.what != What.SHORT }.distinctBy { it.what to it.id }
        if (items.isEmpty()) return@forEachIndexed
        if (shelf.title.isNotEmpty()) item("t$n", "title") { Text(shelf.title, Modifier.padding(12.dp, 18.dp, 12.dp, 8.dp), style = MaterialTheme.typography.titleLarge) }
        if (shelf.layout == Layout.ROW) item("r$n", "row") {
            LazyRow(Modifier.padding(bottom = 16.dp), contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(items, { "${it.what} ${it.id}" }) { ShortCard(it, actions) } }
        } else items(lines(items, columns, rows), { "$n ${it.first().what} ${it.first().id}" }, { if (it.first().what == What.VIDEO && wide) "large" else it.first().what }) { line ->
            Line(line, if (line[0].what == What.VIDEO) columns else rows) { if (cards && it.what == What.VIDEO) HomeCard(it, actions) else Entry(it, actions, wide) }
        }
    }
    if (feed.next != null) item("more", "more") { Box(Modifier.fillMaxWidth().padding(20.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(28.dp), MaterialTheme.colorScheme.onSurfaceVariant, strokeWidth = 3.dp) } }
}

/**
 * Up to [columns] videos in one line, or up to [rows] of the others, which are wider. Search results mix them, so a line is filled
 * with the next few of its kind. Otherwise a single channel between videos would leave two lines nearly empty.
 */
fun lines(items: List<Item>, columns: Int, rows: Int = columns): List<List<Item>> = buildList {
    val rest = items.toMutableList()
    while (rest.isNotEmpty()) {
        val video = rest[0].what == What.VIDEO
        val line = rest.take(LOOK_AHEAD).filter { (it.what == What.VIDEO) == video }.take(if (video) columns else rows)
        add(line)
        line.forEach { rest.remove(it) }
    }
}

private const val LOOK_AHEAD = 16

@Composable
fun Line(items: List<Item>, columns: Int, one: @Composable (Item) -> Unit) = if (columns == 1) one(items[0]) else Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
    items.forEach { Box(Modifier.weight(1f).padding(horizontal = 4.dp)) { one(it) } }
    repeat(columns - items.size) { Spacer(Modifier.weight(1f)) }
}

/** What the floating glass bar covers at the bottom of the lists. Nothing without Liquid Glass, where they end above the bar. */
val LocalUnder = compositionLocalOf { 0.dp }

/** The floating bar and the room below it. */
val GLASS_BAR = 82.dp

/** How much of the window's lower edge the bar takes, without Android's own buttons. */
fun barOf(site: Site, glass: Boolean): Dp = when { glass -> GLASS_BAR; site == Site.MUSIC -> MUSIC_BAR; else -> BAR }

/** The glass bar over a page that fades out at the very edge. */
@Composable
fun FloatingBar(tabs: List<GlassTab>, at: Int, source: GlassSource, modifier: Modifier = Modifier, go: (Int) -> Unit) = Box(modifier.fillMaxWidth()) {
    val back = MaterialTheme.colorScheme.background
    Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(back.copy(alpha = 0f), back.copy(alpha = 0.85f)))))
    GlassBar(tabs, at, source, Modifier.navigationBarsPadding().padding(start = 8.dp, end = 8.dp, bottom = 10.dp).testTag("glassBar"), go)
}

/** The bar at the side, where the window is wide or too low for one at the bottom. */
@Composable
fun SideBar(back: Color, tabs: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxHeight().background(back).navigationBarsPadding().width(RAIL).verticalScroll(rememberScrollState()).padding(vertical = 8.dp).testTag("sideBar"), content = tabs)

@Composable
fun SideTab(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) = Column(
    Modifier.fillMaxWidth().height(64.dp).clickable(role = Role.Tab, onClick = onClick).semantics(mergeDescendants = true) { this.selected = selected }, Arrangement.spacedBy(3.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
) {
    Icon(icon, null, Modifier.size(24.dp))
    Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
}

@Composable
fun Entry(item: Item, actions: Actions, wide: Boolean) = when {
    item.what == What.CHANNEL -> ChannelRow(item, actions)
    item.what == What.VIDEO && wide -> VideoCard(item, actions)
    else -> VideoRow(item, actions)
}

@Composable
fun Still(item: Item, modifier: Modifier, corner: Dp) = Box(modifier.aspectRatio(16f / 9f).clip(RoundedCornerShape(corner)).background(MaterialTheme.colorScheme.surfaceVariant)) {
    AsyncImage(item.image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    if (item.what == What.PLAYLIST) Row(
        Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0xB3000000)).padding(vertical = 3.dp), Arrangement.Center, Alignment.CenterVertically,
    ) {
        Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, null, Modifier.size(18.dp), Color.White)
        Text(if (item.list != null) "Mix" else item.info, Modifier.padding(start = 4.dp), Color.White, style = MaterialTheme.typography.labelMedium)
    } else if (item.live || item.length.isNotEmpty()) Text(
        if (item.live) "LIVE" else item.length, Modifier.align(Alignment.BottomEnd).padding(6.dp).clip(RoundedCornerShape(4.dp)).background(if (item.live) Red else Color(0xCC000000)).padding(horizontal = 5.dp, vertical = 1.dp),
        Color.White, style = MaterialTheme.typography.labelMedium,
    )
}

@Composable
fun Avatar(url: String?, name: String, size: Dp, modifier: Modifier = Modifier) = Box(modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest), Alignment.Center) {
    if (url == null) Text(name.trimStart('@').take(1).uppercase(), style = MaterialTheme.typography.titleSmall) else AsyncImage(url, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
}

@Composable
private fun More(onClick: () -> Unit) = Box(Modifier.size(44.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick), Alignment.Center) { Icon(Icons.Rounded.MoreVert, "More", Modifier.size(20.dp)) }

private fun Item.line() = listOf(by, info).filter { it.isNotEmpty() }.joinToString(" · ")

/** Full width, as on Home and under a video. */
@Composable
fun VideoCard(item: Item, actions: Actions) = Column(Modifier.fillMaxWidth().combinedClickable(onLongClick = { actions.menu(item) }) { actions.open(item) }.testTag("video")) {
    Still(item, Modifier.fillMaxWidth(), 0.dp)
    Row(Modifier.padding(start = 12.dp, top = 12.dp, bottom = 18.dp), verticalAlignment = Alignment.Top) {
        Avatar(item.avatar, item.by, 36.dp, Modifier.clickable(item.byId != null) { actions.channel(item) })
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(item.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(2.dp))
            Text(item.line(), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
        }
        More { actions.menu(item) }
    }
}

/** Home's own kind: a card with the title right under the picture. */
@Composable
private fun HomeCard(item: Item, actions: Actions) = Column(
    Modifier.fillMaxWidth().padding(bottom = 20.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant.let { if (LocalGlass.current) it else it.copy(alpha = 0.6f) }).rim(RoundedCornerShape(12.dp), 0.6f).combinedClickable(onLongClick = { actions.menu(item) }) { actions.open(item) }.testTag("video"),
) {
    Still(item, Modifier.fillMaxWidth(), 0.dp)
    Text(item.title, Modifier.padding(16.dp, 12.dp, 16.dp, 8.dp), maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium))
    Row(Modifier.padding(start = 16.dp, end = 4.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Avatar(item.avatar, item.by, 36.dp, Modifier.clickable(item.byId != null) { actions.channel(item) })
        Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
            listOf(item.by, item.info).filter { it.isNotEmpty() }.forEach { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall) }
        }
        actions.save?.let { save -> Press(Icons.Outlined.BookmarkBorder, "Save") { save(item) } }
        Press(Icons.Rounded.MoreHoriz, "More") { actions.menu(item) }
    }
}

/** Small picture at the left, as in playlists and on channels. */
@Composable
fun VideoRow(item: Item, actions: Actions) = Row(Modifier.fillMaxWidth().combinedClickable(onLongClick = { actions.menu(item) }) { actions.open(item) }.padding(start = 12.dp, top = 6.dp, bottom = 6.dp).testTag("video"), verticalAlignment = Alignment.Top) {
    Still(item, Modifier.width(160.dp), 8.dp)
    Column(Modifier.weight(1f).padding(start = 12.dp)) {
        Text(item.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(3.dp))
        if (item.by.isNotEmpty()) Text(item.by, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
        if (item.info.isNotEmpty()) Text(item.info, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
    }
    More { actions.menu(item) }
}

@Composable
private fun ChannelRow(item: Item, actions: Actions) = Row(Modifier.fillMaxWidth().clickable { actions.open(item) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.width(160.dp), Alignment.Center) { Avatar(item.image, item.title, 88.dp) }
    Column(Modifier.weight(1f).padding(start = 12.dp)) {
        Text(item.title, maxLines = 2, style = MaterialTheme.typography.titleMedium)
        listOf(item.by, item.info).filter { it.isNotEmpty() }.forEach { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
private fun ShortCard(item: Item, actions: Actions) = Box(Modifier.width(156.dp).aspectRatio(9f / 16f).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant).clickable { actions.open(item) }) {
    AsyncImage(item.image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000)))).padding(8.dp)) {
        Text(item.title, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
        Text(item.info, color = Color.White, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun Chips(chips: List<Chip>, selected: String?, modifier: Modifier = Modifier, onPick: (Chip) -> Unit) = Row(modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp), Arrangement.spacedBy(8.dp)) {
    chips.forEach { chip ->
        val on = chip.label == selected
        val c = MaterialTheme.colorScheme
        val chipShape = if (LocalGlass.current) CircleShape else RoundedCornerShape(8.dp)
        Box(Modifier.heightIn(min = 36.dp).clip(chipShape).background(if (on) c.onSurface else c.surfaceVariant).rim(chipShape).clickable(role = Role.Tab) { onPick(chip) }.padding(horizontal = 12.dp), Alignment.Center) {
            Text(chip.label, color = if (on) c.surface else c.onSurface, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** Grey shapes where the videos will be. */
@Composable
fun Skeleton(wide: Boolean, columns: Int = 1): Unit = if (columns > 1) Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) { repeat(columns) { Box(Modifier.weight(1f).padding(horizontal = 4.dp)) { Skeleton(wide) } } } else Column(Modifier.fillMaxWidth()) {
    val grey = MaterialTheme.colorScheme.surfaceVariant
    repeat(if (wide) 3 else 7) {
        if (wide) {
            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(grey))
            Row(Modifier.padding(12.dp, 12.dp, 12.dp, 22.dp)) {
                Box(Modifier.size(36.dp).background(grey, CircleShape))
                Column(Modifier.padding(start = 12.dp), Arrangement.spacedBy(8.dp)) { Box(Modifier.fillMaxWidth(0.9f).height(14.dp).background(grey)); Box(Modifier.fillMaxWidth(0.5f).height(12.dp).background(grey)) }
            }
        } else Row(Modifier.padding(12.dp, 6.dp)) {
            Box(Modifier.width(160.dp).aspectRatio(16f / 9f).background(grey, RoundedCornerShape(8.dp)))
            Column(Modifier.padding(start = 12.dp), Arrangement.spacedBy(8.dp)) { Box(Modifier.fillMaxWidth(0.9f).height(14.dp).background(grey)); Box(Modifier.fillMaxWidth(0.5f).height(12.dp).background(grey)) }
        }
    }
}

@Composable
fun Notice(title: String, text: String, button: String? = null, modifier: Modifier = Modifier, onClick: () -> Unit = {}) = Column(modifier.fillMaxWidth().padding(32.dp, 64.dp), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
    Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    if (text.isNotEmpty()) Text(text, Modifier.widthIn(max = 380.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
    if (button != null) Pill(button, onClick = onClick)
}

@Composable
fun Pill(text: String, modifier: Modifier = Modifier, strong: Boolean = false, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(
        modifier.heightIn(min = 36.dp).clip(CircleShape).background(if (strong) c.onSurface else c.surfaceVariant).rim(CircleShape).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp),
        Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(20.dp), if (strong) c.surface else c.onSurface)
        Text(text, color = if (strong) c.surface else c.onSurface, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}
