package app.tubenest.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tubenest.App
import app.tubenest.core.Site
import app.tubenest.data.AppSettings
import app.tubenest.playback.PlayerState
import app.tubenest.tube.What
import app.tubenest.ui.player.rememberFrameState
import app.tubenest.watch.Watch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** The app's own pages, with YouTube over or under them. */
@Composable
fun Main(watch: Watch, s: AppSettings, player: PlayerState, onLink: (String) -> Unit) {
    val site = watch.open
    var place by rememberSaveable { mutableStateOf(Place()) }
    val activity = LocalActivity.current
    val plays by remember { watch.playing.map { it != null }.distinctUntilChanged() }.collectAsStateWithLifecycle(false)
    // Before Android 12, Back on Home ends the screen. A page without a window stops playing, so the app only goes to the background.
    // Comes before the pages, whose own Back goes first.
    BackHandler(plays) { activity?.moveTaskToBack(true) }
    val app = App.of(LocalContext.current)
    val frame = rememberFrameState()
    Box(Modifier.fillMaxSize()) {
        // Untouched while YouTube is over it, so everything is where it was afterwards.
        Box(Modifier.zIndex(1f).fillMaxSize().then(if (site == null) Modifier.wash().pointerInput(Unit) {} else Modifier.alpha(0f).clearAndSetSemantics {})) {
            Shell(s, player, place, { place = it }, onLink)
        }
        // Under the pages when it isn't open, because a video that is taken off the screen stalls.
        WatchLayer(watch, app.tube, app.deck, app.mine, app.suggest, s, frame, onLink, { place = Place(Screen.LIBRARY) }, Modifier.zIndex(if (site == null) 0f else 2f))
        // Out of the way while the player changes its size, and back at its new place.
        val moving by remember { derivedStateOf { watch.open != null && frame.moving } }
        val above = if (site != null && !frame.small && app.deck.queue?.site == Site.MUSIC) onCover() else roomBelow(site, LocalWindowShape.current.rail, app.deck.queue?.site?.takeIf { frame.small })
        var kept by remember { mutableStateOf(above) }
        LaunchedEffect(moving, above) { if (!moving) kept = above }
        Box(Modifier.zIndex(3f)) { DownloadButton(watch, s.floatingDownload, moving || frame.full || !frame.small && frame.covered || site != null && app.deck.queue?.item?.what == What.SHORT, if (moving) kept else above, onLink) }
    }
}
