package app.tubenest.ui.music

import app.tubenest.ui.rim
import app.tubenest.ui.glass
import app.tubenest.ui.LocalGlass
import app.tubenest.ui.GlassSource
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.GraphicEq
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import app.tubenest.core.Playing
import app.tubenest.tube.Deck
import app.tubenest.tube.Item
import app.tubenest.tube.Repeat
import app.tubenest.tube.Tube
import app.tubenest.ui.player.DoubleTap
import app.tubenest.ui.player.FrameState
import app.tubenest.ui.player.SeekBar
import app.tubenest.ui.player.clock
import app.tubenest.watch.Watch
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import java.io.IOException
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** What the song's buttons do. */
class SongMarks(val liked: Boolean, val onLike: () -> Unit, val onSave: () -> Unit, val onShare: () -> Unit, val onDownload: () -> Unit, val onMenu: () -> Unit, val onArtist: () -> Unit)

/** The small player and the bar under it are one surface. */
val MINI_BACK = Color(0xFF1D1D1D)
private val MINI_COVER = 48.dp
private val MINI_EDGE = 16.dp
private val Grey = Color(0xFFAAAAAA)

/** Up to here the cover grows and the buttons move up with the sheet; from here on the player folds into the small bar at the top. The sheet rests here, too. */
private const val HALF = 0.4f

private enum class Part { QUEUE, LYRICS }

/** The sheet at the player's lower edge: 0 only its handle shows, [HALF] the player stays usable above it, 1 it reaches up to the small bar. */
@Stable
private class SheetState(private val scope: CoroutineScope) {
    private val at = Animatable(0f)
    var part by mutableStateOf(Part.QUEUE)
    var way = 1f
    val up get() = at.value
    /** Where it stops first: half-way, or all the way up where there is no room for half. */
    var first = HALF
    /** Where it stands or is on its way to. */
    var rest by mutableFloatStateOf(0f)
        private set
    fun drag(px: Float) { scope.launch { at.snapTo((at.value - px / way).coerceIn(0f, 1f)) } }
    fun go(to: Float, velocity: Float = 0f) { rest = to; scope.launch { at.animateTo(to, spring(Spring.DampingRatioNoBouncy, 420f), velocity) } }
    fun close() = go(0f)
    fun shut() { rest = 0f; scope.launch { at.snapTo(0f) } }

    /** [velocity] in pixels, downwards. */
    fun release(velocity: Float) {
        val stops = listOf(0f, first, 1f).distinct()
        val now = at.value
        go(
            when {
                velocity < -900 -> stops.firstOrNull { it > now + 0.01f } ?: 1f
                velocity > 900 -> stops.lastOrNull { it < now - 0.01f } ?: 0f
                else -> stops.minBy { abs(it - now) }
            }, -velocity / way,
        )
    }
}

/**
 * The large player, laid out like YouTube Music's (measured in its version 9.51). [way] is how far it slides down to become the small one, [bar] what lies below that.
 * [picture] shows the video in place of the cover. Everything that moves is laid out once and only drawn elsewhere.
 */
