package app.tubenest.ui

import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.provider.Settings
import android.view.OrientationEventListener
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tubenest.core.Site
import app.tubenest.data.AppSettings
import app.tubenest.data.Mine
import app.tubenest.tube.Deck
import app.tubenest.tube.Item
import app.tubenest.tube.Suggest
import app.tubenest.tube.Tube
import app.tubenest.tube.What
import app.tubenest.ui.player.Controls
import app.tubenest.ui.player.FrameState
import app.tubenest.ui.player.PlayerChoices
import app.tubenest.ui.player.PlayerFrame
import app.tubenest.ui.player.PlayerMenu
import app.tubenest.ui.player.Spots
import app.tubenest.ui.tube.Actions
import app.tubenest.ui.tube.BAR
import app.tubenest.ui.tube.ItemMenu
import app.tubenest.ui.tube.Marks
import app.tubenest.ui.tube.Nav
import app.tubenest.ui.tube.Red
import app.tubenest.ui.tube.SaveSheet
import app.tubenest.ui.tube.TubeShell
import app.tubenest.ui.tube.TubeTheme
import app.tubenest.ui.tube.VideoPage
import app.tubenest.ui.tube.Where
import app.tubenest.watch.Watch

/** The two look-alikes and their player. Stays in place, under the app's own pages, while neither is open. */
@Composable
fun WatchLayer(watch: Watch, tube: Tube, deck: Deck, mine: Mine, suggest: Suggest, s: AppSettings, state: FrameState, onDownload: (String) -> Unit, onDownloads: () -> Unit, modifier: Modifier = Modifier) {
    val site = watch.open
    var last by remember { mutableStateOf(site) }
    if (site != null) last = site
    val nav = remember { Nav() }
    val choices = remember { PlayerChoices() }
    val context = LocalContext.current
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    var menu by remember { mutableStateOf(false) }
    var about by remember { mutableStateOf<Item?>(null) }
    var saving by remember { mutableStateOf<Item?>(null) }
    fun share(item: Item) = context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, item.link(Site.YOUTUBE)), null))
    val actions = remember {
        Actions(
            open = { item ->
                when (item.what) {
                    What.CHANNEL, What.ARTIST -> { state.shrink(); nav.go(Where.Channel(item)) }
                    What.PLAYLIST -> if (item.list != null) { deck.playList(Site.YOUTUBE, item.list, item.params, item.title); state.open() } else { state.shrink(); nav.go(Where.Playlist(item)) }
                    else -> { if (deck.queue?.item?.id != item.id) deck.play(Site.YOUTUBE, item); state.open() }
                }
            },
            channel = { v -> v.byId?.let { state.shrink(); nav.go(Where.Channel(Item(What.CHANNEL, it, v.by, byId = it, image = v.avatar))) } },
            menu = { about = it },
        )
    }

    TubeTheme(dark) {
        BoxWithConstraints(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            val density = LocalDensity.current
            val top = WindowInsets.statusBars.getTop(density).toFloat()
            val under = WindowInsets.navigationBars.getBottom(density).toFloat()
            val w = constraints.maxWidth.toFloat()
            val h = constraints.maxHeight.toFloat()
            val spots = with(density) {
                val wide = minOf(w, h * 0.55f * 16 / 9)
                val large = if (state.full) Rect(0f, 0f, w, h) else Rect(Offset((w - wide) / 2, top), Size(wide, wide * 9 / 16))
                Spots(large, Rect(Offset(w - (192 + 8).dp.toPx(), h - under - (BAR + 108.dp + 16.dp).toPx()), Size(192.dp.toPx(), 108.dp.toPx())))
            }
            val q = deck.queue
            val large = q != null && !state.small && site != null

            TubeShell(nav, tube, deck, mine, suggest, actions, !s.hideShorts, watch::close) { watch.close(); onDownloads() }
            BackHandler(large) { state.shrink() }
            BackHandler(state.full) { state.full = false }

            if (q != null) {
                // Slides down with the picture, and is below the screen while that is small.
                Box(Modifier.fillMaxSize().graphicsLayer { val p = state.progress; translationY = p * h; alpha = 1f - p * 0.6f }.background(if (dark) MaterialTheme.colorScheme.background else Color.Black).pointerInput(Unit) {}) {
                    val kept by mine.everything(Site.YOUTUBE).collectAsStateWithLifecycle()
                    VideoPage(
                        deck, tube, actions,
                        Marks(
                            kept.orEmpty().any { it.list == Mine.LIKES && it.id == q.item.id }, kept.orEmpty().any { it.list == Mine.SUBSCRIPTIONS && it.id == (deck.about?.channel?.id ?: q.item.byId) },
                            { mine.toggle(Mine.LIKES, Site.YOUTUBE, q.item) }, { mine.toggle(Mine.SUBSCRIPTIONS, Site.YOUTUBE, it) }, { saving = q.item }, { share(q.item) }, { onDownload(q.item.link(Site.YOUTUBE)) },
                        ),
                        with(density) { under.toDp() } + 16.dp, !s.hideShorts, Modifier.padding(top = with(density) { if (state.full) 0.dp else spots.large.bottom.toDp() }),
                    )
                }
                if (state.full) Box(Modifier.fillMaxSize().background(Color.Black))
            }
            PlayerFrame(
                state, spots, deck::close, Modifier.zIndex(if (q == null) -1f else 1f),
                picture = { AndroidView(watch::attach, Modifier.fillMaxSize().testTag("web"), onRelease = watch::detach) },
                controls = { val now by watch.playing.collectAsStateWithLifecycle(); if (q != null) Controls(watch, deck, state, now) { menu = true } },
                mini = { if (q != null) Mini(watch, deck, state) },
            )
            if (large) FullScreen(watch, state)
            Door(watch, onDownloads, Modifier.zIndex(2f))
            about?.let { i ->
                val page = (nav.now.where as? Where.Own)?.page?.takeIf { p -> state.small && mine.has(p.list, Site.YOUTUBE, i.id) }
                ItemMenu(i, Site.YOUTUBE, mine, page, { deck.add(Site.YOUTUBE, i, true) }, { saving = i }, { onDownload(i.link(Site.YOUTUBE)) }, { share(i) }) { about = null }
            }
            saving?.let { SaveSheet(it, Site.YOUTUBE, mine) { saving = null } }
            if (menu) { val now by watch.playing.collectAsStateWithLifecycle(); PlayerMenu(watch, deck, now, choices) { menu = false } }
        }
    }
    LaunchedEffect(deck.queue == null) { if (deck.queue == null) { state.full = false; state.shrink() } }
}

