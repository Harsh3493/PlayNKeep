package app.tubenest

import android.content.ComponentName
import android.media.AudioManager
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.tubenest.core.AdRules
import app.tubenest.core.Site
import app.tubenest.data.AppSettings
import app.tubenest.playback.rememberPlayerState
import app.tubenest.ui.Adaptive
import app.tubenest.ui.Main
import app.tubenest.ui.TubeNestTheme
import app.tubenest.watch.WatchService
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.TimeUnit

/** Uses the real sites, signed out. */
@RunWith(AndroidJUnit4::class)
class WatchTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val test = InstrumentationRegistry.getInstrumentation()
    private val app = App.of(test.targetContext)
    private var settings by mutableStateOf(AppSettings())
    private var link by mutableStateOf<String?>(null)

    @Before fun open() = rule.setContent { TubeNestTheme(settings) { Adaptive { Main(app.watch, settings, rememberPlayerState()) { link = it } } } }

    @After fun close() = test.runOnMainSync { app.watch.clear() }

    private fun until(what: String, seconds: Long = 40, check: () -> Boolean) = try { rule.waitUntil(seconds * 1000, check) } catch (e: Throwable) { throw AssertionError("$what, but plays ${app.watch.playing.value}", e) }
    private fun visit(site: Site, url: String) = test.runOnMainSync { app.watch.show(site); app.watch.pages[site]!!.web.loadUrl(url) }
    private fun buttons() = rule.onAllNodesWithTag("downloadPlaying").fetchSemanticsNodes().size
    private fun plays(id: String) = app.watch.playing.value.let { it?.id == id && it.playing && it.positionMs > 500 }

    @Test fun tilesOpenTheSitesAndBackReturns() {
        rule.onNodeWithText("YouTube").performClick()
        rule.onNodeWithContentDescription("Back to TubeNest").assertIsDisplayed()
        assertEquals(0, buttons())
        until("page loads") { app.watch.pages[Site.YOUTUBE]!!.progress == 100 }
        test.runOnMainSync { rule.activity.onBackPressedDispatcher.onBackPressed() }
        until("closes") { app.watch.open == null }
        rule.onNodeWithText("Paste link").assertIsDisplayed()
    }

    @Test fun theButtonDownloadsWhatPlaysAndCanBeTurnedOff() {
        visit(Site.YOUTUBE, "https://m.youtube.com/watch?v=$LONG")
        until("video plays with sound") { plays(LONG) }
        until("button") { buttons() == 1 }
        // Still for the video when the app's own pages are in front.
        rule.onNodeWithContentDescription("Back to TubeNest").performClick()
        rule.onNodeWithTag("downloadPlaying").performClick()
        until("its link") { link == "https://www.youtube.com/watch?v=$LONG" }
        settings = settings.copy(floatingDownload = false)
        until("button goes") { buttons() == 0 }
        settings = settings.copy(floatingDownload = true)
        until("button returns") { buttons() == 1 }
        rule.onNodeWithContentDescription("Stop").performClick()
        until("button goes with the video") { buttons() == 0 && rule.onAllNodesWithContentDescription("Stop").fetchSemanticsNodes().isEmpty() }
        assertNull(app.watch.playing.value)
    }

    @Test fun oneAtATimeAndTheControlsReachThePage() {
        visit(Site.YOUTUBE, "https://m.youtube.com/watch?v=$LONG")
        until("video plays") { plays(LONG) }
        visit(Site.MUSIC, "https://music.youtube.com/watch?v=$SONG")
        until("song takes over") { plays(SONG) }
        var paused = ""
        test.runOnMainSync { app.watch.pages[Site.YOUTUBE]!!.web.evaluateJavascript("document.querySelector('video').paused") { paused = it } }
        until("video paused") { paused == "true" }

        val controller = MediaController.Builder(test.targetContext, SessionToken(test.targetContext, ComponentName(test.targetContext, WatchService::class.java))).buildAsync().get(10, TimeUnit.SECONDS)
        try {
            test.runOnMainSync { controller.pause() }
            until("pause") { app.watch.playing.value?.playing == false }
            test.runOnMainSync { controller.play() }
            until("play") { app.watch.playing.value?.playing == true }
            test.runOnMainSync { controller.seekTo(60_000) }
            until("seek") { (app.watch.playing.value?.positionMs ?: 0) >= 60_000 }
            test.runOnMainSync { controller.seekToNext() }
            until("next song") { app.watch.playing.value.let { it != null && it.id != SONG && it.playing } }
        } finally { test.runOnMainSync { controller.release() } }
    }

    @Test fun theButtonMovesOnlyWhenHeld() {
        visit(Site.YOUTUBE, "https://m.youtube.com/watch?v=$LONG")
        until("button") { buttons() == 1 }
        val button = rule.onNodeWithTag("downloadPlaying")
        fun top() = button.fetchSemanticsNode().positionInRoot.y
        val at = top()
        button.performTouchInput { down(center); repeat(10) { moveBy(Offset(0f, -40f)) }; up() }
        rule.waitForIdle()
        assertEquals("a swipe leaves it", at, top(), 2f)
        button.performTouchInput { down(center); advanceEventTime(800); repeat(10) { moveBy(Offset(0f, -40f)) }; up() }
        rule.waitForIdle()
        assertTrue("held, it moves from $at to ${top()}", at - top() > 250)
        assertNull("moving isn't tapping", link)
        button.performTouchInput { down(center); advanceEventTime(800); up() }
        rule.waitForIdle()
        assertNull("holding isn't tapping", link)
        button.performClick()
        until("tap still downloads") { link != null }
    }

    /** Before Android 12, Back would end the screen, and with it the page's window and the sound. */
    @Test fun playsOnAfterBackLeavesTheApp() {
        visit(Site.YOUTUBE, "https://m.youtube.com/watch?v=$LONG")
        until("video plays") { plays(LONG) }
        test.runOnMainSync { app.watch.close() }
        rule.waitForIdle()
        test.runOnMainSync { rule.activity.onBackPressedDispatcher.onBackPressed() }
        Thread.sleep(3_000)
        val from = app.watch.playing.value?.positionMs ?: 0
        Thread.sleep(8_000)
        val now = app.watch.playing.value
        assertTrue("went from $from to $now", now != null && now.playing && now.positionMs - from > 5_000)
    }

    /** Android may hand them to the session for downloads, because both belong to this app. */
    @Test fun headsetButtonsReachThePage() {
        visit(Site.MUSIC, "https://music.youtube.com/watch?v=$SONG")
        until("song plays") { plays(SONG) }
        press(KeyEvent.KEYCODE_MEDIA_PAUSE)
        until("pause", 8) { app.watch.playing.value?.playing == false }
        press(KeyEvent.KEYCODE_MEDIA_PLAY)
        until("play", 8) { app.watch.playing.value?.playing == true }
        press(KeyEvent.KEYCODE_MEDIA_NEXT)
        until("next song", 15) { app.watch.playing.value.let { it != null && it.id != SONG && it.playing } }
    }

    private fun press(key: Int) {
        val audio = test.targetContext.getSystemService(AudioManager::class.java)
        for (action in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) audio.dispatchMediaKeyEvent(KeyEvent(action, key))
    }

    @Test fun rulesRefreshFromTheRealLists() = runBlocking {
        assertEquals(true, app.rules.refresh(force = true))
        assertEquals("not again the same day", null, app.rules.refresh())
        assertTrue(AdRules.read(app.rules.json())!!.size >= AdRules.BUILT_IN.size)
    }

    private companion object {
        const val LONG = "kJQP7kiw5Fk"
        const val SONG = "7BRb4x9SWKk"
    }
}
