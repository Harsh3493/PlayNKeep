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
import app.tubenest.playback.play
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

    override fun onCreate(savedInstanceState: Bundle?) {
        var loading = true
        installSplashScreen().setKeepOnScreenCondition { loading }
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        useFastestRefreshRate()
        if (savedInstanceState == null) playId = intent.getLongExtra(PLAY, -1)
        val app = App.of(this)
        // Do the slow parts before the first video, but let the opening animation finish first.
        app.scope.launch { delay(1_500); runCatching { app.engine.warm() } }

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
                            Shell(s, player) { link = it }
                            link?.let { text -> DownloadSheet(text, s) { link = null } }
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
        playId = intent.getLongExtra(PLAY, -1)
    }

    companion object { const val PLAY = "play" }
}