@Composable
fun BoxScope.SongPage(watch: Watch, deck: Deck, tube: Tube, state: FrameState, now: Playing?, marks: SongMarks, actions: MusicActions, way: Float, bar: Float, height: Float, shape: SongShape, picture: Boolean, hasPicture: Boolean, onPicture: (Boolean) -> Unit) {
    val q = deck.queue ?: return
    val item = q.item
    val scope = rememberCoroutineScope()
    val glass = LocalGlass.current
    val sheet = remember { SheetState(scope) }
    val open by remember { derivedStateOf { sheet.up > 0f } }
    val shade by animateColorAsState(rememberShade(item), label = "shade")
    val wayNow by rememberUpdatedState(way)
    val barNow by rememberUpdatedState(bar)
    var lifting by remember { mutableStateOf(false) }
    // Closed, the sheet always stands for the queue again.
    LaunchedEffect(open) { state.covered = open; if (!open) sheet.part = Part.QUEUE }
    LaunchedEffect(state.small) { if (state.small) sheet.shut() }
    // Only there while it's open, so that it always comes before the player's own.
    if (open && !state.small) BackHandler { sheet.close() }

    BoxWithConstraints(
        Modifier.fillMaxSize().graphicsLayer {
            // Out of reach of any finger once it is small.
            translationY = if (state.progress >= 1f) height * 2 else state.progress * wayNow
        }.drawWithContent {
            // The bar comes up from below as this goes down.
            clipRect(bottom = size.height - state.progress * (wayNow + barNow)) { this@drawWithContent.drawContent() }
        }.drawBehind {
            // Glass is under it already and only has to come into sight.
            val solid = if (glass) ((1f - state.progress) / 0.3f).coerceIn(0f, 1f) else 1f
            drawRect(Color.Black, alpha = solid)
            drawRect(Brush.verticalGradient(listOf(shade, deep(shade))), alpha = solid)
            // Takes on the small player's colour on its way there.
            drawRect(MINI_BACK, alpha = state.progress * solid)
        }.draggable(
            rememberDraggableState { dy ->
                if (state.progress == 0f && !lifting && sheet.up == 0f && dy < 0) { lifting = true; sheet.part = Part.QUEUE }
                if (lifting || sheet.up > 0f) sheet.drag(dy) else state.drag(dy / wayNow)
            }, Orientation.Vertical, enabled = !state.small,
            onDragStarted = { lifting = sheet.up > 0f }, onDragStopped = { v -> if (lifting) sheet.release(v) else state.release(v / wayNow); lifting = false },
        ).testTag("songPage"),
    ) {
        val density = LocalDensity.current
        val w = constraints.maxWidth.toFloat()
        val top = WindowInsets.statusBars.getTop(density).toFloat()
        val under = WindowInsets.navigationBars.getBottom(density).toFloat()
        fun px(d: Dp) = with(density) { d.toPx() }
        fun dp(p: Float) = with(density) { p.toDp() }
        val still = shape.still
        sheet.first = if (still) 1f else HALF
        val coverSide = shape.cover
        val half = px(shape.half)
        val closedTop = height - under - px(shape.peek)
        val openTop = top + px(MUSIC_MINI)
        sheet.way = closedTop - openTop
        fun sheetTop() = lerp(closedTop, openTop, sheet.up)
        val halfTop = lerp(closedTop, openTop, HALF)
        val side = px(coverSide)
        val coverY = px(shape.coverY)
        // How wide the cover gets on the way, and where.
        val grown = minOf(w, halfTop - px(104.dp))
        val grownY = halfTop - px(105.dp) - grown
        val whole = grown >= w - 1f
        val titleY = if (still) px(shape.title) else coverY + side + minOf(px(24.dp), (closedTop - px(136.dp) - coverY - side - px(100.dp)) / 2)
        fun early() = if (still) 0f else (sheet.up / HALF).coerceAtMost(1f)
        fun late() = if (still) sheet.up else ((sheet.up - HALF) / (1f - HALF)).coerceIn(0f, 1f)
        /** How much of the queue can be seen. */
        fun shown() = (sheet.up / HALF).coerceAtMost(1f)
        /** How much the cover melts into the page, above and below. */
        fun melt() = ((early() - 0.5f) * 2f).coerceAtLeast(0f) * (1f - late() * 5f).coerceIn(0f, 1f)
        val row = Modifier.align(if (shape.sideways) Alignment.TopStart else Alignment.TopCenter).then(if (shape.sideways) Modifier.width(shape.half) else Modifier.widthIn(max = 560.dp).fillMaxWidth())
        val narrow = if (shape.sideways) Modifier.align(Alignment.TopStart).padding(start = shape.half).widthIn(max = 560.dp).fillMaxWidth() else row

        Covers(watch, deck, q, state.small || open || !picture, Modifier.width(shape.half).height(coverSide).graphicsLayer {
            val p = state.progress
            val s: Float
            val x: Float
            val y: Float
            val left = (half - side) / 2
            val rests = px(shape.coverX)
            // Its neighbours must not come over the buttons beside it.
            clip = shape.sideways && p == 0f && sheet.up == 0f
            if (p > 0f) {
                s = lerp(1f, px(MINI_COVER) / side, p)
                x = lerp(rests, px(MINI_EDGE), p)
                y = lerp(coverY, px(MUSIC_MINI - 2.dp - MINI_COVER) / 2, p)
            } else {
                s = lerp(lerp(side, grown, early()), px(MINI_COVER), late()) / side
                x = lerp(lerp(rests, (w - grown) / 2, early()), px(MINI_EDGE), late())
                y = lerp(lerp(coverY, grownY, early()), top + px((MUSIC_MINI - MINI_COVER) / 2), late())
            }
            transformOrigin = TransformOrigin(0f, 0f)
            scaleX = s
            scaleY = s
            translationX = x - left * s
            translationY = y
        }, coverSide, ::melt) { if (whole) 1f - early() * (1f - late()) else 1f }
        // The upper row.
        Box(row.graphicsLayer { translationY = top; alpha = leaving(state) * (1f - late() * 2f).coerceIn(0f, 1f) }.height(48.dp).padding(horizontal = 8.dp)) {
            Tap(Icons.Rounded.KeyboardArrowDown, "Minimise", 48.dp, 30.dp) { if (sheet.up > 0f) sheet.close() else state.shrink() }
            Row(Modifier.align(Alignment.Center).height(36.dp).clip(CircleShape).background(PILL).rim(CircleShape)) {
                Way(Icons.Outlined.Headphones, "Song", !picture, hasPicture) { onPicture(false) }
                if (hasPicture) Way(Icons.Outlined.PlayCircle, "Video", picture, true) { onPicture(true) }
            }
            Box(Modifier.align(Alignment.CenterEnd)) { Tap(Icons.Rounded.MoreVert, "More", 48.dp, 24.dp, onClick = marks.onMenu) }
        }

        Column(narrow.graphicsLayer { translationY = lerp(titleY, halfTop - px(194.dp), early()); alpha = leaving(state) * (1f - late() * 5f).coerceIn(0f, 1f) }.padding(start = if (shape.low) 80.dp else 20.dp, end = 20.dp)) {
            Row(Modifier.clip(RoundedCornerShape(6.dp)).clickable(item.byId != null) { marks.onArtist() }, verticalAlignment = Alignment.CenterVertically) {
                Text(item.title, Modifier.weight(1f, fill = false).basicMarquee(), Color.White, style = MaterialTheme.typography.titleLarge.copy(fontSize = 22.sp, lineHeight = 29.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                if (item.byId != null) Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.padding(start = 4.dp).size(24.dp), Grey)
            }
            Text(item.by, color = Grey, style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 19.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }

        if (!shape.bare) Row(narrow.graphicsLayer { translationY = if (still) px(shape.marks) else titleY + px(70.dp) - (closedTop - sheetTop()); alpha = leaving(state) * (1f - sheet.up * 5f).coerceIn(0f, 1f) }.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp), Arrangement.spacedBy(8.dp)) {
            Row(Modifier.height(36.dp).clip(CircleShape).background(PILL).rim(CircleShape), verticalAlignment = Alignment.CenterVertically) {
                Mark(if (marks.liked) Icons.Rounded.ThumbUp else Icons.Outlined.ThumbUp, if (marks.liked) "Liked" else "Like", Color.Transparent, marks.onLike)
                Box(Modifier.size(1.dp, 22.dp).background(Color(0x33FFFFFF)))
                // As in the original, what isn't liked is also left.
                Box(Modifier.fillMaxHeight().width(48.dp).clickable(role = Role.Button) { if (marks.liked) marks.onLike(); deck.skip(1) }, Alignment.Center) { Icon(Icons.Outlined.ThumbDown, "Dislike", Modifier.size(20.dp), Color.White) }
            }
            if (deck.song?.lyrics != null) Mark(Icons.Rounded.FormatQuote, "Lyrics", PILL) { sheet.part = Part.LYRICS; sheet.go(sheet.first) }
            Mark(Icons.Outlined.Download, "Download", PILL, marks.onDownload)
            Mark(Icons.AutoMirrored.Outlined.PlaylistAdd, "Save", PILL, marks.onSave)
            Mark(Icons.Outlined.Share, "Share", PILL, marks.onShare)
        }

        Column(narrow.graphicsLayer {
            val gone = (1f - late() * 6f).coerceIn(0f, 1f)
            // Not under the finger once it can't be seen.
            translationY = if (gone == 0f) height * 2 else if (still) px(shape.controls) else sheetTop() - px(136.dp) + px(8.dp) * early()
            alpha = leaving(state) * gone
        }) {
            Column(Modifier.height(40.dp).padding(horizontal = 20.dp)) {
                var seeking by remember { mutableStateOf<Float?>(null) }
                val whole = now?.durationMs ?: 0
                Box(Modifier.height(14.dp)) { SeekBar(if (whole > 0) now!!.positionMs.toFloat() / whole else 0f, if (whole > 0) now!!.bufferedMs.toFloat() / whole else 0f, true, seeking, { seeking = it }, whole, { watch.seek((it * whole).toLong()) }, color = Color.White) }
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.SpaceBetween) {
                    Text(clock(seeking?.let { (it * whole).toLong() } ?: now?.positionMs ?: 0), color = Grey, style = MaterialTheme.typography.bodySmall)
                    Text(clock(whole), color = Grey, style = MaterialTheme.typography.bodySmall)
                }
            }
            Row(Modifier.fillMaxWidth().height(72.dp).padding(horizontal = 4.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Tap(Icons.Rounded.Shuffle, if (deck.shuffled) "Shuffle on" else "Shuffle off", 56.dp, 26.dp, deck.shuffled) { deck.shuffle(!deck.shuffled) }
                Tap(Icons.Rounded.SkipPrevious, "Previous", 56.dp, 46.dp) { watch.previous() }
                Box(Modifier.size(72.dp).clip(CircleShape).background(Color.White).clickable(role = Role.Button) { watch.toggle() }, Alignment.Center) {
                    if (now == null || now.waiting) CircularProgressIndicator(Modifier.size(34.dp), Color.Black, strokeWidth = 3.dp)
                    else Icon(if (now.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (now.playing) "Pause" else "Play", Modifier.size(44.dp), Color.Black)
                }
                Tap(Icons.Rounded.SkipNext, "Next", 56.dp, 46.dp) { watch.next() }
                Tap(if (deck.repeat == Repeat.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat, when (deck.repeat) { Repeat.OFF -> "Repeat off"; Repeat.ALL -> "Repeat all"; Repeat.ONE -> "Repeat this song" }, 56.dp, 26.dp, deck.repeat != Repeat.OFF) {
                    deck.repeat = Repeat.entries[(deck.repeat.ordinal + 1) % 3]
                }
            }
            if (now?.error?.isNotEmpty() == true) Text(now.error, Modifier.padding(horizontal = 20.dp), MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, maxLines = 1)
        }

        // The small bar at the top, above the open sheet.
        if (open) Box(Modifier.fillMaxWidth().height(MUSIC_MINI).graphicsLayer { translationY = if (late() < 0.7f) -height else top; alpha = ((late() - 0.7f) / 0.3f).coerceIn(0f, 1f) }.clickable(onClickLabel = "Close the queue") { sheet.close() }) {
            MiniRow(watch, item, now, false)
        }

        Column(
            Modifier.fillMaxWidth().height(dp(height - openTop)).graphicsLayer { translationY = sheetTop(); alpha = leaving(state) }.clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                .drawBehind { drawRect(sheetShade(shade), alpha = late()) }.testTag("songSheet"),
        ) {
            Column(Modifier.fillMaxWidth().clickable(!open, onClickLabel = "Open the queue") { sheet.part = Part.QUEUE; sheet.go(sheet.first) }.semantics { contentDescription = "Your queue" }, horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.padding(vertical = 6.dp).size(40.dp, 4.dp).background(Color(0x66FFFFFF), CircleShape))
                val name = q.name.ifEmpty { q.items.first().title + " mix" }
                Box(Modifier.fillMaxWidth().height(if (sheet.part == Part.QUEUE) 48.dp else 8.dp)) {
                    if (sheet.part == Part.QUEUE) {
                        Text(name, Modifier.align(Alignment.Center).padding(horizontal = 48.dp).graphicsLayer { alpha = (1f - sheet.up * 8f).coerceIn(0f, 1f) }, Color.White, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (open) Row(Modifier.fillMaxSize().graphicsLayer { alpha = shown() }.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(name, Modifier.weight(1f), Color.White, style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp, fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Tap(Icons.AutoMirrored.Outlined.PlaylistAdd, "Save to playlist", 48.dp, 26.dp, onClick = marks.onSave)
                        }
                    }
                }
            }
            if (open && sheet.part == Part.QUEUE && deck.tunes.size > 1) Row(Modifier.fillMaxWidth().graphicsLayer { alpha = shown() }.horizontalScroll(rememberScrollState()).padding(start = 16.dp, top = 10.dp, end = 16.dp, bottom = 16.dp).testTag("tunes"), Arrangement.spacedBy(8.dp)) {
                for (t in deck.tunes.drop(1)) {
                    val on = t == deck.tune
                    Box(Modifier.height(32.dp).clip(RoundedCornerShape(8.dp)).background(if (on) Color.White else PILL).selectable(on, role = Role.Tab) { deck.tune(t) }.padding(horizontal = 16.dp), Alignment.Center) { Text(t.label, color = if (on) Color.Black else Color.White, style = MaterialTheme.typography.labelLarge, maxLines = 1) }
                }
            }
            if (open) Box(Modifier.fillMaxSize().graphicsLayer { alpha = shown() }.nestedScroll(remember(sheet) { Pull(sheet) })) {
                when (sheet.part) {
                    Part.QUEUE -> {
                        // At half height, the last ones must come up into sight as well.
                        val low by remember { derivedStateOf { sheet.up < 0.7f } }
                        Queue(deck, q, actions, sheetShade(shade), row(shade), ::late, !still && sheet.rest == HALF, dp(under + if (low && !still) halfTop - openTop else 0f) + 24.dp)
                    }
                    Part.LYRICS -> Lyrics(deck, tube, dp(under + if (still) 0f else halfTop - openTop) + 24.dp)
                }
            }
        }
    }
}

/** The list moves the sheet when it can't scroll itself. At half height, the queue only ever scrolls; there the handle moves the sheet. */
private class Pull(private val sheet: SheetState) : NestedScrollConnection {
    private var pulled = false
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (source != NestedScrollSource.UserInput || !pulled || available.y >= 0 || sheet.up >= 1f) return Offset.Zero
        sheet.drag(available.y)
        return Offset(0f, available.y)
    }
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (source != NestedScrollSource.UserInput || available.y <= 0) return Offset.Zero
        if (!pulled && sheet.part == Part.QUEUE && sheet.up <= HALF + 0.01f) return Offset.Zero
        pulled = true
        sheet.drag(available.y)
        return Offset(0f, available.y)
    }
    override suspend fun onPreFling(available: Velocity): Velocity {
        if (!pulled) return Velocity.Zero
        pulled = false
        sheet.release(available.y)
        return available
    }
}

private val PILL = Color(0x1FFFFFFF)

/** Buttons and text are gone before the player is halfway down. */
private fun leaving(state: FrameState) = (1f - state.progress * 2.5f).coerceIn(0f, 1f)

private fun tone(c: Color, by: Float) = Color(c.red * by, c.green * by, c.blue * by)
private fun deep(c: Color) = tone(c, 0.2f)
private fun sheetShade(c: Color) = tone(c, 0.72f)
private fun row(c: Color) = tone(c, 1.25f)

/** The cover's own colour, dark enough for white text. */
@Composable
private fun rememberShade(item: Item): Color {
    val context = LocalContext.current
    return produceState(Color(0xFF2A2A2A), item.image) {
        val url = item.image ?: return@produceState
        val small = SingletonImageLoader.get(context).execute(ImageRequest.Builder(context).data(url).size(48).allowHardware(false).build()).image?.toBitmap(24, 24) ?: return@produceState
        value = shadeOf(IntArray(24 * 24).also { small.getPixels(it, 0, 24, 0, 0, 24, 24) })
    }.value
}

/** Strong colours count more than pale ones; a picture without any gives a grey. */
fun shadeOf(pixels: IntArray): Color {
    val hsv = FloatArray(3)
    val weight = FloatArray(12)
    val sums = Array(12) { FloatArray(2) }
    for (p in pixels) {
        val r = (p shr 16 and 255) / 255f
        val g = (p shr 8 and 255) / 255f
        val b = (p and 255) / 255f
        val high = maxOf(r, g, b)
        val span = high - minOf(r, g, b)
        hsv[0] = if (span == 0f) 0f else 60f * when (high) { r -> ((g - b) / span + 6f) % 6f; g -> (b - r) / span + 2f; else -> (r - g) / span + 4f }
        hsv[1] = if (high == 0f) 0f else span / high
        val n = (hsv[0] / 30f).toInt().coerceIn(0, 11)
        val k = hsv[1] * high
        weight[n] += k
        sums[n][0] += hsv[0] * k
        sums[n][1] += hsv[1] * k
    }
    val best = weight.indices.maxBy { weight[it] }
    if (weight[best] < pixels.size * 0.02f) return Color(0xFF2E2E2E)
    return Color.hsv((sums[best][0] / weight[best]).coerceIn(0f, 359.9f), (sums[best][1] / weight[best]).coerceIn(0.25f, 0.8f), 0.24f)
}

@Composable
private fun Tap(icon: ImageVector, label: String, size: Dp, picture: Dp, on: Boolean = true, onClick: () -> Unit) =
    Box(Modifier.size(size).clip(CircleShape).clickable(role = Role.Button, onClick = onClick), Alignment.Center) { Icon(icon, label, Modifier.size(picture), Color.White.copy(alpha = if (on) 1f else 0.85f)) }

/** Song or video. */
@Composable
private fun Way(icon: ImageVector, label: String, on: Boolean, choice: Boolean, onClick: () -> Unit) =
    Box(Modifier.size(48.dp, 36.dp).clip(CircleShape).background(if (on && choice) Color(0x33FFFFFF) else Color.Transparent).clickable(choice, role = Role.Tab, onClick = onClick), Alignment.Center) { Icon(icon, label, Modifier.size(20.dp), Color.White.copy(alpha = if (choice) 1f else 0.4f)) }

@Composable
private fun Mark(icon: ImageVector, text: String, back: Color, onClick: () -> Unit) = Row(
    Modifier.height(36.dp).clip(CircleShape).background(back).then(if (back == PILL) Modifier.rim(CircleShape) else Modifier).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
) { Icon(icon, null, Modifier.size(20.dp), Color.White); Text(text, color = Color.White, style = MaterialTheme.typography.labelLarge) }

/** The cover with its neighbours a screen's width away: a swipe brings the next or the previous song. */
@Composable
private fun Covers(watch: Watch, deck: Deck, q: Deck.Queue, shown: Boolean, modifier: Modifier, side: Dp, melt: () -> Float, round: () -> Float) {
    val scope = rememberCoroutineScope()
    val by = remember { Animatable(0f) }
    var width by remember { mutableIntStateOf(1) }
    val at by rememberUpdatedState(q.at)
    val last by rememberUpdatedState(q.items.lastIndex)
    Box(modifier.onSizeChanged { width = it.width }.testTag("covers").pointerInput(Unit) {
        val speed = VelocityTracker()
        fun back() { scope.launch { by.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow)) } }
        detectHorizontalDragGestures(
            onDragStart = { speed.resetTracking() }, onDragCancel = { back() },
            onDragEnd = {
                val v = speed.calculateVelocity().x
                val to = when { (by.value < -width * 0.4f || v < -900) && by.value < 0 && at < last -> 1; (by.value > width * 0.4f || v > 900) && by.value > 0 && at > 0 -> -1; else -> 0 }
                if (to == 0) back() else scope.launch { by.animateTo(-to * width.toFloat(), spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow), v); deck.jump(at + to); by.snapTo(0f) }
            },
        ) { c, dx -> c.consume(); speed.addPosition(c.uptimeMillis, c.position); val stuck = by.value + dx < 0 && at >= last || by.value + dx > 0 && at <= 0; scope.launch { by.snapTo(by.value + if (stuck) dx * 0.3f else dx) } }
    }, Alignment.Center) {
        for (n in q.at - 1..q.at + 1) {
            val item = q.items.getOrNull(n) ?: continue
            // Keeps its picture when it becomes the middle one.
            key(item.id) { Box(Modifier.size(side).graphicsLayer { translationX = (n - q.at) * width + by.value; alpha = if (n != q.at && by.value == 0f) 0f else 1f }) { if (shown || n != q.at) Cover(large(item.image), Modifier.fillMaxSize().graphicsLayer {
                shape = RoundedCornerShape(12.dp * round())
                clip = true
                if (melt() > 0f) compositingStrategy = CompositingStrategy.Offscreen
            }.drawWithContent {
                drawContent()
                // The page shows through it, so that both are always the same colour. Measured in the original.
                val m = melt()
                if (m > 0f) drawRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = 1f - m), 0.29f to Color.Black, 0.59f to Color.Black, 0.75f to Color.Black.copy(alpha = 1f - 0.55f * m), 0.91f to Color.Black.copy(alpha = 1f - m)), blendMode = BlendMode.DstIn)
            }, RoundedCornerShape(0.dp)) } }
        }
        DoubleTap(watch, Modifier.size(side))
    }
}

