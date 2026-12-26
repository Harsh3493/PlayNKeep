package app.tubenest.ui.music

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import app.tubenest.core.Playing
import app.tubenest.core.Site
import app.tubenest.tube.Deck
import app.tubenest.tube.Feed
import app.tubenest.tube.Item
import app.tubenest.tube.Repeat
import app.tubenest.tube.Tube
import app.tubenest.ui.player.FrameState
import app.tubenest.ui.player.SeekBar
import app.tubenest.ui.player.clock
import app.tubenest.watch.Watch
import java.io.IOException
import kotlin.math.abs

/** What the song's buttons do. */
class SongMarks(val liked: Boolean, val onLike: () -> Unit, val onSave: () -> Unit, val onShare: () -> Unit, val onDownload: () -> Unit, val onMenu: () -> Unit, val onArtist: () -> Unit)

/** The large player. [way] is how far it slides down to become the small one. [picture] shows the video in place of the cover. */
@Composable
fun BoxScope.SongPage(watch: Watch, deck: Deck, tube: Tube, state: FrameState, now: Playing?, marks: SongMarks, actions: MusicActions, way: Float, height: Float, coverSide: Dp, coverTop: Dp, picture: Boolean, hasPicture: Boolean, onPicture: (Boolean) -> Unit) {
    val q = deck.queue ?: return
    val item = q.item
    var sheet by remember { mutableStateOf<Int?>(null) }
    var up by remember { mutableFloatStateOf(0f) }
    val glow by animateColorAsState(tint(item.id), label = "glow")
    val wayNow by rememberUpdatedState(way)
    var coverAt by remember { mutableStateOf(Offset.Zero) }
    Box(
        Modifier.fillMaxSize().graphicsLayer {
            // Out of reach of any finger once it is small.
            translationY = if (state.progress >= 1f) height * 2 else state.progress * way
        }.background(Color.Black).background(Brush.verticalGradient(listOf(glow, Color.Black)))
            // Takes on the small player's colour on its way there.
            .drawBehind { drawRect(MINI_BACK, alpha = state.progress) }.draggable(
            rememberDraggableState { dy -> if (state.progress == 0f && (dy < 0 || up < 0)) up += dy else state.drag(dy / wayNow) }, Orientation.Vertical, enabled = !state.small,
            onDragStarted = { up = 0f }, onDragStopped = { v -> if (up < -120f || up < 0 && v < -1200) sheet = 0 else state.release(v / wayNow); up = 0f },
        ).testTag("songPage"),
    ) {
        Column(Modifier.align(Alignment.TopCenter).widthIn(max = 560.dp).fillMaxSize().statusBarsPadding().navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().height(56.dp).graphicsLayer { alpha = leaving(state) }.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Tap(Icons.Rounded.KeyboardArrowDown, "Minimise", 48.dp, 30.dp) { state.shrink() }
                Spacer(Modifier.weight(1f))
                Row(Modifier.height(36.dp).background(Color(0x26FFFFFF), CircleShape).padding(3.dp)) {
                    listOf("Song" to false, "Video" to true).forEach { (name, video) ->
                        Box(Modifier.fillMaxHeight().clip(CircleShape).background(if (picture == video) Color(0x40FFFFFF) else Color.Transparent).clickable(!video || hasPicture, role = Role.Tab) { onPicture(video) }.padding(horizontal = 18.dp), Alignment.Center) { Text(name, color = Color.White.copy(alpha = if (!video || hasPicture) 1f else 0.35f), style = MaterialTheme.typography.labelLarge) }
                    }
                }
                Spacer(Modifier.weight(1f))
                Tap(Icons.Rounded.MoreVert, "More", 48.dp, 24.dp, onClick = marks.onMenu)
            }
            // The cover itself becomes the small player's.
            Box(Modifier.padding(top = (coverTop - 56.dp).coerceAtLeast(0.dp)).size(coverSide).onPlaced { coverAt = it.positionInParent() + (it.parentLayoutCoordinates?.positionInParent() ?: Offset.Zero) }.graphicsLayer {
                val p = state.progress
                transformOrigin = TransformOrigin(0f, 0f)
                val s = lerp(1f, MINI_COVER.toPx() / size.width, p)
                scaleX = s
                scaleY = s
                translationX = p * (MINI_EDGE.toPx() - coverAt.x)
                translationY = p * ((MUSIC_MINI - 2.dp - MINI_COVER).toPx() / 2 - coverAt.y)
            }) { if (!picture || state.small) Swipe(deck, Modifier.fillMaxSize()) { Cover(large(item.image), Modifier.fillMaxSize(), RoundedCornerShape(10.dp)) } }
            Column(Modifier.fillMaxWidth().graphicsLayer { alpha = leaving(state) }.padding(horizontal = 20.dp).weight(1f), Arrangement.SpaceEvenly) {
                Column {
                    Text(item.title, Modifier.fillMaxWidth().basicMarquee(), style = MaterialTheme.typography.titleLarge.copy(fontSize = 24.sp, lineHeight = 30.sp), maxLines = 1)
                    Text(item.by, Modifier.clickable(item.byId != null) { marks.onArtist() }.padding(vertical = 3.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                    Mark(if (marks.liked) Icons.Rounded.ThumbUp else Icons.Outlined.ThumbUp, if (marks.liked) "Liked" else "Like", marks.onLike)
                    Mark(Icons.Outlined.Download, "Download", marks.onDownload)
                    Mark(Icons.AutoMirrored.Outlined.PlaylistAdd, "Save", marks.onSave)
                    Mark(Icons.Outlined.Share, "Share", marks.onShare)
                }
                Column {
                    var seeking by remember { mutableStateOf<Float?>(null) }
                    val whole = now?.durationMs ?: 0
                    SeekBar(if (whole > 0) now!!.positionMs.toFloat() / whole else 0f, if (whole > 0) now!!.bufferedMs.toFloat() / whole else 0f, true, seeking, { seeking = it }, whole, { watch.seek((it * whole).toLong()) }, color = Color.White)
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), Arrangement.SpaceBetween) {
                        Text(clock(seeking?.let { (it * whole).toLong() } ?: now?.positionMs ?: 0), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        Text(clock(whole), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    }
                    if (now?.error?.isNotEmpty() == true) Text(now.error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Tap(Icons.Rounded.Shuffle, if (deck.shuffled) "Shuffle on" else "Shuffle off", 56.dp, 26.dp, deck.shuffled) { deck.shuffle(!deck.shuffled) }
                    Tap(Icons.Rounded.SkipPrevious, "Previous", 56.dp, 38.dp) { watch.previous() }
                    Box(Modifier.size(72.dp).clip(CircleShape).background(Color.White).clickable(role = Role.Button) { watch.toggle() }, Alignment.Center) {
                        if (now == null || now.waiting) CircularProgressIndicator(Modifier.size(34.dp), Color.Black, strokeWidth = 3.dp)
                        else Icon(if (now.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (now.playing) "Pause" else "Play", Modifier.size(42.dp), Color.Black)
                    }
                    Tap(Icons.Rounded.SkipNext, "Next", 56.dp, 38.dp) { watch.next() }
                    Tap(if (deck.repeat == Repeat.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat, when (deck.repeat) { Repeat.OFF -> "Repeat off"; Repeat.ALL -> "Repeat all"; Repeat.ONE -> "Repeat this song" }, 56.dp, 26.dp, deck.repeat != Repeat.OFF) {
                        deck.repeat = Repeat.entries[(deck.repeat.ordinal + 1) % 3]
                    }
                }
            }
            Row(Modifier.fillMaxWidth().height(56.dp).graphicsLayer { alpha = leaving(state) }, verticalAlignment = Alignment.CenterVertically) {
                listOf("Up next", "Lyrics", "Related").forEachIndexed { i, name ->
                    val there = when (i) { 1 -> deck.song?.lyrics != null; 2 -> deck.song?.related != null; else -> true }
                    Box(Modifier.weight(1f).fillMaxHeight().clickable(there, role = Role.Tab) { sheet = i }, Alignment.Center) { Text(name, color = Color.White.copy(alpha = if (there) 0.85f else 0.3f), style = MaterialTheme.typography.titleSmall) }
                }
            }
        }
    }
    sheet?.let { QueueSheet(deck, tube, actions, it, { s -> sheet = s }) { sheet = null } }
}

private val MINI_BACK = Color(0xFF242424)
private val MINI_COVER = 48.dp
private val MINI_EDGE = 16.dp

/** Buttons and text are gone before the player is halfway down. */
private fun leaving(state: FrameState) = (1f - state.progress * 2.5f).coerceIn(0f, 1f)

/** A quiet colour of its own for every song, behind the player. */
private fun tint(id: String): Color = Color.hsv((abs(id.hashCode()) % 360).toFloat(), 0.45f, 0.32f)

@Composable
private fun Tap(icon: ImageVector, label: String, size: Dp, picture: Dp, on: Boolean = true, onClick: () -> Unit) =
    Box(Modifier.size(size).clip(CircleShape).clickable(role = Role.Button, onClick = onClick), Alignment.Center) { Icon(icon, label, Modifier.size(picture), Color.White.copy(alpha = if (on) 1f else 0.55f)) }

@Composable
private fun Mark(icon: ImageVector, text: String, onClick: () -> Unit) = Row(
    Modifier.height(36.dp).clip(CircleShape).background(Color(0x26FFFFFF)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
) { Icon(icon, null, Modifier.size(20.dp), Color.White); Text(text, color = Color.White, style = MaterialTheme.typography.labelLarge) }

/** Sideways for the next or the previous song. */
@Composable
private fun Swipe(deck: Deck, modifier: Modifier, content: @Composable () -> Unit) {
    var by by remember { mutableFloatStateOf(0f) }
    var width by remember { mutableIntStateOf(1) }
    Box(modifier.onSizeChanged { width = it.width }.pointerInput(Unit) {
        detectHorizontalDragGestures(
            onDragEnd = { val go = by; by = 0f; if (go < -width * 0.22f) deck.skip(1) else if (go > width * 0.22f) deck.queue?.let { if (it.at > 0) deck.jump(it.at - 1) else deck.skip(-1) } }, onDragCancel = { by = 0f },
        ) { c, dx -> c.consume(); by += dx }
    }.graphicsLayer { translationX = by; alpha = 1f - (abs(by) / width * 0.6f).coerceAtMost(0.6f) }) { content() }
}

/** The small player above the bar. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BoxScope.SongMini(watch: Watch, deck: Deck, state: FrameState, now: Playing?, above: Dp, way: Float) {
    val item = deck.queue?.item ?: return
    val wayNow by rememberUpdatedState(way)
    Column(
        Modifier.align(Alignment.BottomCenter).padding(bottom = above).fillMaxWidth().height(MUSIC_MINI).graphicsLayer {
            // Rides on the upper edge of the large one, and is out of reach while that is up.
            alpha = ((state.progress - 0.8f) * 5f).coerceIn(0f, 1f)
            translationY = if (state.progress < 0.8f) way * 2 else (state.progress - 1f) * way
        }.drawBehind { if (state.progress >= 1f) drawRect(MINI_BACK) }.clickable(onClickLabel = "Open the player") { state.open() }.draggable(
                rememberDraggableState { dy -> state.drag(dy / wayNow) }, Orientation.Vertical, onDragStopped = { v -> state.release(v / wayNow) },
            ).testTag("songMini"),
    ) {
        Row(Modifier.weight(1f).padding(start = MINI_EDGE, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Swipe(deck, Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Cover(item.image, Modifier.size(MINI_COVER).graphicsLayer { alpha = if (state.progress >= 1f) 1f else 0f })
                    Column(Modifier.padding(start = 16.dp)) {
                        Text(item.title, Modifier.basicMarquee(), style = MaterialTheme.typography.titleSmall, maxLines = 1, color = Color.White)
                        Text(item.by, color = Color(0xFFAAAAAA), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (now == null || now.waiting) Box(Modifier.size(48.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(24.dp), Color.White, strokeWidth = 2.dp) }
            else Tap(if (now.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (now.playing) "Pause" else "Play", 48.dp, 30.dp) { watch.toggle() }
            Tap(Icons.Rounded.SkipNext, "Next", 48.dp, 30.dp) { watch.next() }
        }
        val at = now?.let { if (it.durationMs > 0) it.positionMs.toFloat() / it.durationMs else 0f } ?: 0f
        Box(Modifier.fillMaxWidth().height(2.dp).background(Color(0xFF3A3A3A))) { Box(Modifier.fillMaxWidth(at.coerceIn(0f, 1f)).fillMaxHeight().background(Color.White)) }
    }
}

/** Up next, the lyrics and related music. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QueueSheet(deck: Deck, tube: Tube, actions: MusicActions, part: Int, onPart: (Int) -> Unit, onClose: () -> Unit) = ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(true), containerColor = Color(0xFF121212)) {
    val q = deck.queue ?: return@ModalBottomSheet
    val song = deck.song
    Row(Modifier.fillMaxWidth().height(48.dp)) {
        listOf("Up next", "Lyrics", "Related").forEachIndexed { i, name ->
            Column(Modifier.weight(1f).clickable(role = Role.Tab) { onPart(i) }, horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.weight(1f), Alignment.Center) { Text(name, color = if (part == i) Color.White else Color(0xFFAAAAAA), style = MaterialTheme.typography.titleSmall) }
                Box(Modifier.fillMaxWidth(0.7f).height(2.dp).background(if (part == i) Color.White else Color.Transparent))
            }
        }
    }
    Box(Modifier.fillMaxWidth().fillMaxHeight(0.9f)) {
        when (part) {
            0 -> Queue(deck, q, actions)
            1 -> {
                val text by produceState<Pair<String, String>?>(null, song?.lyrics) { value = null; value = song?.lyrics?.let { try { tube.lyrics(it) } catch (e: IOException) { null } } ?: ("" to "") }
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp, 20.dp, 24.dp, 48.dp), Arrangement.spacedBy(20.dp)) {
                    val t = text
                    if (t == null) CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally), Color.White)
                    else if (t.first.isEmpty()) Text("No lyrics for this song.", color = Color(0xFFAAAAAA))
                    else { Text(t.first, style = MaterialTheme.typography.titleMedium.copy(fontSize = 19.sp, lineHeight = 31.sp)); Text(t.second, color = Color(0xFFAAAAAA), style = MaterialTheme.typography.bodySmall) }
                }
            }
            else -> {
                val feed by produceState<Feed?>(null, song?.related) { value = null; value = song?.related?.let { try { tube.page(Site.MUSIC, it) } catch (e: IOException) { null } } ?: Feed(emptyList()) }
                val list = rememberLazyListState()
                val closing = MusicActions({ i, l -> onClose(); actions.open(i, l) }, { t, n -> onClose(); actions.page(t, n) }, actions.menu, { onClose(); actions.playAll(it) })
                LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(bottom = 48.dp)) { feed?.let { if (it.items.isEmpty()) item { Text("Nothing related.", Modifier.padding(24.dp), Color(0xFFAAAAAA)) } else musicShelves(it, q.item.id, closing) } ?: item { MusicSkeleton() } }
            }
        }
    }
}

/** Tap to jump, hold the handle to move, swipe sideways to take out. */
@Composable
private fun Queue(deck: Deck, q: Deck.Queue, actions: MusicActions) {
    val list = rememberLazyListState(q.at)
    var held by remember { mutableStateOf<String?>(null) }
    var off by remember { mutableFloatStateOf(0f) }
    if (q.name.isNotEmpty()) Text("Playing from ${q.name}", Modifier.padding(16.dp, 8.dp), Color(0xFFAAAAAA), style = MaterialTheme.typography.bodySmall)
    LazyColumn(Modifier.fillMaxSize().padding(top = if (q.name.isNotEmpty()) 32.dp else 0.dp).testTag("queue"), list, PaddingValues(bottom = 48.dp)) {
        itemsIndexed(q.items, { _, i -> i.id }) { n, item ->
            var aside by remember { mutableFloatStateOf(0f) }
            var width by remember { mutableIntStateOf(1) }
            Row(
                Modifier.then(if (held == item.id) Modifier else Modifier.animateItem()).onSizeChanged { width = it.width }.graphicsLayer { translationY = if (held == item.id) off else 0f; translationX = aside }
                    .background(if (n == q.at) Color(0xFF2A2A2A) else Color(0xFF121212)).pointerInput(item.id) {
                        detectHorizontalDragGestures(onDragEnd = { if (abs(aside) > width * 0.4f) deck.queue?.items?.indexOfFirst { it.id == item.id }?.let(deck::remove); aside = 0f }, onDragCancel = { aside = 0f }) { c, dx -> c.consume(); aside += dx }
                    }, verticalAlignment = Alignment.CenterVertically,
            ) {
                SongRow(item, n == q.at, Modifier.weight(1f), onMenu = { actions.menu(item) }) { deck.jump(n) }
                Box(Modifier.width(44.dp).heightIn(min = 72.dp).pointerInput(item.id) {
                    detectDragGesturesAfterLongPress({ held = item.id; off = 0f }, { held = null; off = 0f }, { held = null; off = 0f }) { c, by ->
                        c.consume()
                        off += by.y
                        val at = deck.queue?.items?.indexOfFirst { it.id == item.id } ?: return@detectDragGesturesAfterLongPress
                        val high = size.height
                        if (off > high * 0.6f && at < deck.queue!!.items.lastIndex) { deck.move(at, at + 1); off -= high } else if (off < -high * 0.6f && at > 0) { deck.move(at, at - 1); off += high }
                    }
                }, Alignment.Center) { Icon(Icons.Rounded.DragHandle, "Move", tint = Color(0xFFAAAAAA)) }
            }
        }
    }
    LaunchedEffect(Unit) { list.scrollToItem(q.at) }
}
