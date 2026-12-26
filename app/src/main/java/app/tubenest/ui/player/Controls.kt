package app.tubenest.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import app.tubenest.core.Playing
import app.tubenest.tube.Deck
import app.tubenest.ui.tube.Red
import app.tubenest.ui.tube.Still
import app.tubenest.watch.Watch
import kotlinx.coroutines.delay

fun clock(ms: Long): String {
    val s = ms.coerceAtLeast(0) / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

private val Shade = Color(0x66000000)

/** Everything on the large picture: taps, skips, buttons and the bar. */
@Composable
fun Controls(watch: Watch, deck: Deck, state: FrameState, now: Playing?, onMenu: () -> Unit) {
    var shown by remember { mutableStateOf(true) }
    var touched by remember { mutableIntStateOf(0) }
    var seeking by remember { mutableStateOf<Float?>(null) }
    var fast by remember { mutableStateOf(false) }
    var before by remember { mutableStateOf(1f) }
    var skipped by remember { mutableIntStateOf(0) }
    var skippedAt by remember { mutableLongStateOf(0L) }
    val haptics = LocalHapticFeedback.current
    val current by rememberUpdatedState(now)
    val ended = now?.ended == true
    val next = deck.upNext.takeIf { deck.countdown != null }
    val over = (shown || ended || seeking != null) && next == null
    LifecycleStartEffect(state.small) { deck.seen = !state.small; onStopOrDispose { deck.seen = false } }

    LaunchedEffect(shown, touched, now?.playing, seeking) { if (shown && now?.playing == true && seeking == null) { delay(3_000); shown = false } }
    LaunchedEffect(skipped, skippedAt) { if (skipped != 0) { delay(800); skipped = 0 } }

    fun skipBy(seconds: Int) {
        val p = current ?: return
        skipped = if ((skipped > 0) == (seconds > 0)) skipped + seconds else seconds
        skippedAt = System.nanoTime()
        shown = false
        watch.seek((p.positionMs + seconds * 1000L).coerceIn(0, if (p.durationMs > 0) p.durationMs else Long.MAX_VALUE))
    }

    Box(
        Modifier.fillMaxSize().testTag("picture").pointerInput(Unit) {
            // Two fingers fill the screen, or fit the whole picture in again.
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                var zoom = 1f
                do {
                    val e = awaitPointerEvent()
                    if (e.changes.size > 1) {
                        zoom *= e.calculateZoom()
                        e.changes.forEach { if (it.positionChanged()) it.consume() }
                        if (state.full && (zoom > 1.12f || zoom < 0.9f)) { watch.fill(zoom > 1f); zoom = 1f }
                    }
                } while (e.changes.any { it.pressed })
            }
        }.pointerInput(Unit) {
            fun side(x: Float) = if (x < size.width / 3f) -10 else if (x > size.width * 2 / 3f) 10 else 0
            detectTapGestures(
                onPress = { tryAwaitRelease(); if (fast) { fast = false; watch.rate(before) } },
                onLongPress = { if (current?.playing == true) { before = current?.rate ?: 1f; fast = true; shown = false; haptics.performHapticFeedback(HapticFeedbackType.LongPress); watch.rate(2f) } },
                onDoubleTap = { val s = side(it.x); if (s == 0) shown = !shown else skipBy(if (skipped != 0) 2 * s else s) },
                onTap = { val s = side(it.x); if (skipped != 0 && s != 0) skipBy(s) else { shown = !shown; touched++ } },
            )
        },
    ) {
        AnimatedVisibility(over, Modifier.fillMaxSize(), enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize().background(Color(0x80000000))) {
                val edge = if (state.full) 12.dp else 0.dp
                if (seeking == null) {
                    Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(horizontal = edge), verticalAlignment = Alignment.CenterVertically) {
                        Tool(Icons.Rounded.KeyboardArrowDown, "Minimise", size = 30.dp) { if (state.full) state.full = false else state.shrink() }
                        if (state.full) Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                            Text(deck.queue?.item?.title ?: now?.title.orEmpty(), color = Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            Text(deck.queue?.item?.by.orEmpty(), color = Color(0xFFCCCCCC), style = MaterialTheme.typography.bodySmall, maxLines = 1)
                        } else Spacer(Modifier.weight(1f))
                        AutoplaySwitch(deck.autoplay) { deck.autoplay = it; touched++ }
                        if (now?.captions?.isNotEmpty() == true) {
                            var on by remember { mutableStateOf<String?>(null) }
                            Tool(if (on != null) Icons.Rounded.ClosedCaption else Icons.Outlined.ClosedCaption, if (on != null) "Captions on" else "Captions off") {
                                on = if (on != null) null else (now.captions.firstOrNull { it.first.startsWith(java.util.Locale.getDefault().language) } ?: now.captions.first()).first
                                watch.captions(on)
                                touched++
                            }
                        }
                        Tool(Icons.Outlined.Settings, "Settings", onClick = onMenu)
                    }
                    Row(Modifier.align(Alignment.Center), Arrangement.spacedBy(if (state.full) 56.dp else 36.dp), Alignment.CenterVertically) {
                        Round(Icons.Rounded.SkipPrevious, "Previous", 44.dp, (deck.queue?.at ?: 0) > 0) { touched++; watch.previous() }
                        Box(Modifier.size(60.dp), Alignment.Center) {
                            if (now?.waiting == true || now == null) CircularProgressIndicator(Modifier.size(48.dp), Color.White, strokeWidth = 3.dp)
                            else Round(if (ended) Icons.Rounded.Replay else if (now.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (ended) "Play again" else if (now.playing) "Pause" else "Play", 60.dp) {
                                touched++
                                if (ended) { watch.seek(0); watch.play() } else watch.toggle()
                            }
                        }
                        Round(Icons.Rounded.SkipNext, "Next", 44.dp, deck.upNext != null) { touched++; watch.next() }
                    }
                }
                Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = edge + 12.dp, end = edge + 4.dp, bottom = if (state.full) 34.dp else 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (now?.live == true) Text("● LIVE", Modifier.clip(CircleShape).background(Shade).padding(horizontal = 10.dp, vertical = 5.dp), Color.White, style = MaterialTheme.typography.labelMedium)
                    else if (now != null && now.durationMs > 0) Text(
                        clock(seeking?.let { (it * now.durationMs).toLong() } ?: now.positionMs) + " / " + clock(now.durationMs),
                        Modifier.clip(CircleShape).background(Shade).padding(horizontal = 10.dp, vertical = 5.dp), Color.White, style = MaterialTheme.typography.labelMedium,
                    )
                    Spacer(Modifier.weight(1f))
                    if (seeking == null) Round(if (state.full) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen, if (state.full) "Leave full screen" else "Full screen", 34.dp) { state.full = !state.full }
                }
            }
        }
        if (next != null) Row(Modifier.fillMaxSize().background(Color(0xE6000000)).padding(16.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Still(next, Modifier.weight(0.45f), 8.dp)
            Column(Modifier.weight(0.55f), Arrangement.spacedBy(8.dp)) {
                Text("Up next in ${deck.countdown}", color = Color(0xFFCCCCCC), style = MaterialTheme.typography.bodySmall)
                Text(next.title, color = Color.White, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Close" to deck::cancelNext, "Play now" to { deck.skip(1) }).forEachIndexed { i, (label, act) ->
                        Box(Modifier.height(36.dp).clip(CircleShape).background(if (i == 1) Color.White else Color(0x33FFFFFF)).clickable(role = Role.Button) { act() }.padding(horizontal = 14.dp), Alignment.Center) { Text(label, color = if (i == 1) Color.Black else Color.White, style = MaterialTheme.typography.labelLarge) }
                    }
                }
            }
        }
        if (!over && next == null && (now == null || now.waiting)) CircularProgressIndicator(Modifier.align(Alignment.Center).size(48.dp), Color.White, strokeWidth = 3.dp)
        if (now?.error?.isNotEmpty() == true) Text(now.error, Modifier.fillMaxSize().background(Color.Black).padding(horizontal = 32.dp, vertical = 56.dp), Color.White, style = MaterialTheme.typography.bodyMedium)
        if (skipped != 0) Skipped(skipped, Modifier.align(if (skipped < 0) Alignment.CenterStart else Alignment.CenterEnd))
        if (fast) Row(Modifier.align(Alignment.TopCenter).padding(top = 14.dp).clip(CircleShape).background(Color(0x99000000)).padding(horizontal = 14.dp, vertical = 6.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
            Text("2x", color = Color.White, style = MaterialTheme.typography.labelLarge)
            Icon(Icons.Rounded.FastForward, null, Modifier.size(18.dp), Color.White)
        }
        // Without the buttons, only a thin line, and in full screen nothing.
        if (now != null && now.durationMs > 0 && (over || !state.full)) SeekBar(
            now.positionMs.toFloat() / now.durationMs, now.bufferedMs.toFloat() / now.durationMs, over, seeking, { seeking = it }, now.durationMs,
            { watch.seek((it * now.durationMs).toLong()); touched++ },
            Modifier.align(Alignment.BottomCenter).padding(horizontal = if (state.full) 20.dp else 0.dp).padding(bottom = if (state.full) 12.dp else 0.dp),
        )
    }
}

