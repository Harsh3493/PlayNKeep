package app.tubenest

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.tubenest.core.Site
import app.tubenest.tube.Item
import app.tubenest.tube.What
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** In the app's real screen, because only that one isn't built again when it turns. */
@RunWith(AndroidJUnit4::class)
class FullScreenTest {
    private val test = InstrumentationRegistry.getInstrumentation()
    private val app = App.of(test.targetContext).also { runBlocking { it.settings.setIntroDone(true) } }
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @After fun close() = test.runOnMainSync { app.deck.close(); app.watch.clear() }

    private fun until(what: String, check: () -> Boolean) = try { rule.waitUntil(30_000, check) } catch (e: Throwable) { throw AssertionError("$what, but plays ${app.watch.playing.value}", e) }
    private fun tagged(tag: String) = rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    private fun wide() = rule.activity.resources.configuration.let { it.screenWidthDp > it.screenHeightDp }
    private fun back() { test.runOnMainSync { rule.activity.onBackPressedDispatcher.onBackPressed() }; rule.waitForIdle() }

    @Test fun swipeUpIsFullScreenAndBackGoesStepByStep() {
        test.runOnMainSync { app.watch.show(Site.YOUTUBE); app.deck.play(Site.YOUTUBE, Item(What.VIDEO, "kJQP7kiw5Fk", "Test")) }
        until("plays") { app.watch.playing.value?.playing == true }
        rule.onNodeWithTag("miniPlayer").performClick()
        until("large") { tagged("picture") && !tagged("miniPlayer") }
        rule.onNodeWithTag("picture").performTouchInput { swipeUp(centerY, centerY - 400f, 150) }
        until("turns") { wide() }
        back()
        until("upright") { !wide() }
        assertTrue("still large", tagged("picture") && !tagged("miniPlayer"))
        back()
        until("small") { tagged("miniPlayer") }
        assertTrue("plays on", app.watch.playing.value?.playing == true)
        back()
        until("leaves YouTube") { app.watch.open == null }
    }
}
