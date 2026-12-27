package app.tubenest.ui.player

import kotlinx.coroutines.Job
import androidx.compose.ui.geometry.Offset
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Where the player is between large (0) and small (1), and whether it has the whole screen. */
@Stable
class FrameState(private val scope: CoroutineScope) {
    private val shrink = Animatable(1f)
    /** How far the small player has been pushed aside, in pixels. */
    private val aside = Animatable(Offset.Zero, Offset.VectorConverter)
    /** The corner the small player rests in. */
    var right by mutableStateOf(true)
        private set
    var lower by mutableStateOf(true)
        private set
    var full by mutableStateOf(false)
    /** The queue or the lyrics are over it. */
    var covered by mutableStateOf(false)
    /** Going to be, or already is, small. */
    var small by mutableStateOf(true)
        private set

    /** Only read while drawing, so that nothing is laid out again while it moves. */
    val progress get() = shrink.value
    val push get() = aside.value
    /** A finger is on it, also where it can't go any further. */
    private var held by mutableStateOf(false)
    /** Neither of the two, or on its way. */
    val moving get() = held || shrink.isRunning || shrink.value > 0f && shrink.value < 1f || aside.value != Offset.Zero

    fun open() = settle(false)
    /** At once, for another video or song than the one that was seen. */
    fun rest() { full = false; small = true; held = false; scope.launch { shrink.snapTo(1f); aside.snapTo(Offset.Zero) } }
    fun shrink() { full = false; settle(true) }

    private fun settle(toSmall: Boolean, velocity: Float = 0f) {
        small = toSmall
        scope.launch { aside.snapTo(Offset.Zero) }
        scope.launch {
            shrink.animateTo(if (toSmall) 1f else 0f, spring(Spring.DampingRatioNoBouncy, 420f), velocity)
            // The next time it starts at the lower right again.
            if (!toSmall) { right = true; lower = true }
        }
    }

    /** [by] in parts of the whole way. */
    fun drag(by: Float) { held = true; scope.launch { shrink.snapTo((shrink.value + by).coerceIn(0f, 1f)) } }
    fun release(velocity: Float) { held = false; settle(if (abs(velocity) > 1.2f) velocity > 0 else shrink.value > if (small) 0.75f else 0.25f, velocity) }

    fun pushBy(by: Offset) { held = true; scope.launch { aside.snapTo(aside.value + by) } }

    /** To the corner it was thrown at, or away over the edge it rests at. */
    fun releasePush(v: Offset, spots: Spots, onAway: () -> Unit) {
        held = false
        scope.launch {
            val from = spots.small(this@FrameState)
            val at = from.translate(aside.value)
            val out = at.center.x > spots.large.right || at.center.x < spots.large.left
            if (out || abs(v.x) > 1500 && abs(v.x) > 2 * abs(v.y) && v.x > 0 == right) {
                aside.animateTo(Offset(if (at.center.x > spots.large.center.x) from.width * 1.6f else -from.width * 1.6f, aside.value.y), spring(stiffness = Spring.StiffnessMediumLow), v)
                onAway()
                aside.snapTo(Offset.Zero)
                return@launch
            }
            // Down over the lower edge, from one of the lower corners.
            if (lower && (aside.value.y > from.height / 2 || v.y > 1000 && v.y > 2 * abs(v.x))) {
                aside.animateTo(Offset(aside.value.x, from.height * 2.6f), spring(stiffness = Spring.StiffnessMediumLow), v)
                onAway()
                aside.snapTo(Offset.Zero)
                return@launch
            }
            val aim = at.center + v * 0.12f
            right = aim.x > spots.large.center.x
            lower = aim.y > spots.middle
            aside.snapTo(at.topLeft - spots.small(this@FrameState).topLeft)
            aside.animateTo(Offset.Zero, spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow), v)
        }
    }
}

@Composable
fun rememberFrameState(): FrameState { val scope = rememberCoroutineScope(); return remember { FrameState(scope) } }

/** The places of the picture, in pixels. The [small] one is at the lower right of the [area] it can be moved in, if it can. */
data class Spots(val large: Rect, val small: Rect, val area: Rect? = null) {
    val way get() = (small.top - large.top).coerceAtLeast(1f)
    val middle get() = area?.center?.y ?: small.center.y
    /** Where it is drawn now. */
    fun at(state: FrameState) = small(state).let { s -> val p = state.progress; Rect(Offset(lerp(large.left, s.left, p), lerp(large.top, s.top, p)) + state.push, Size(lerp(large.width, s.width, p), lerp(large.height, s.height, p))) }
    fun small(state: FrameState) = if (area == null) small else Rect(Offset(if (state.right) small.left else area.left, if (state.lower) small.top else area.top), small.size)
}

