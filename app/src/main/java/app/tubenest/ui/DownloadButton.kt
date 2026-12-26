package app.tubenest.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tubenest.core.Site
import app.tubenest.watch.Watch
import kotlin.math.roundToInt

/**
 * Floats over everything while a page plays something, and downloads just that. Held for a moment, it can be moved anywhere.
 * [above] is what it keeps free at the bottom until then.
 */
@Composable
fun DownloadButton(watch: Watch, on: Boolean, hidden: Boolean, above: Dp, onDownload: (String) -> Unit) {
    val playing by watch.playing.collectAsStateWithLifecycle()
    var x by rememberSaveable { mutableFloatStateOf(1f) } // 0 to 1 across the free space, so it survives turning the screen
    var y by rememberSaveable { mutableFloatStateOf(-1f) } // below 0: not moved yet
    var link by remember { mutableStateOf<String?>(null) }
    var held by remember { mutableStateOf(false) }
    val size by animateFloatAsState(if (held) 1.1f else 1f, label = "held")
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(playing?.link) { playing?.let { link = it.link } }
    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(16.dp)) {
        var own by remember { mutableStateOf(IntSize.Zero) }
        val free = IntSize((constraints.maxWidth - own.width).coerceAtLeast(1), (constraints.maxHeight - own.height).coerceAtLeast(1))
        val rest = with(androidx.compose.ui.platform.LocalDensity.current) { if (above == Dp.Infinity) 0f else (1f - above.toPx() / free.height).coerceIn(0f, 1f) }
        val at = if (y < 0) rest else y
        AnimatedVisibility(
            on && playing != null && !hidden, Modifier.offset { IntOffset((x * free.width).roundToInt(), (at * free.height).roundToInt()) }.onSizeChanged { own = it },
            enter = fadeIn(), exit = fadeOut(),
        ) {
            PrimaryButton(
                "Download", { if (!held) (watch.playing.value?.link ?: link)?.let(onDownload) },
                Modifier.testTag("downloadPlaying").graphicsLayer { scaleX = size; scaleY = size }.pointerInput(free, rest) {
                    detectDragGesturesAfterLongPress({ held = true; haptics.performHapticFeedback(HapticFeedbackType.LongPress) }, { held = false }, { held = false }) { change, by ->
                        change.consume()
                        x = (x + by.x / free.width).coerceIn(0f, 1f)
                        y = ((if (y < 0) rest else y) + by.y / free.height).coerceIn(0f, 1f)
                    }
                },
                Icons.Rounded.Download,
            )
        }
    }
}

/**
 * How much the floating button leaves free at the bottom until it is moved: the bar and the [mini] player.
 * On the app's own pages it rests at the top, away from the buttons of running downloads.
 */
fun roomBelow(site: Site?, rail: Boolean, mini: Site?): Dp = when {
    site != null -> (if (site == Site.MUSIC) 64.dp else 48.dp) + when (mini) { null -> 0.dp; Site.MUSIC -> 68.dp; Site.YOUTUBE -> 124.dp }
    rail -> 84.dp
    else -> Dp.Infinity
}

/** On the lower corner of the song's cover, where it covers no button. */
@Composable
fun onCover(): Dp {
    val shape = LocalWindowShape.current
    val bars = WindowInsets.safeDrawing.asPaddingValues()
    val side = coverSide(shape.width, shape.height)
    return (shape.height - bars.calculateBottomPadding() - bars.calculateTopPadding() - COVER_TOP - side - 4.dp).coerceAtLeast(0.dp)
}

val COVER_TOP = 64.dp
/** As wide as YouTube Music has it, but smaller on short screens, where the buttons need the room. */
fun coverSide(width: Dp, height: Dp): Dp = minOf(width - 56.dp, height - 484.dp, 528.dp).coerceAtLeast(120.dp)
