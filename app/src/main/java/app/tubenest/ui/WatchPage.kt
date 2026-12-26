package app.tubenest.ui

import android.content.pm.ActivityInfo
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tubenest.core.Site
import app.tubenest.watch.Watch
import app.tubenest.watch.WatchBox
import kotlin.math.roundToInt

/** YouTube or YouTube Music with a slim bar above it. Stays in place, under the app's own pages, while it isn't open. */
@Composable
fun WatchPage(watch: Watch, onDownloads: () -> Unit, modifier: Modifier = Modifier) {
    val site = watch.open
    val c = MaterialTheme.colorScheme
    BackHandler(site != null) { if (!watch.back()) watch.close() }
    Box(modifier.fillMaxSize().background(c.background)) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            val page = watch.pages[site]
            Row(
                Modifier.fillMaxWidth().height(52.dp).drawBehind {
                    val f = (page?.progress ?: 100) / 100f
                    if (f < 1f) drawRect(c.primary, topLeft = androidx.compose.ui.geometry.Offset(0f, size.height - 2.dp.toPx()), size = Size(size.width * f, 2.dp.toPx()))
                }.padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RoundIconButton(Icons.Rounded.Close, "Back to TubeNest", watch::close, filled = false)
                Text(site?.label.orEmpty(), Modifier.weight(1f).padding(horizontal = 8.dp), style = MaterialTheme.typography.titleMedium)
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                AndroidView(watch::attach, Modifier.fillMaxSize(), onRelease = watch::detach)
                val problem = when {
                    site == null -> null
                    watch.trouble == Watch.Trouble.NO_WEBVIEW -> "This device has no Android System WebView, which shows web pages in apps. Install it from the Play Store, then try again."
                    watch.trouble == Watch.Trouble.OLD_WEBVIEW -> "Update Android System WebView in the Play Store, then try again. This version can't keep the ads out."
                    page?.failed == true -> "${site.label} can't be reached. Check the internet connection. Your downloads still play."
                    else -> null
                }
                if (problem != null) Problem(problem, { if (page != null) watch.retry(page) else site?.let(watch::show) }, { watch.close(); onDownloads() })
            }
        }
        FullScreen(watch)
    }
}

@Composable
private fun Problem(text: String, onRetry: () -> Unit, onDownloads: () -> Unit) = Column(
    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(32.dp),
    Arrangement.spacedBy(16.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
) {
    Text(text, Modifier.widthIn(max = 420.dp), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
    PrimaryButton("Try again", onRetry, icon = Icons.Rounded.Refresh)
    QuietButton("Go to Downloads", onDownloads)
}

/** The video on the whole screen, turned to its own shape. */
@Composable
private fun FullScreen(watch: Watch) {
    val view = watch.fullScreen ?: return
    val activity = LocalActivity.current
    DisposableEffect(view) {
        val window = activity?.window
        val bars = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        val wide = watch.playing.value?.wide != false
        activity?.requestedOrientation = if (wide) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        bars?.hide(WindowInsetsCompat.Type.systemBars())
        view.keepScreenOn = true
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            bars?.show(WindowInsetsCompat.Type.systemBars())
        }
    }
    AndroidView(
        { context -> WatchBox(context) { watch.awake } },
        Modifier.fillMaxSize().background(Color.Black).testTag("fullScreen"),
        onRelease = { it.removeAllViews() },
    ) { box ->
        if (view.parent !== box) {
            (view.parent as? ViewGroup)?.removeView(view)
            box.removeAllViews()
            box.addView(view, FrameLayout.LayoutParams(-1, -1))
        }
    }
}

/**
 * Floats over everything while a page plays something, and downloads just that. Held for a moment, it can be moved anywhere.
 * [above] is what it keeps free at the bottom until then.
 */
@Composable
fun DownloadButton(watch: Watch, on: Boolean, above: Dp, onDownload: (String) -> Unit) {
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
            on && playing != null && watch.fullScreen == null, Modifier.offset { IntOffset((x * free.width).roundToInt(), (at * free.height).roundToInt()) }.onSizeChanged { own = it },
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
 * How much the floating button leaves free at the bottom until it is dragged: the site's own bar, or the title and controls of YouTube Music.
 * On the app's own pages it rests at the top, away from the buttons of running downloads.
 */
fun roomBelow(site: Site?, rail: Boolean): Dp = when {
    site == Site.YOUTUBE -> 72.dp
    site == Site.MUSIC -> 340.dp
    rail -> 84.dp
    else -> Dp.Infinity
}
