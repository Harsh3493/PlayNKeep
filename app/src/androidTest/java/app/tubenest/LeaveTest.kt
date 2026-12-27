package app.tubenest

import android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME
import android.view.KeyEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.tubenest.data.AppSettings
import app.tubenest.data.StartAt
import app.tubenest.tube.Item
import app.tubenest.tube.What
import app.tubenest.core.Site
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** What a YouTube video does when the person goes to another app or turns the screen off. Plays a real one. */
@RunWith(AndroidJUnit4::class)
class LeaveTest {
    private val test = InstrumentationRegistry.getInstrumentation()
    private val app = App.of(test.targetContext)
    private lateinit var before: AppSettings
    private lateinit var screen: ActivityScenario<MainActivity>

    @Before fun open() {
        runBlocking { before = app.settings.flow.first(); app.settings.setIntroDone(true); app.settings.setStartAt(StartAt.YOUTUBE) }
        test.runOnMainSync { app.started = false; app.watch.close() }
        screen = ActivityScenario.launch(MainActivity::class.java)
        until("YouTube opens") { app.watch.open == Site.YOUTUBE }
    }

    @After fun close() {
        key(KeyEvent.KEYCODE_WAKEUP)
        shell("wm dismiss-keyguard")
        tapIcon()
        until("in front again") { resumed() }
        screen.close()
        runBlocking { app.settings.setIntroDone(before.introDone); app.settings.setStartAt(before.startAt); choose(before.backgroundVideo, before.pipVideo) }
        test.runOnMainSync { app.deck.close(); app.watch.clear() }
    }