/** What the small player stands on with Liquid Glass. Lies under the large one, whose cover flies over it into its place. */
@Composable
fun BoxScope.SongGlass(source: GlassSource, state: FrameState, above: Dp, way: Float) = Box(
    Modifier.align(Alignment.BottomCenter).padding(start = 8.dp, end = 8.dp, bottom = above + 2.dp).fillMaxWidth().height(MUSIC_MINI - 4.dp).graphicsLayer {
        alpha = ((state.progress - 0.6f) * 5f).coerceIn(0f, 1f)
        translationY = (state.progress - 1f) * way
    }.glass(source, 22.dp).testTag("songGlass"),
)

/** The small player above the bar. */
@Composable
fun BoxScope.SongMini(watch: Watch, deck: Deck, state: FrameState, now: Playing?, above: Dp, way: Float) {
    val item = deck.queue?.item ?: return
    val wayNow by rememberUpdatedState(way)
    val settled by remember { derivedStateOf { state.progress >= 1f } }
    val glass = LocalGlass.current
    Box(
        Modifier.align(Alignment.BottomCenter).padding(bottom = above).fillMaxWidth().height(MUSIC_MINI).graphicsLayer {
            // Rides on the upper edge of the large one, and is out of reach while that is up.
            alpha = ((state.progress - 0.8f) * 5f).coerceIn(0f, 1f)
            translationY = if (state.progress < 0.8f) way * 2 else (state.progress - 1f) * way
        }.drawBehind { if (state.progress >= 1f && !glass) drawRect(MINI_BACK) }.clickable(onClickLabel = "Open the player") { state.open() }.draggable(
            rememberDraggableState { dy -> state.drag(dy / wayNow) }, Orientation.Vertical, onDragStopped = { v -> state.release(v / wayNow) },
        ).testTag("songMini"),
    ) {
        MiniRow(watch, item, now, settled, deck)
        val at = now?.let { if (it.durationMs > 0) it.positionMs.toFloat() / it.durationMs else 0f } ?: 0f
        Box(Modifier.align(Alignment.BottomStart).then(if (glass) Modifier.padding(start = 28.dp, end = 28.dp, bottom = 3.dp) else Modifier).fillMaxWidth(at.coerceIn(0f, 1f)).height(2.dp).background(Color.White))
    }
}

