package app.tubenest.ui.player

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
    private val aside = Animatable(0f)
    var full by mutableStateOf(false)
    /** The queue or the lyrics are over it. */
    var covered by mutableStateOf(false)
    /** Going to be, or already is, small. */
    var small by mutableStateOf(true)
        private set

    /** Only read while drawing, so that nothing is laid out again while it moves. */
    val progress get() = shrink.value
    val push get() = aside.value
    /** Neither of the two, or on its way. */
    val moving get() = shrink.isRunning || shrink.value > 0f && shrink.value < 1f

    fun open() = settle(false)
    fun shrink() { full = false; settle(true) }

    private fun settle(toSmall: Boolean, velocity: Float = 0f) {
        small = toSmall
        scope.launch { aside.snapTo(0f) }
        scope.launch { shrink.animateTo(if (toSmall) 1f else 0f, spring(Spring.DampingRatioNoBouncy, 420f), velocity) }
    }

    /** [by] in parts of the whole way. */
    fun drag(by: Float) { scope.launch { shrink.snapTo((shrink.value + by).coerceIn(0f, 1f)) } }
    fun release(velocity: Float) = settle(if (abs(velocity) > 1.2f) velocity > 0 else shrink.value > if (small) 0.75f else 0.25f, velocity)

    fun pushBy(px: Float) { scope.launch { aside.snapTo(aside.value + px) } }
    fun releasePush(velocity: Float, width: Float, onAway: () -> Unit) {
        scope.launch {
            if (abs(aside.value) > width * 0.4f || abs(velocity) > 1500) {
                val to = if ((if (abs(velocity) > 1500) velocity else aside.value) > 0) width * 1.6f else -width * 2.6f
                aside.animateTo(to, spring(stiffness = Spring.StiffnessMediumLow), velocity)
                onAway()
                aside.snapTo(0f)
            } else aside.animateTo(0f)
        }
    }
}

@Composable
fun rememberFrameState(): FrameState { val scope = rememberCoroutineScope(); return remember { FrameState(scope) } }

/** The places of the picture, in pixels. */
data class Spots(val large: Rect, val small: Rect) {
    val way get() = (small.top - large.top).coerceAtLeast(1f)
}

/**
 * The picture and what lies on it. It is always laid out at its large size and only drawn smaller, so the web page behind it
 * never notices. A [bare] one is the page itself, for the few times it needs an answer from the person. [controls] are for the large one, [mini] for the small one.
 */
@Composable
fun BoxScope.PlayerFrame(state: FrameState, spots: Spots, onAway: () -> Unit, modifier: Modifier = Modifier, drags: Boolean = true, bare: Boolean = false, picture: @Composable () -> Unit, controls: @Composable () -> Unit, mini: @Composable () -> Unit) {
    val density = LocalDensity.current
    val corner = with(density) { 12.dp.toPx() }
    val upNow by androidx.compose.runtime.rememberUpdatedState(spots)
    fun size(r: Rect) = with(density) { Modifier.size(r.width.toDp(), r.height.toDp()) }
    var up by remember { mutableStateOf(0f) }

    Box(
        modifier.then(size(spots.large)).graphicsLayer {
            val p = if (bare) 0f else state.progress
            val s = lerp(1f, spots.small.width / spots.large.width, p)
            transformOrigin = TransformOrigin(0f, 0f)
            scaleX = s
            scaleY = s
            translationX = lerp(spots.large.left, spots.small.left, p) + state.push
            translationY = lerp(spots.large.top, spots.small.top, p)
            if (p > 0f) { clip = true; shape = RoundedCornerShape(corner * p / s) }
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
                onDragStarted = { up = 0f },
                onDragStopped = { v ->
                    val far = with(density) { 56.dp.toPx() }
                    when {
                        state.full -> if (up > far || v > 1200) state.full = false
                        up < -far || up < 0 && v < -1200 -> state.full = true
                        else -> state.release(v / upNow.way)
                    }
                    up = 0f
                },
            ),
        ) { if (!state.small) controls() }
    }
    // Its buttons keep their size, so they aren't drawn as part of the picture.
    if (state.small && !bare) Box(
        modifier.then(size(spots.small)).graphicsLayer {
            translationX = spots.small.left + state.push
            translationY = lerp(spots.large.top, spots.small.top, state.progress)
            alpha = ((state.progress - 0.8f) * 5f).coerceIn(0f, 1f)
        }.pointerInput(Unit) {
            val speed = VelocityTracker()
            var vertical: Boolean? = null
            var down = 0f
            detectDragGestures(
                onDragStart = { speed.resetTracking(); vertical = null; down = 0f },
                onDragEnd = {
                    val v = speed.calculateVelocity()
                    when {
                        vertical != true -> state.releasePush(v.x, size.width.toFloat(), onAway)
                        down > size.height * 0.4f -> onAway()
                        else -> state.release(v.y / upNow.way)
                    }
                },
                onDragCancel = { if (vertical == true) state.release(0f) else state.releasePush(0f, size.width.toFloat(), onAway) },
            ) { change, by ->
                change.consume()
                speed.addPosition(change.uptimeMillis, change.position)
                if (vertical == null) vertical = abs(by.y) > abs(by.x)
                if (vertical == true) { if (state.progress >= 1f && by.y > 0) down += by.y else state.drag(by.y / upNow.way) } else state.pushBy(by.x)
            }
        },
    ) { mini() }
}