    private fun choose(background: Boolean, pip: Boolean) = runBlocking { app.settings.setBackgroundVideo(background); app.settings.setPipVideo(pip) }
    private fun shell(command: String) = test.uiAutomation.executeShellCommand(command).close()
    private fun key(code: Int) = shell("input keyevent $code")
    private fun tapIcon() = app.startActivity(app.packageManager.getLaunchIntentForPackage(app.packageName)!!.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    private fun resumed() = activity().lifecycle.currentState == androidx.lifecycle.Lifecycle.State.RESUMED
    private fun home() { test.waitForIdleSync(); Thread.sleep(600); test.uiAutomation.performGlobalAction(GLOBAL_ACTION_HOME) }
    private lateinit var main: MainActivity
    private fun activity(): MainActivity { if (!::main.isInitialized) screen.onActivity { main = it }; return main }
    private fun <T> onMain(what: () -> T): T { var r: T? = null; test.runOnMainSync { r = what() }; @Suppress("UNCHECKED_CAST") return r as T }
    private fun until(what: String, seconds: Int = 40, check: () -> Boolean) {
        val end = System.currentTimeMillis() + seconds * 1000
        while (!onMain(check)) { if (System.currentTimeMillis() > end) throw AssertionError("Not in $seconds s: $what. Plays ${app.watch.playing.value}"); Thread.sleep(50) }
    }
    private fun plays() = app.watch.playing.value.let { it != null && it.playing && !it.waiting && it.positionMs > 500 }
    private fun at() = app.watch.playing.value?.positionMs ?: 0
    private fun start() = onMain { app.deck.play(Site.YOUTUBE, Item(What.VIDEO, LONG, "Test")) }
    private fun small() = activity().isInPictureInPictureMode
    /** Taps what a screen reader finds, because Compose's own test rule would stop the app's clock. */
    private fun tap(what: String, fits: (AccessibilityNodeInfo) -> Boolean = { it.text?.toString() == what || it.contentDescription?.toString() == what }) {
        fun find(n: AccessibilityNodeInfo?): AccessibilityNodeInfo? = if (n == null || fits(n)) n else (0 until n.childCount).firstNotNullOfOrNull { find(n.getChild(it)) }
        val end = System.currentTimeMillis() + 10_000
        while (true) {
            var node = find(test.uiAutomation.rootInActiveWindow)
            while (node != null && !node.isClickable) node = node.parent
            if (node?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true) return
            if (System.currentTimeMillis() > end) throw AssertionError("Not on the screen: $what")
            Thread.sleep(100)
        }
    }
    /** Plays in the large player. */
    private fun watch() {
        activity()
        start()
        until("plays") { plays() }
        tap("Open the player") { n -> n.actionList.any { it.label == "Open the player" } }
        Thread.sleep(1_000)
    }
    /** The size the page itself believes to have. */
    private fun pageSize(): String {
        var size = ""
        onMain { app.watch.pages[Site.YOUTUBE]!!.web.evaluateJavascript("innerWidth + 'x' + innerHeight") { size = it } }
        until("answers") { size.isNotEmpty() }
        return size
    }

    @Test fun leavingShowsTheVideoInASmallWindowWhereItPlaysOn() {
        choose(background = false, pip = true)
        watch()
        val size = pageSize()
        home()
        until("small window", 5) { small() }
        val from = onMain { at() }
        Thread.sleep(6_000)
        assertTrue("no stall: ${onMain { at() } - from} ms in 6 s", onMain { at() } - from > 4_500)
        assertEquals("the page never notices", size, pageSize())
        tapIcon()
        until("large again", 10) { !small() && resumed() }
        assertTrue("plays on", onMain { plays() })
        assertEquals(size, pageSize())
    }

    @Test fun fullScreenStillTurnsAfterTheSmallWindow() {
        choose(background = true, pip = true)
        watch()
        home()
        until("small window", 5) { small() }
        Thread.sleep(2_000) // until it is in its corner
        tapIcon()
        until("large again", 10) { !small() && resumed() }
        tap("Full screen") // its buttons show for a moment
        until("turns", 6) { activity().resources.configuration.run { screenWidthDp > screenHeightDp } }
        assertTrue(onMain { plays() })
        home()
        until("small window from full screen", 5) { small() }
        Thread.sleep(2_000) // until it is in its corner
        tapIcon()
        until("full screen again", 10) { !small() && resumed() && activity().resources.configuration.run { screenWidthDp > screenHeightDp } }
    }

    @Test fun theSmallWindowCanBeTurnedOff() {
        choose(background = true, pip = false)
        watch()
        home()
        Thread.sleep(3_000)
        assertFalse(onMain { small() })
        assertTrue("its sound goes on", onMain { plays() })
    }

    @Test fun withoutBackgroundPlaybackLeavingPauses() {
        choose(background = false, pip = false)
        watch()
        home()
        until("pauses", 5) { app.watch.playing.value?.playing == false }
        Thread.sleep(3_000)
        assertTrue("stays paused", onMain { app.watch.playing.value?.playing == false })
    }

    @Test fun withoutBackgroundPlaybackTheScreenPausesIt() {
        choose(background = false, pip = true)
        watch()
        key(KeyEvent.KEYCODE_SLEEP)
        until("pauses", 5) { app.watch.playing.value?.playing == false }
    }

    @Test fun withBackgroundPlaybackItGoesOnWithTheScreenOff() {
        choose(background = true, pip = true)
        watch()
        key(KeyEvent.KEYCODE_SLEEP)
        Thread.sleep(2_000)
        val from = onMain { at() }
        Thread.sleep(4_000)
        assertTrue("goes on", onMain { plays() && at() - from > 2_500 })
    }

    @Test fun aVideoThatWasStillLoadingDoesNotStartBehindYourBack() {
        choose(background = false, pip = false)
        activity()
        start()
        test.uiAutomation.performGlobalAction(GLOBAL_ACTION_HOME)
        val end = System.currentTimeMillis() + 12_000
        until("left", 5) { !activity().lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED) }
        Thread.sleep(1_000)
        while (System.currentTimeMillis() < end) { assertFalse("plays unseen, small window: ${onMain { small() }}", onMain { app.watch.playing.value?.playing == true }); Thread.sleep(200) }
    }

    @Test fun bothSwitchesAreInYouTubesSettings() {
        choose(background = true, pip = true)
        tap("You")
        tap("YouTube settings")
        tap("Background playback")
        until("off") { runBlocking { !app.settings.flow.first().backgroundVideo } }
        tap("Picture-in-picture")
        until("off") { runBlocking { !app.settings.flow.first().pipVideo } }
    }

    private companion object { const val LONG = "kJQP7kiw5Fk" }
}