@Composable
private fun Tool(icon: ImageVector, label: String, size: Dp = 24.dp, onClick: () -> Unit) = Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick), Alignment.Center) { Icon(icon, label, Modifier.size(size), Color.White) }

@Composable
private fun Round(icon: ImageVector, label: String, size: Dp, enabled: Boolean = true, onClick: () -> Unit) = Box(
    Modifier.size(maxOf(size, 48.dp)).clip(CircleShape).clickable(enabled, role = Role.Button, onClick = onClick), Alignment.Center,
) { Box(Modifier.size(size).background(Shade, CircleShape), Alignment.Center) { Icon(icon, label, Modifier.size(size * 0.62f), Color.White.copy(alpha = if (enabled) 1f else 0.35f)) } }

/** YouTube's own small switch with a play or pause sign on its knob. */
@Composable
private fun AutoplaySwitch(on: Boolean, onChange: (Boolean) -> Unit) = Box(
    Modifier.size(56.dp, 48.dp).clip(CircleShape).clickable(role = Role.Switch) { onChange(!on) }.semantics { contentDescription = "Autoplay"; stateDescription = if (on) "On" else "Off" }, Alignment.Center,
) {
    Box(Modifier.size(34.dp, 14.dp).background(Color(0x99FFFFFF), CircleShape))
    Box(Modifier.offset(x = if (on) 9.dp else (-9).dp).size(20.dp).background(if (on) Color.White else Color(0xFF606060), CircleShape), Alignment.Center) {
        Icon(if (on) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, null, Modifier.size(14.dp), if (on) Color.Black else Color.White)
    }
}

