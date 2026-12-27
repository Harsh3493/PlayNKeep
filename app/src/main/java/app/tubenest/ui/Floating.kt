package app.tubenest.ui

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.pm.PackageManager
import android.os.Build
import android.util.Rational
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection

/** Android's small window over other apps (picture-in-picture), in which only the video is seen. */
@Stable
class Floating(private val activity: Activity? = null) {
    val offered = activity?.packageManager?.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE) == true
    /** Android said so. */
    var on by mutableStateOf(false)
    /** Also true in the moment before Android says so, when the window may already be small. */
    val now: Boolean get() { val said = on; return said || activity?.isInPictureInPictureMode == true }
    /** Where the video is in the app's window. */
    var place by mutableStateOf<(() -> Rect)?>(null)
    /** The app's window as it was before. */
    internal var size: Constraints? = null
    private var ready = false

    /** Makes leaving the app show what is [at], or nothing. Android 12 and newer do it by themselves, with an animation out of the app. */
    fun prepare(at: Rect?) {
        if (!offered || at == null && !ready) return
        ready = at != null
        runCatching { activity?.setPictureInPictureParams(params(at)) }
    }

    /** Before Android 12. */
    fun leave() { if (ready && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) runCatching { activity?.enterPictureInPictureMode(params(place?.invoke())) } }

    private fun params(at: Rect?) = PictureInPictureParams.Builder().apply {
        if (at != null) {
            setAspectRatio(if (at.width >= at.height) Rational(16, 9) else Rational(9, 16))
            setSourceRectHint(android.graphics.Rect(at.left.toInt(), at.top.toInt(), at.right.toInt(), at.bottom.toInt()))
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) { setAutoEnterEnabled(at != null); setSeamlessResizeEnabled(true) }
    }.build()
}

val LocalFloating = staticCompositionLocalOf { Floating() }

/** The largest part in the middle of [of] with this shape: the video without the black beside it. */
fun inside(of: Rect, aspect: Float): Rect {
    val size = if (of.width > of.height * aspect) Size(of.height * aspect, of.height) else Size(of.width, of.width / aspect)
    return Rect(of.center - androidx.compose.ui.geometry.Offset(size.width / 2, size.height / 2), size)
}

/**
 * In the small window everything stays laid out as it was and is only drawn so that the video fills it. YouTube's page would stall if
 * it got another size, and the lists would lose their places.
 */
fun Modifier.floats(f: Floating) = layout { content, now ->
    val before = f.size.takeIf { f.now } ?: now.also { f.size = it }
    val placed = content.measure(before)
    layout(now.maxWidth, now.maxHeight) {
        placed.placeWithLayer(0, 0) {
            val at = f.place?.invoke()
            if (f.now && at != null && !at.isEmpty) {
                val scale = maxOf(now.maxWidth / at.width, now.maxHeight / at.height)
                transformOrigin = TransformOrigin(0f, 0f)
                scaleX = scale
                scaleY = scale
                translationX = now.maxWidth / 2f - at.center.x * scale
                translationY = now.maxHeight / 2f - at.center.y * scale
            }
        }
    }
}

/** What Android's bars take away, as it was before the small window, which has none. */
private class Kept(private val of: WindowInsets, private val f: Floating) : WindowInsets {
    private val sides = IntArray(4)
    private fun side(i: Int, now: () -> Int) = if (f.now) sides[i] else now().also { sides[i] = it }
    override fun getLeft(density: Density, layoutDirection: LayoutDirection) = side(0) { of.getLeft(density, layoutDirection) }
    override fun getTop(density: Density) = side(1) { of.getTop(density) }
    override fun getRight(density: Density, layoutDirection: LayoutDirection) = side(2) { of.getRight(density, layoutDirection) }
    override fun getBottom(density: Density) = side(3) { of.getBottom(density) }
}

@Composable
fun WindowInsets.kept(): WindowInsets { val f = LocalFloating.current; return remember(f) { Kept(this, f) } }
