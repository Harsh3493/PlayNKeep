package app.tubenest

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.zIndex
import app.tubenest.data.AppSettings
import app.tubenest.playback.PlayerState
import app.tubenest.playback.play
import app.tubenest.ui.DownloadButton
import app.tubenest.ui.LocalWindowShape
import app.tubenest.ui.Place
import app.tubenest.ui.Screen
import app.tubenest.ui.WatchPage
import app.tubenest.ui.roomBelow
import app.tubenest.ui.wash
import app.tubenest.playback.rememberPlayerState
import app.tubenest.ui.Adaptive
import app.tubenest.ui.DownloadSheet
import app.tubenest.ui.Intro
import app.tubenest.ui.Shell
import app.tubenest.ui.TubeNestTheme
import app.tubenest.ui.useFastestRefreshRate
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    /** Set when a "finished" notification was tapped. */
    private var playId by mutableLongStateOf(-1)
    /** Set when the notification of what YouTube plays was tapped. */
    private var toWatch by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        var loading = true
        installSplashScreen().setKeepOnScreenCondition { loading }
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        useFastestRefreshRate()
        if (savedInstanceState == null) read(intent)
        val app = App.of(this)
        // Do the slow parts before the first video, but let the opening animation finish first.
        app.scope.launch { delay(1_500); runCatching { app.engine.warm() } }
        lifecycleScope.launch { delay(2_000); if (app.rules.refresh() == true) app.watch.rulesChanged() }

        setContent {
            val settings by app.settings.flow.collectAsStateWithLifecycle(null)
            val s = settings ?: return@setContent
            loading = false
            TubeNestTheme(s) {
                Adaptive {
                    AnimatedContent(s.introDone, transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.96f)) togetherWith fadeOut() }, label = "intro") { done ->
                        if (!done) Intro { app.scope.launch { app.settings.setIntroDone(true) } }
                        else {
                            val player = rememberPlayerState()
                            var link by rememberSaveable { mutableStateOf<String?>(null) }
                            Main(app, s, player) { link = it }
                            link?.let { text ->
                                DownloadSheet(text, s) { queued ->
                                    link = null
                                    if (queued > 0 && app.watch.open != null) Toast.makeText(this@MainActivity, if (queued == 1) "Downloading. Follow it in Downloads." else "Downloading $queued files. Follow them in Downloads.", Toast.LENGTH_SHORT).show()
                                }
                            }
                            LaunchedEffect(toWatch) { if (toWatch) { app.watch.playing.value?.let { app.watch.show(it.site) }; toWatch = false } }
                            LaunchedEffect(playId, player.controller) {
                                val c = player.controller
                                if (playId > 0 && c != null) {
                                    app.db.downloads().get(playId)?.takeIf { it.fileUri != null && !it.missing }?.let { play(this@MainActivity, c, it) }
                                    playId = -1
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    /** Files deleted in another app disappear here too, also while both are on screen. */
    private val filesChanged = object : ContentObserver(Handler(Looper.getMainLooper())) {
        private var check: Job? = null
        override fun onChange(selfChange: Boolean) {
            if (check?.isActive == true) return // changes come in bursts
            check = lifecycleScope.launch { delay(700); App.of(this@MainActivity).queue.refresh().join() }
        }
    }

    /** The app's own pages, with YouTube over or under them. */
    @Composable
    private fun Main(app: App, s: AppSettings, player: PlayerState, onLink: (String) -> Unit) {
        val watch = app.watch
        val site = watch.open
        val playing by watch.playing.collectAsStateWithLifecycle()
        var place by rememberSaveable { mutableStateOf(Place()) }
        val mini = playing != null || player.item != null && !player.isVideo
        LaunchedEffect(s.hideShorts) { watch.hideShorts = s.hideShorts }
        Box(Modifier.fillMaxSize()) {
            // Untouched while YouTube is over it, so everything is where it was afterwards.
            Box(Modifier.zIndex(1f).fillMaxSize().then(if (site == null) Modifier.wash().pointerInput(Unit) {} else Modifier.alpha(0f).clearAndSetSemantics {})) {
                Shell(s, player, place, { place = it }, onLink)
            }
            // Under the pages when it isn't open, because a video that is taken off the screen stalls.
            WatchPage(watch, { place = Place(Screen.LIBRARY) }, Modifier.zIndex(if (site == null) 0f else 2f))
            Box(Modifier.zIndex(3f)) { DownloadButton(watch, s.floatingDownload, roomBelow(site, LocalWindowShape.current.rail, mini), onLink) }
        }
    }

    override fun onStop() {
        contentResolver.unregisterContentObserver(filesChanged)
        super.onStop()
    }

    override fun onStart() {
        super.onStart()
        contentResolver.registerContentObserver(MediaStore.Files.getContentUri("external"), true, filesChanged)
        App.of(this).queue.onAppVisible()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        read(intent)
    }

    private fun read(intent: Intent) {
        playId = intent.getLongExtra(PLAY, -1)
        toWatch = intent.getBooleanExtra(WATCH, false)
    }

    companion object {
        const val PLAY = "play"
        const val WATCH = "watch"
    }
}