/** The half-round flash that counts the seconds. */
@Composable
private fun Skipped(seconds: Int, modifier: Modifier) {
    val back = seconds < 0
    Box(
        modifier.fillMaxHeight().width(150.dp).clip(GenericShape { s, _ ->
            val r = Size(s.width * 2, s.height * 1.6f)
            addOval(androidx.compose.ui.geometry.Rect(Offset(if (back) -s.width else 0f, -s.height * 0.3f), r))
        }).background(Color(0x33FFFFFF)),
        Alignment.Center,
    ) { Text((if (back) "◀◀\n" else "▶▶\n") + "${kotlin.math.abs(seconds)} seconds", color = Color.White, textAlign = androidx.compose.ui.text.style.TextAlign.Center, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium) }
}

/** Reaches a little above and below the line, so that it's easy to catch. */
@Composable
fun SeekBar(
    position: Float, buffered: Float, active: Boolean, seeking: Float?, onSeeking: (Float?) -> Unit, durationMs: Long, onSeek: (Float) -> Unit, modifier: Modifier = Modifier, color: Color = Red,
    track: Color = Color(0x55FFFFFF),
) {
    val at = seeking ?: position.coerceIn(0f, 1f)
    val latest by rememberUpdatedState(at)
    val seek by rememberUpdatedState(onSeek)
    Box(modifier.fillMaxWidth().height(if (active) 28.dp else 3.dp).semantics {
        contentDescription = "Position"
        stateDescription = clock((at * durationMs).toLong())
        progressBarRangeInfo = ProgressBarRangeInfo(at, 0f..1f)
        setProgress { seek(it); true }
    }.then(if (!active) Modifier else Modifier.pointerInput(Unit) {
        var x = 0f
        detectHorizontalDragGestures({ x = latest * size.width; onSeeking(latest) }, { onSeeking(null); seek((x / size.width).coerceIn(0f, 1f)) }, { onSeeking(null) }) { c, dx -> c.consume(); x += dx; onSeeking((x / size.width).coerceIn(0f, 1f)) }
    }.pointerInput(Unit) { detectTapGestures { seek((it.x / size.width).coerceIn(0f, 1f)) } }), Alignment.BottomStart) {
        Canvas(Modifier.fillMaxSize()) {
            val thick = (if (seeking != null) 5.dp else 3.dp).toPx()
            val y = size.height - thick
            val round = CornerRadius(thick / 2)
            drawRoundRect(track, Offset(0f, y), Size(size.width, thick), round)
            drawRoundRect(track, Offset(0f, y), Size(size.width * buffered.coerceIn(0f, 1f), thick), round)
            drawRoundRect(color, Offset(0f, y), Size(size.width * at, thick), round)
            if (active) drawCircle(color, (if (seeking != null) 9.dp else 6.dp).toPx(), Offset((size.width * at).coerceIn(6.dp.toPx(), size.width - 6.dp.toPx()), y + thick / 2))
        }
    }
}