/** Its address, for sharing and downloading. */
fun Item.link(site: Site): String {
    val at = if (site == Site.MUSIC) "https://music.youtube.com" else "https://www.youtube.com"
    return when (what) {
        What.PLAYLIST, What.ALBUM -> "$at/playlist?list=${list ?: id}"
        What.CHANNEL, What.ARTIST -> "$at/channel/$id"
        else -> "$at/watch?v=$id"
    }
}

/** The floating small player: tap to enlarge, swipe it away to close. */
@Composable
private fun Mini(watch: Watch, deck: Deck, state: FrameState) {
    val now by watch.playing.collectAsStateWithLifecycle()
    Box(Modifier.fillMaxSize().testTag("miniPlayer").clickable(onClickLabel = "Open the player") { state.open() }) {
        Row(Modifier.fillMaxWidth()) {
            Small(if (now?.playing == true) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (now?.playing == true) "Pause" else "Play") { watch.toggle() }
            Box(Modifier.weight(1f))
            Small(Icons.Rounded.Close, "Close player") { deck.close() }
        }
        val at = now?.let { if (it.durationMs > 0) it.positionMs.toFloat() / it.durationMs else 0f } ?: 0f
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(at).height(2.dp).background(Red))
    }
}

@Composable
private fun Small(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) =
    Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick), Alignment.Center) { Box(Modifier.size(32.dp).background(Color(0x66000000), CircleShape), Alignment.Center) { Icon(icon, label, Modifier.size(22.dp), Color.White) } }

/** What the page behind needs from the person before it can work: a connection, a newer WebView, or Google's own questions. */
@Composable
private fun Door(watch: Watch, onDownloads: () -> Unit, modifier: Modifier) {
    val site = watch.open ?: return
    val page = watch.pages[site]
    val problem = when (watch.trouble) {
        Watch.Trouble.NO_WEBVIEW -> "This device has no Android System WebView, which YouTube needs inside apps. Install it from the Play Store, then try again."
        Watch.Trouble.OLD_WEBVIEW -> "Update Android System WebView in the Play Store, then try again. This version can't keep the ads out."
        null -> if (page?.failed == true) "${site.label} can't be reached. Check the internet connection. Your downloads still play." else null
    } ?: return
    BackHandler { watch.close() }
    Column(
        modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).pointerInput(Unit) {}.padding(32.dp), Arrangement.spacedBy(16.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
    ) {
        Text(problem, Modifier.widthIn(max = 420.dp), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        PrimaryButton("Try again", { if (page != null) watch.retry(page) else watch.show(site) }, icon = Icons.Rounded.Refresh)
        QuietButton("Go to Downloads", { watch.close(); onDownloads() })
    }
}

/** Turns the screen for a full-screen video, and makes the video full screen when the phone is turned. */
@Composable
private fun FullScreen(watch: Watch, state: FrameState) {
    val activity = LocalActivity.current ?: return
    val size = LocalWindowInfo.current.containerSize
    val phone = LocalWindowShape.current.let { minOf(it.width, it.height) < 600.dp }
    val sideways = size.width > size.height
    val wide = watch.playing.value?.wide != false
    if (phone) LaunchedEffect(sideways) { if (sideways) state.full = true else if (activity.requestedOrientation == ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED) state.full = false }
    DisposableEffect(state.full) {
        val bars = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        if (state.full) {
            bars.hide(WindowInsetsCompat.Type.systemBars())
            if (phone && wide) activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else if (phone && activity.requestedOrientation != ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED || phone && sideways) activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        val turned = turned(activity, state)
        onDispose { bars.show(WindowInsetsCompat.Type.systemBars()); turned.disable(); if (!state.full) watch.fill(false) }
    }
    DisposableEffect(Unit) {
        activity.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { activity.window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
    }
}

/** After a button turned the screen, it stays until the phone itself has been turned the same way and back, as in YouTube. */
private fun turned(activity: Activity, state: FrameState): OrientationEventListener {
    val full = state.full
    var agreed = false
    return object : OrientationEventListener(activity) {
        override fun onOrientationChanged(degrees: Int) {
            if (degrees == ORIENTATION_UNKNOWN || Settings.System.getInt(activity.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 0) return
            val upright = degrees !in 30..330 || degrees in 150..210
            val lying = degrees in 60..120 || degrees in 240..300
            if (full && lying || !full && upright) agreed = true
            if (!full && agreed) { activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED; disable() }
            if (full && agreed && upright) { state.full = false; disable() }
        }
    }.apply { enable() }
}
