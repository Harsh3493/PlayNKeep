package app.tubenest

import android.content.Intent
import android.content.res.Configuration
import android.database.ContentObserver
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.tubenest.core.Site
import app.tubenest.data.StartAt
import app.tubenest.playback.play
import app.tubenest.playback.rememberPlayerState
import app.tubenest.ui.Adaptive
import app.tubenest.ui.DownloadSheet
import app.tubenest.ui.Floating
import app.tubenest.ui.Intro
import app.tubenest.ui.LocalFloating
import app.tubenest.ui.Main
import app.tubenest.ui.TubeNestTheme
import app.tubenest.ui.floats
import app.tubenest.ui.useFastestRefreshRate
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    /** Set when a "finished" notification was tapped. */
    private var playId by mutableLongStateOf(-1)
    /** Set when the notification of what YouTube plays was tapped. */
    private var toWatch by mutableStateOf(false)
    /** Set when the notification of a new version was tapped. */
    private var toUpdate by mutableStateOf(false)
    private var ready by mutableStateOf(false)
    private val floating by lazy { Floating(this) }
    /** Whether YouTube's videos go on when the person leaves. */
    private var background = true

    override fun onCreate(savedInstanceState: Bundle?) {
        var loading = true
        installSplashScreen().setKeepOnScreenCondition { loading }
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        useFastestRefreshRate()
        if (savedInstanceState == null) read(intent)
        val app = App.of(this)
        lifecycleScope.launch { begin(); ready = true }
        lifecycleScope.launch { app.settings.flow.collect { background = it.backgroundVideo } }
        // Do the slow parts before the first video, but let the opening animation finish first.
        app.scope.launch { delay(1_500); runCatching { app.engine.warm() } }
        lifecycleScope.launch { delay(1_200); app.watch.warm(Site.YOUTUBE); delay(3_000); app.watch.warm(Site.MUSIC) }
        lifecycleScope.launch { delay(2_000); app.rules.refresh(); app.watch.rulesChanged() } // also what WarmUpJob fetched meanwhile

        // Android's install window only opens over an app that is on the screen, so a finished download waits for that.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                app.updater.toInstall.filterNotNull().collect { file ->
                    app.updater.toInstall.value = null
                    runCatching { startActivity(app.updater.installer(file)) }.onFailure { app.updater.noInstaller() }
                }
            }
        }

        setContent {
            val settings by app.settings.flow.collectAsStateWithLifecycle(null)
            val s = settings ?: return@setContent
            if (!ready) return@setContent
            loading = false
            TubeNestTheme(s) { CompositionLocalProvider(LocalFloating provides floating) { Box(Modifier.fillMaxSize().floats(floating)) {
                Adaptive {
                    AnimatedContent(s.introDone, transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.96f)) togetherWith fadeOut() }, label = "intro") { done ->
                        if (!done) Intro { app.scope.launch { app.settings.setIntroDone(true) } }
                        else {
                            val player = rememberPlayerState()
                            var link by rememberSaveable { mutableStateOf<String?>(null) }
                            Main(app.watch, s, player, { app.started = false }, toUpdate, { toUpdate = false }) { link = it }
                            link?.let { text ->
                                DownloadSheet(text, s) { queued ->
                                    link = null
                                    if (queued > 0 && app.watch.open != null) Toast.makeText(this@MainActivity, if (queued == 1) "Downloading. Follow it in Downloads." else "Downloading $queued files. Follow them in Downloads.", Toast.LENGTH_SHORT).show()
                                }
                            }
                            val plays by remember { app.watch.playing.map { it?.site == Site.YOUTUBE && it.playing }.distinctUntilChanged() }.collectAsStateWithLifecycle(false)
                            // Not while it moves: every change goes to Android.
                            if (!floating.on) LaunchedEffect(s.pipVideo && plays && link == null) {
                                val may = s.pipVideo && plays && link == null
                                snapshotFlow { if (may) floating.place?.invoke() else null }.distinctUntilChanged().collectLatest { if (it != null) delay(150); floating.prepare(it) }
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
            } } }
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

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        floating.leave()
    }

    /** What the person opens from here, such as the list of apps to share with, doesn't count as leaving. */
    override fun startActivity(intent: Intent, options: Bundle?) = super.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NO_USER_ACTION), options)

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        floating.on = isInPictureInPictureMode
        // The small window was closed, not made large.
        if (!isInPictureInPictureMode && !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) App.of(this).deck.hold()
    }

    override fun onStop() {
        if (!background && !isChangingConfigurations) App.of(this).deck.hold()
        contentResolver.unregisterContentObserver(filesChanged)
        super.onStop()
    }

    override fun onStart() {
        super.onStart()
        App.of(this).watch.release()
        if (ready) lifecycleScope.launch { begin() }
        contentResolver.registerContentObserver(MediaStore.Files.getContentUri("external"), true, filesChanged)
        App.of(this).queue.onAppVisible()
        // The test app is never on GitHub. Its "Check" button still works.
        if (!BuildConfig.DEBUG) App.of(this).run { scope.launch { delay(3_000); updater.check() } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        read(intent)
        // A tap on the app's icon is a new visit. Coming back from Android's folder picker or the recent apps isn't, and brings no intent.
        if (intent.action == Intent.ACTION_MAIN) {
            App.of(this).started = false
            if (ready) lifecycleScope.launch { begin() }
        }
    }

    /** Opens the page that was chosen to come first, unless a notification leads elsewhere or something is open already. */
    private suspend fun begin() {
        val app = App.of(this)
        if (app.started) return
        val s = app.settings.flow.first()
        app.started = true
        if (!s.introDone || playId > 0 || toWatch || toUpdate || app.watch.open != null) return
        when (s.startAt) { StartAt.TUBENEST -> {}; StartAt.YOUTUBE -> app.watch.show(Site.YOUTUBE); StartAt.MUSIC -> app.watch.show(Site.MUSIC) }
    }

    override fun onDestroy() {
        if (isFinishing) App.of(this).started = false
        super.onDestroy()
    }

    private fun read(intent: Intent) {
        playId = intent.getLongExtra(PLAY, -1)
        toWatch = intent.getBooleanExtra(WATCH, false)
        toUpdate = intent.getBooleanExtra(UPDATE, false)
    }

    companion object {
        const val PLAY = "play"
        const val WATCH = "watch"
        const val UPDATE = "update"
    }
}