/**
 * The picture and what lies on it. It is always laid out at its large size and only drawn smaller, so the web page behind it
 * never notices. A [bare] one is the page itself, for the few times it needs an answer from the person. [controls] are for the large one, [mini] for the small one.
 */
@Composable
fun BoxScope.PlayerFrame(state: FrameState, spots: Spots, onAway: () -> Unit, modifier: Modifier = Modifier, drags: Boolean = true, bare: Boolean = false, picture: @Composable () -> Unit, controls: @Composable () -> Unit, mini: @Composable () -> Unit) {
    val density = LocalDensity.current
    val floating = app.tubenest.ui.LocalFloating.current
    val corner = with(density) { 12.dp.toPx() }
    val upNow by androidx.compose.runtime.rememberUpdatedState(spots)
    fun size(r: Rect) = with(density) { Modifier.size(r.width.toDp(), r.height.toDp()) }
    var up by remember { mutableStateOf(0f) }
    val scope = rememberCoroutineScope()
    var settling by remember { mutableStateOf<Job?>(null) }

    Box(
        modifier.then(size(spots.large)).graphicsLayer {
            val p = if (bare) 0f else state.progress
            val small = spots.small(state)
            // Grows under the finger on the way to full screen, its lower edge staying where it is.
            val grow = if (p == 0f && !state.full && up < 0) 1f + minOf(-up * 0.45f / spots.large.height, 0.3f) else 1f
            val s = lerp(1f, small.width / spots.large.width, p) * grow
            transformOrigin = TransformOrigin(0f, 0f)
            scaleX = s
            scaleY = s
            translationX = lerp(spots.large.left, small.left, p) + state.push.x - (grow - 1f) * spots.large.width / 2
            translationY = lerp(spots.large.top, small.top, p) + state.push.y - (grow - 1f) * spots.large.height
            if (p > 0f && !floating.on) { clip = true; shape = RoundedCornerShape(corner * p / s) }
        },
    ) {
        picture()
        // Over the web page, which therefore never gets a touch.
        if (!bare) Box(
            size(spots.large).draggable(
                rememberDraggableState { dy ->
                    if (state.full) up += dy
                    else if (state.progress == 0f && (dy < 0 || up < 0)) up += dy
                    else state.drag(dy / upNow.way)
                },
                Orientation.Vertical, enabled = drags && !state.small,
                onDragStarted = { settling?.cancel(); up = 0f },
                onDragStopped = { v ->
                    val far = with(density) { 56.dp.toPx() }
                    when {
                        state.full -> if (up > far || v > 1200) state.full = false
                        up < -far || up < 0 && v < -1200 -> { state.full = true; state.release(0f) }
                        else -> state.release(v / upNow.way)
                    }
                    if (state.full || up > 0) up = 0f else settling = scope.launch { animate(up, 0f) { value, _ -> up = value } }
                },
            ),
        ) { if (!state.small && !floating.on) controls() }
    }
    // Its buttons keep their size, so they aren't drawn as part of the picture.
    if (state.small && !bare && !floating.on) Box(
        modifier.then(size(spots.small)).graphicsLayer {
            val small = spots.small(state)
            translationX = small.left + state.push.x
            translationY = lerp(spots.large.top, small.top, state.progress) + state.push.y
            alpha = ((state.progress - 0.8f) * 5f).coerceIn(0f, 1f)
        }.pointerInput(Unit) {
            val speed = VelocityTracker()
            // Its own place moves along, so only the way counts.
            var way = Offset.Zero
            detectDragGestures(
                onDragStart = { speed.resetTracking(); way = Offset.Zero },
                onDragEnd = { val v = speed.calculateVelocity(); state.releasePush(Offset(v.x, v.y), upNow, onAway) },
                onDragCancel = { state.releasePush(Offset.Zero, upNow, onAway) },
            ) { change, by ->
                change.consume()
                way += by
                speed.addPosition(change.uptimeMillis, way)
                state.pushBy(by)
            }
        },
    ) { mini() }
}
