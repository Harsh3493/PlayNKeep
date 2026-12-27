package app.tubenest.ui.music

import app.tubenest.ui.siteGlass
import app.tubenest.ui.rim
import app.tubenest.ui.LocalGlass
import androidx.compose.runtime.remember
import app.tubenest.ui.WindowShape
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tubenest.tube.Feed
import app.tubenest.tube.Item
import app.tubenest.tube.Layout
import app.tubenest.tube.Shelf
import app.tubenest.tube.Target
import app.tubenest.tube.What
import coil3.compose.AsyncImage

/** YouTube Music is black, whatever the phone's theme is. */
private val Black = darkColorScheme(
    primary = Color.White, onPrimary = Color.Black, background = Color.Black, onBackground = Color.White, surface = Color.Black, onSurface = Color.White, onSurfaceVariant = Color(0xFFAAAAAA),
    surfaceVariant = Color(0xFF1D1D1D), surfaceContainer = Color(0xFF212121), surfaceContainerLow = Color(0xFF212121), surfaceContainerHigh = Color(0xFF282828), surfaceContainerHighest = Color(0xFF3A3A3A),
    outline = Color(0xFF717171), outlineVariant = Color(0xFF333333), secondaryContainer = Color(0xFF3A3A3A), onSecondaryContainer = Color.White, error = Color(0xFFFF8983),
    primaryContainer = Color(0xFF5C5C5C), onPrimaryContainer = Color.White,
)

fun musicScheme(glass: Boolean) = if (glass) siteGlass(Black) else Black

@Composable
fun MusicTheme(content: @Composable () -> Unit) = MaterialTheme(LocalGlass.current.let { remember(it) { musicScheme(it) } }, typography = MaterialTheme.typography) { CompositionLocalProvider(LocalContentColor provides Color.White, content = content) }

/** What can be done with an entry. [open] gets the list it is in, so that the others follow it. */
class MusicActions(val open: (Item, List<Item>?) -> Unit, val page: (Target, String) -> Unit, val menu: (Item) -> Unit, val playAll: (List<Item>) -> Unit)

/** Larger versions of the small pictures that lists come with. */
fun large(url: String?, px: Int = 720): String? = url?.replace(Regex("=w\\d+-h\\d+"), "=w$px-h$px")?.replace(Regex("=s\\d+"), "=s$px")

@Composable
fun Cover(url: String?, modifier: Modifier, shape: Shape = RoundedCornerShape(4.dp)) =
    AsyncImage(url, null, modifier.clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHigh), contentScale = ContentScale.Crop)

fun Item.under() = listOf(by, info).filter { it.isNotEmpty() }.joinToString(" • ")

/** What tiles and round buttons stand on. */
@Composable
fun panel(): Color = if (LocalGlass.current) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surfaceContainerHigh

/** 72 dp, with a 56 dp cover. [now] marks what plays. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SongRow(item: Item, now: Boolean, modifier: Modifier = Modifier, number: Int? = null, tight: Boolean = false, onMenu: () -> Unit, onClick: () -> Unit) = Row(
    modifier.fillMaxWidth().combinedClickable(onLongClick = onMenu, onClick = onClick).heightIn(min = if (tight) 64.dp else 72.dp).padding(start = 16.dp).testTag("song"), verticalAlignment = Alignment.CenterVertically,
) {
    if (number != null) Box(Modifier.width(32.dp)) { if (now) Icon(Icons.Rounded.GraphicEq, "Playing", Modifier.size(20.dp)) else Text("$number", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }
    else Box(Modifier.size(if (tight) 48.dp else 56.dp), Alignment.Center) {
        Cover(item.image, Modifier.fillMaxSize(), if (item.what == What.ARTIST) CircleShape else RoundedCornerShape(4.dp))
        if (now) Box(Modifier.fillMaxSize().background(Color(0x99000000), RoundedCornerShape(4.dp)), Alignment.Center) { Icon(Icons.Rounded.GraphicEq, "Playing", tint = Color.White) }
    }
    Column(Modifier.weight(1f).padding(start = if (number == null) 16.dp else 0.dp)) {
        Text(item.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
        if (item.under().isNotEmpty()) Text(item.under(), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
    }
    Dots(onMenu)
}

@Composable
fun Dots(onClick: () -> Unit) = Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick), Alignment.Center) { Icon(Icons.Rounded.MoreVert, "More", Modifier.size(22.dp)) }

/** A cover with its name below: an album, a playlist, an artist or a video. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Tile(item: Item, width: Dp, onMenu: () -> Unit, onClick: () -> Unit) {
    val round = item.what == What.ARTIST
    Column(Modifier.width(width).combinedClickable(onLongClick = onMenu, onClick = onClick), horizontalAlignment = if (round) Alignment.CenterHorizontally else Alignment.Start) {
        Cover(large(item.image, 360), Modifier.width(width).aspectRatio(if (item.what == What.SONG && item.image?.contains("ytimg") == true) 16f / 9f else 1f), if (round) CircleShape else RoundedCornerShape(6.dp))
        Text(item.title, Modifier.padding(top = 8.dp), maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall, textAlign = if (round) TextAlign.Center else TextAlign.Start)
        if (item.under().isNotEmpty()) Text(item.under(), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
    }
}

/** A mood or genre with its colour at the left. */
@Composable
fun GenreTile(item: Item, modifier: Modifier, onClick: () -> Unit) = Row(modifier.height(52.dp).clip(RoundedCornerShape(6.dp)).background(panel()).rim(RoundedCornerShape(6.dp)).clickable(role = Role.Button, onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.width(6.dp).fillMaxHeight().background(item.color?.let { Color(it.toInt()) } ?: Color.Gray))
    Text(item.title, Modifier.padding(horizontal = 12.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
}

@Composable
fun ShelfTitle(text: String, button: String? = null, onClick: () -> Unit = {}) = Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 16.dp, end = 16.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(text, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge.copy(fontSize = androidx.compose.ui.unit.TextUnit(22f, androidx.compose.ui.unit.TextUnitType.Sp)), maxLines = 1, overflow = TextOverflow.Ellipsis)
    if (button != null) Outlined(button, onClick)
}

@Composable
fun Outlined(text: String, onClick: () -> Unit) = Box(
    Modifier.heightIn(min = 34.dp).clip(CircleShape).border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp), Alignment.Center,
) { Text(text, style = MaterialTheme.typography.labelLarge) }