/** Without its [cover] while the large one is on its way to that place. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MiniRow(watch: Watch, item: Item, now: Playing?, cover: Boolean, deck: Deck? = null) = Row(Modifier.fillMaxWidth().height(MUSIC_MINI).padding(start = MINI_EDGE, end = if (deck != null && LocalGlass.current) 10.dp else 0.dp), verticalAlignment = Alignment.CenterVertically) {
    val words = @Composable {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Cover(item.image, Modifier.size(MINI_COVER).graphicsLayer { alpha = if (cover) 1f else 0f })
            Column(Modifier.padding(start = 16.dp)) {
                Text(item.title, Modifier.basicMarquee(), style = MaterialTheme.typography.titleSmall, maxLines = 1, color = Color.White)
                Text(item.by, color = if (LocalGlass.current) Color.White.copy(alpha = 0.85f) else Grey, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    if (deck != null) Swipe(deck, Modifier.weight(1f)) { words() } else Box(Modifier.weight(1f)) { words() }
    if (now == null || now.waiting) Box(Modifier.size(48.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(24.dp), Color.White, strokeWidth = 2.dp) }
    else Tap(if (now.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (now.playing) "Pause" else "Play", 48.dp, 30.dp) { watch.toggle() }
    Tap(Icons.Rounded.SkipNext, "Next", 48.dp, 30.dp) { watch.next() }
}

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

@Composable
private fun Lyrics(deck: Deck, tube: Tube, end: Dp) {
    val page = deck.song?.lyrics
    val text by produceState<Pair<String, String>?>(null, page) { value = null; value = page?.let { try { tube.lyrics(it) } catch (e: IOException) { null } } ?: ("" to "") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp, 12.dp, 24.dp, end).testTag("lyrics"), Arrangement.spacedBy(20.dp)) {
        val t = text
        if (t == null) CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally), Color.White)
        else if (t.first.isEmpty()) Text("No lyrics for this song.", color = Grey)
        else { Text(t.first, color = Color.White, style = MaterialTheme.typography.titleMedium.copy(fontSize = 20.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold)); Text(t.second, color = Grey, style = MaterialTheme.typography.bodySmall) }
    }
}

/** Tap to jump, pull the handle to move, hold for the menu, swipe sideways to take out. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Queue(deck: Deck, q: Deck.Queue, actions: MusicActions, back: Color, now: Color, late: () -> Float, half: Boolean, end: Dp) {
    val list = rememberLazyListState(q.at)
    // Back at half height it starts with what plays, as when it opens.
    LaunchedEffect(half) { if (half) deck.queue?.let { list.animateScrollToItem(it.at) } }
    var held by remember { mutableStateOf<String?>(null) }
    var off by remember { mutableFloatStateOf(0f) }
    LazyColumn(Modifier.fillMaxSize().testTag("queue"), list, PaddingValues(bottom = end)) {
        itemsIndexed(q.items, { _, i -> i.id }) { n, item ->
            var aside by remember { mutableFloatStateOf(0f) }
            var width by remember { mutableIntStateOf(1) }
            Row(
                Modifier.then(if (held == item.id) Modifier else Modifier.animateItem()).onSizeChanged { width = it.width }.graphicsLayer { translationY = if (held == item.id) off else 0f; translationX = aside }
                    .drawBehind { if (n == q.at) drawRect(now, alpha = late()) else if (held == item.id || aside != 0f) drawRect(back) }.pointerInput(item.id) {
                        detectHorizontalDragGestures(onDragEnd = { if (abs(aside) > width * 0.4f) deck.queue?.items?.indexOfFirst { it.id == item.id }?.let(deck::remove); aside = 0f }, onDragCancel = { aside = 0f }) { c, dx -> c.consume(); aside += dx }
                    }.combinedClickable(onLongClick = { actions.menu(item) }) { deck.jump(n) }.fillMaxWidth().height(64.dp).padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(48.dp), Alignment.Center) {
                    Cover(item.image, Modifier.fillMaxSize())
                    if (n == q.at) Box(Modifier.fillMaxSize().background(Color(0x99000000), RoundedCornerShape(4.dp)), Alignment.Center) { Icon(Icons.Rounded.GraphicEq, "Playing", tint = Color.White) }
                }
                Column(Modifier.weight(1f).padding(start = 16.dp)) {
                    Text(item.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                    Text(item.under(), color = Grey, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                }
                Box(Modifier.size(56.dp, 64.dp).pointerInput(item.id) {
                    detectDragGestures({ held = item.id; off = 0f }, { held = null; off = 0f }, { held = null; off = 0f }) { c, by ->
                        c.consume()
                        off += by.y
                        val at = deck.queue?.items?.indexOfFirst { it.id == item.id } ?: return@detectDragGestures
                        val high = size.height
                        if (off > high * 0.6f && at < deck.queue!!.items.lastIndex) { deck.move(at, at + 1); off -= high } else if (off < -high * 0.6f && at > 0) { deck.move(at, at - 1); off += high }
                    }
                }, Alignment.Center) { Icon(Icons.Rounded.DragHandle, "Move", tint = Grey) }
            }
        }
    }
}
