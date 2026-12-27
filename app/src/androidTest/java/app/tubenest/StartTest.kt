package app.tubenest

import android.content.Intent
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.tubenest.core.Site
import app.tubenest.data.AppSettings
import app.tubenest.data.StartAt
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** YouTube Music is chosen to open first. */
@RunWith(AndroidJUnit4::class)
class StartTest {
    private val test = InstrumentationRegistry.getInstrumentation()
    private val app = App.of(test.targetContext)
    private lateinit var before: AppSettings
    private lateinit var screen: ActivityScenario<MainActivity>

    @Before fun open() {
        runBlocking { before = app.settings.flow.first(); app.settings.setIntroDone(true); app.settings.setStartAt(StartAt.MUSIC) }
        test.runOnMainSync { app.started = false; app.watch.close() }
        screen = ActivityScenario.launch(MainActivity::class.java)
        until("Music opens first") { app.watch.open == Site.MUSIC }
    }

    @After fun close() {
        screen.close()
        runBlocking { app.settings.setIntroDone(before.introDone); app.settings.setStartAt(before.startAt) }
        test.runOnMainSync { app.deck.close(); app.watch.clear() }
    }

    private fun until(what: String, check: () -> Boolean) {
        val end = System.currentTimeMillis() + 10_000
        while (true) {
            var done = false
            test.runOnMainSync { done = check() }
            if (done) return
            if (System.currentTimeMillis() > end) throw AssertionError("Not in 10 s: $what")
            Thread.sleep(50)
        }
    }
    private fun back() { test.waitForIdleSync(); Thread.sleep(500); screen.onActivity { it.onBackPressedDispatcher.onBackPressed() } }
    private fun away() {
        val end = System.currentTimeMillis() + 10_000
        while (screen.state != Lifecycle.State.CREATED) { if (System.currentTimeMillis() > end) throw AssertionError("Back didn't leave the app"); Thread.sleep(50) }
    }
    private fun tapIcon() = app.startActivity(app.packageManager.getLaunchIntentForPackage(app.packageName)!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

    @Test fun backLeadsToPlayNKeepThenOutAndTheNextVisitStartsInMusicAgain() {
        back()
        until("PlayNKeep's own Home") { app.watch.open == null }
        assertEquals("still in the app", Lifecycle.State.RESUMED, screen.state)
        back()
        away()
        tapIcon()
        until("Music again") { app.watch.open == Site.MUSIC }
    }

    @Test fun theIconStartsInMusicAgainAlsoAfterTheHomeKey() {
        back()
        until("PlayNKeep's own Home") { app.watch.open == null }
        screen.onActivity { it.moveTaskToBack(true) }
        away()
        tapIcon()
        until("Music again") { app.watch.open == Site.MUSIC }
    }

    @Test fun comingBackFromAnotherScreenChangesNothing() {
        back()
        until("PlayNKeep's own Home") { app.watch.open == null }
        screen.moveToState(Lifecycle.State.CREATED) // such as Android's folder picker
        screen.moveToState(Lifecycle.State.RESUMED)
        Thread.sleep(1_000)
        assertNull(app.watch.open)
    }
}
