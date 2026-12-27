package app.tubenest.ui

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker

/** How the current window should be arranged. Recomputed on rotate, fold and split screen. */
data class WindowShape(
    val width: Dp,
    val height: Dp,
    /** A vertical fold that splits the window, in window pixels. */
    val hinge: Rect?,
) {
    val rail = width >= 600.dp || (height < 480.dp && width > height)
    val twoPane = width >= 720.dp || hinge != null
    val short = height < 480.dp
    /** Room for a video with the next ones beside it, as YouTube has it on tablets. */
    val beside = width >= 840.dp && width > height

    /** How many entries of about [each] fit next to each other, beside the rail. */
    fun columns(each: Dp, most: Int, least: Int = 1): Int = ((if (rail) width - RAIL else width) / each).toInt().coerceIn(least, most)
}

/** The width of the bar at the side of the two look-alikes. */
val RAIL = 80.dp

val LocalWindowShape = compositionLocalOf { WindowShape(400.dp, 800.dp, null) }

@Composable
fun rememberHinge(): Rect? {
    val activity = LocalActivity.current ?: return null
    val hinge by produceState<Rect?>(null, activity) {
        WindowInfoTracker.getOrCreate(activity).windowLayoutInfo(activity).collect { info ->
            value = info.displayFeatures.filterIsInstance<FoldingFeature>()
                .firstOrNull { it.isSeparating && it.orientation == FoldingFeature.Orientation.VERTICAL }
                ?.bounds?.let { Rect(it.left.toFloat(), it.top.toFloat(), it.right.toFloat(), it.bottom.toFloat()) }
        }
    }
    return hinge
}

/** Two side-by-side panes that never put content across a hinge. */
@Composable
fun TwoPane(first: @Composable () -> Unit, second: @Composable () -> Unit, modifier: Modifier = Modifier) {
    val hinge = LocalWindowShape.current.hinge
    val density = LocalDensity.current
    var left by remember { mutableFloatStateOf(0f) }
    Row(modifier.fillMaxSize().onGloballyPositioned { left = it.positionInWindow().x }) {
        val firstWidth = hinge?.let { with(density) { (it.left - left).toDp() } }?.takeIf { it > 200.dp }
        Box(if (firstWidth != null) Modifier.width(firstWidth).fillMaxHeight() else Modifier.weight(1f).fillMaxHeight()) { first() }
        if (hinge != null) Spacer(Modifier.width(with(density) { hinge.width.toDp() }))
        Box(Modifier.weight(1f).fillMaxHeight()) { second() }
    }
}
