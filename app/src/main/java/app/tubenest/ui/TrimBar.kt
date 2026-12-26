package app.tubenest.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.tubenest.core.formatDuration
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private enum class Handle { START, END }

private val INSET = 15.dp // room for half a handle at both ends
private val GRAB = 36.dp // a touch this close holds the handle at once
private val TOUCH = 56.dp

/**
 * Picks a part of [max] seconds. A handle is held from the moment it is touched, with no distance to overcome first, so
 * neither the sheet, the scrolling page nor the back gesture gets to the finger before it does.
 */
@Composable
fun TrimBar(start: Long, end: Long, max: Long, onStart: (Long) -> Unit, onEnd: (Long) -> Unit, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    val from by rememberUpdatedState(start)
    val to by rememberUpdatedState(end)
    val setStart by rememberUpdatedState(onStart)
    val setEnd by rememberUpdatedState(onEnd)
    var held by remember { mutableStateOf<Handle?>(null) }
    val startSize by animateDpAsState(if (held == Handle.START) 18.dp else 14.dp, label = "start handle")
    val endSize by animateDpAsState(if (held == Handle.END) 18.dp else 14.dp, label = "end handle")

    BoxWithConstraints(modifier.fillMaxWidth().height(TOUCH).systemGestureExclusion()) {
        val width = constraints.maxWidth.toFloat()
        Box(
            Modifier.fillMaxSize().pointerInput(max, width) {
                val inset = INSET.toPx()
                val perSec = (width - 2 * inset) / max
                fun x(sec: Long) = inset + sec * perSec
                fun move(h: Handle, at: Float) {
                    val sec = ((at - inset) / perSec).roundToLong()
                    if (h == Handle.START) sec.coerceIn(0, (to - 1).coerceAtLeast(0)).let { if (it != from) setStart(it) }
                    else sec.coerceIn((from + 1).coerceAtMost(max), max).let { if (it != to) setEnd(it) }
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val touch = down.position.x
                    val a = x(from)
                    val b = x(to)
                    val near = minOf(abs(touch - a), abs(touch - b)) <= GRAB.toPx()
                    // Further away it may be the start of a scroll, so wait for a sideways move.
                    if (near) down.consume() else awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() } ?: return@awaitEachGesture

                    // On top of each other neither is clearly meant: the first move decides, unless only one of them can move.
                    val unclear = near && b - a < 24.dp.toPx() && abs(abs(touch - a) - abs(touch - b)) < 8.dp.toPx()
                    var handle: Handle? = when {
                        unclear && a <= inset -> Handle.END
                        unclear && b >= width - inset -> Handle.START
                        unclear -> null
                        abs(touch - a) < abs(touch - b) -> Handle.START
                        else -> Handle.END
                    }
                    held = handle
                    fun position(h: Handle) = if (h == Handle.START) a else b
                    val follow = { change: PointerInputChange ->
                        val moved = change.position.x - touch
                        if (handle == null && moved != 0f) { handle = if (moved < 0) Handle.START else Handle.END; held = handle }
                        // Held off-centre it keeps that distance; from further away it comes to the finger.
                        handle?.let { move(it, if (near) position(it) + moved else change.position.x) }
                        change.consume()
                    }
                    try { followFinger(down.id, follow) } finally { held = null }
                }
            }.drawBehind {
                val inset = INSET.toPx()
                val y = size.height / 2
                val a = inset + (size.width - 2 * inset) * start / max
                val b = inset + (size.width - 2 * inset) * end / max
                val thick = 10.dp.toPx()
                drawRoundRect(c.surfaceContainerHighest, Offset(inset - thick / 2, y - thick / 2), Size(size.width - 2 * inset + thick, thick), CornerRadius(thick / 2))
                drawRect(c.primary, Offset(a, y - thick / 2), Size(b - a, thick))
                listOf(Triple(a, startSize, Handle.START), Triple(b, endSize, Handle.END)).forEach { (x, r, h) ->
                    if (held == h) drawCircle(c.primary, 26.dp.toPx(), Offset(x, y), alpha = 0.18f)
                    drawCircle(c.background, r.toPx() + 2.dp.toPx(), Offset(x, y)) // keeps two close handles apart
                    drawCircle(c.primary, r.toPx(), Offset(x, y))
                    drawCircle(c.onPrimary, 4.dp.toPx(), Offset(x, y))
                }
            },
        ) {
            Spot("Start of the part", start, max, width) { onStart(it.coerceIn(0, (end - 1).coerceAtLeast(0))) }
            Spot("End of the part", end, max, width) { onEnd(it.coerceIn((start + 1).coerceAtMost(max), max)) }
        }
    }
}

/** Follows any direction, not only sideways, until the finger is lifted. */
private suspend fun AwaitPointerEventScope.followFinger(id: PointerId, onMove: (PointerInputChange) -> Unit) {
    while (true) {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == id } ?: return
        if (!change.pressed) { change.consume(); return }
        onMove(change)
    }
}

/** What a screen reader finds in the place of a handle. */
@Composable
private fun Spot(name: String, sec: Long, max: Long, width: Float, onSet: (Long) -> Unit) = Box(
    Modifier.offset { IntOffset((INSET.toPx() + (width - 2 * INSET.toPx()) * sec / max - TOUCH.toPx() / 2).roundToInt(), 0) }.size(TOUCH).semantics {
        contentDescription = name
        stateDescription = formatDuration(sec)
        progressBarRangeInfo = ProgressBarRangeInfo(sec.toFloat(), 0f..max.toFloat())
        setProgress { onSet(it.roundToLong()); true }
    },
)
