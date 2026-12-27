package app.tubenest.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import app.tubenest.data.StartAt
import app.tubenest.playback.PlayerState
import app.tubenest.ui.player.rememberFrameState
import app.tubenest.watch.Watch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** The app's own pages, with YouTube over or under them. */
@Composable
fun Main(watch: Watch, s: AppSettings, player: PlayerState, onLeave: () -> Unit = {}, toUpdate: Boolean = false, onUpdateSeen: () -> Unit = {}, onLink: (String) -> Unit) {
    val site = watch.open
    var place by rememberSaveable { mutableStateOf(Place()) }
    val activity = LocalActivity.current
    val plays by remember { watch.playing.map { it != null }.distinctUntilChanged() }.collectAsStateWithLifecycle(false)
    // Before Android 12, Back on Home ends the screen. A page without a window stops playing, so the app only goes to the background.
    // Comes before the pages, whose own Back goes first.
    // The page chosen to come first is there again the next time.
    BackHandler(plays || s.startAt != StartAt.TUBENEST) { onLeave(); activity?.moveTaskToBack(true) }
    val app = App.of(LocalContext.current)
    val frame = rememberFrameState()
    // From the notification: Home has the card, also when "Later" was tapped before.
    LaunchedEffect(toUpdate) { if (toUpdate) { app.settings.setUpdateLater(0); place = Place(); watch.close(); onUpdateSeen() } }
    Box(Modifier.fillMaxSize()) {
        // Untouched while YouTube is over it, so everything is where it was afterwards.
        Box(Modifier.zIndex(1f).fillMaxSize().then(if (site == null) Modifier.wash().pointerInput(Unit) {} else Modifier.alpha(0f).clearAndSetSemantics {})) {
            Shell(s, player, place, { place = it }, onLink)
        }
        // Under the pages when it isn't open, because a video that is taken off the screen stalls.
        WatchLayer(watch, app.tube, app.deck, app.mine, app.suggest, s, frame, onLink, { place = Place(Screen.LIBRARY) }, { place = Place() }, Modifier.zIndex(if (site == null) 0f else 2f))
        // Only where there is no other way to download what plays: beside the small song, and on the app's own pages.
        val moving by remember { derivedStateOf { watch.open != null && frame.moving } }
        val now by remember { watch.playing.map { it?.site }.distinctUntilChanged() }.collectAsStateWithLifecycle(null)
        val song = (app.deck.queue?.site ?: now) == Site.MUSIC
        Box(Modifier.zIndex(3f)) { DownloadButton(watch, if (song) s.floatingDownload else s.floatingVideo, site != null && (moving || !song || !frame.small), roomBelow(site, LocalWindowShape.current.rail, if (site == Site.MUSIC) s.glassMusic else s.glassVideo), onLink) }
    }
}
