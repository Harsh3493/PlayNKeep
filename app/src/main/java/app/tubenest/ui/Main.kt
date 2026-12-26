package app.tubenest.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.zIndex
import app.tubenest.data.AppSettings
import app.tubenest.playback.PlayerState
import app.tubenest.watch.Watch

/** The app's own pages, with YouTube over or under them. */
@Composable
fun Main(watch: Watch, s: AppSettings, player: PlayerState, onLink: (String) -> Unit) {
    val site = watch.open
    var place by rememberSaveable { mutableStateOf(Place()) }
    LaunchedEffect(s.hideShorts) { watch.hideShorts = s.hideShorts }
    Box(Modifier.fillMaxSize()) {
        // Untouched while YouTube is over it, so everything is where it was afterwards.
        Box(Modifier.zIndex(1f).fillMaxSize().then(if (site == null) Modifier.wash().pointerInput(Unit) {} else Modifier.alpha(0f).clearAndSetSemantics {})) {
            Shell(s, player, place, { place = it }, onLink)
        }
        // Under the pages when it isn't open, because a video that is taken off the screen stalls.
        WatchPage(watch, { place = Place(Screen.LIBRARY) }, Modifier.zIndex(if (site == null) 0f else 2f))
        Box(Modifier.zIndex(3f)) { DownloadButton(watch, s.floatingDownload, roomBelow(site, LocalWindowShape.current.rail), onLink) }
    }
}