/** Every shelf of an answer the way YouTube Music lays it out. [numbered] is for albums, whose songs all have the same cover. */
fun LazyListScope.musicShelves(feed: Feed, now: String?, actions: MusicActions, numbered: Boolean = false, shape: WindowShape = WindowShape(400.dp, 800.dp, null)) {
    feed.shelves.forEachIndexed { n, shelf ->
        if (shelf.items.isEmpty()) return@forEachIndexed
        val songs = shelf.items.filter { it.playable }
        if (shelf.title.isNotEmpty()) item("t$n", "title") {
            when {
                shelf.layout == Layout.PAGES && songs.isNotEmpty() -> ShelfTitle(shelf.title, "Play all") { actions.playAll(songs) }
                shelf.more != null -> ShelfTitle(shelf.title, "More") { actions.page(shelf.more, shelf.title) }
                else -> ShelfTitle(shelf.title)
            }
        }
        when (shelf.layout) {
            Layout.PAGES -> item("p$n", "pages") { SongPages(shelf, now, actions) }
            Layout.ROW -> item("r$n", "row") {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    items(shelf.items.distinctBy { it.what to it.id }, { "${it.what} ${it.id}" }) { i -> Tile(i, if (i.what == What.SONG) 240.dp else 152.dp, { actions.menu(i) }) { actions.open(i, null) } }
                }
            }
            Layout.GRID -> {
                val genres = shelf.items.any { it.what == What.GENRE }
                val across = if (genres) shape.columns(220.dp, 5, 2) else shape.columns(180.dp, 6, 2)
                items(shelf.items.chunked(across), contentType = { "grid" }) { two ->
                    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = if (genres) 6.dp else 10.dp)) {
                        val wide = (maxWidth - 16.dp * (across - 1)) / across
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { two.forEach { i -> if (genres) GenreTile(i, Modifier.width(wide)) { actions.open(i, null) } else Tile(i, wide, { actions.menu(i) }) { actions.open(i, null) } } }
                    }
                }
            }
            Layout.LIST -> {
                val across = shape.columns(400.dp, 3)
                items((shelf.items.size + across - 1) / across, { "$n $it ${shelf.items[it * across].id}" }, { "song" }) { line ->
                    Row {
                        for (i in line * across until (line + 1) * across) Box(Modifier.weight(1f)) {
                            val item = shelf.items.getOrNull(i) ?: return@Box
                            SongRow(item, item.id == now, number = if (numbered) i + 1 else null, onMenu = { actions.menu(item) }) { actions.open(item, songs.takeIf { numbered || feed.header != null }) }
                        }
                    }
                }
            }
        }
    }
    if (feed.next != null) item("more", "more") { Box(Modifier.fillMaxWidth().padding(20.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(28.dp), MaterialTheme.colorScheme.onSurfaceVariant, strokeWidth = 3.dp) } }
}

/** Four songs below each other, the next four a swipe to the left. */
@Composable
private fun SongPages(shelf: Shelf, now: String?, actions: MusicActions) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val list = rememberLazyListState()
    val wide = (maxWidth - 40.dp).coerceAtMost(420.dp)
    LazyRow(state = list, flingBehavior = rememberSnapFlingBehavior(list)) {
        items(shelf.items.chunked(4)) { four ->
            Column(Modifier.width(wide)) { four.forEach { i -> SongRow(i, i.id == now, if (i.id == now) Modifier.padding(horizontal = 4.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xFF262626)) else Modifier, onMenu = { actions.menu(i) }) { actions.open(i, null) } } }
        }
    }
}

@Composable
fun MusicSkeleton() = Column(Modifier.fillMaxWidth().padding(top = 16.dp)) {
    val grey = MaterialTheme.colorScheme.surfaceVariant
    repeat(8) {
        Row(Modifier.height(72.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(56.dp).background(grey, RoundedCornerShape(4.dp)))
            Column(Modifier.padding(start = 16.dp).widthIn(max = 320.dp), Arrangement.spacedBy(8.dp)) { Box(Modifier.fillMaxWidth(0.8f).height(14.dp).background(grey)); Box(Modifier.fillMaxWidth(0.5f).height(12.dp).background(grey)) }
        }
    }
}
