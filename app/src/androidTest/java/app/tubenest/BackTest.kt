package app.tubenest

import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.tubenest.ui.BackDialog
import app.tubenest.ui.BackPages
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BackTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private var page by mutableIntStateOf(3)

    private fun back(block: androidx.activity.OnBackPressedDispatcher.() -> Unit) {
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.block() }
        rule.waitForIdle()
    }
    private fun event(progress: Float) = BackEventCompat(progress * width, 500f, progress, BackEventCompat.EDGE_LEFT)
    private val width get() = rule.activity.window.decorView.width.toFloat()

    private fun show() = rule.setContent {
        BackPages(page, when (page) { 3 -> 2; 0 -> null; else -> 0 }, { page = if (page == 3) 2 else 0 }) { Text("page $it") }
    }
    private fun shown(n: Int) = rule.onNodeWithText("page $n").assertExists()
    private fun gone(n: Int) = rule.onNodeWithText("page $n").assertDoesNotExist()

    @Test fun draggingShowsThePreviousPageWithoutLeaving() {
        show()
        back { dispatchOnBackStarted(event(0f)); dispatchOnBackProgressed(event(0.5f)) }
        shown(3); shown(2)
        assertEquals(3, page)
    }

    @Test fun thePageStaysUnderTheFingerAtFullSize() {
        rule.setContent { BackPages(3, 2, {}) { Box(Modifier.fillMaxSize().testTag("page $it")) } }
        val full = rule.onNodeWithTag("page 3").fetchSemanticsNode().size
        back { dispatchOnBackStarted(event(0f)); dispatchOnBackProgressed(event(0f)); dispatchOnBackProgressed(event(0.4f)) }
        val page = rule.onNodeWithTag("page 3").fetchSemanticsNode()
        assertEquals(width * 0.4f, page.positionInRoot.x, 3f)
        assertEquals(0f, page.positionInRoot.y, 0.5f)
        assertEquals(full, page.size)
        val topRight = page.layoutInfo.coordinates.localToRoot(androidx.compose.ui.geometry.Offset(full.width.toFloat(), 0f))
        assertEquals("not scaled", full.width.toFloat(), topRight.x - page.positionInRoot.x, 0.5f)
    }

    @Test fun lettingGoEarlyStays() {
        show()
        back { dispatchOnBackStarted(event(0f)); dispatchOnBackProgressed(event(0.6f)) }
        back { dispatchOnBackCancelled() }
        shown(3); gone(2)
        assertEquals(3, page)
    }

    @Test fun finishingGoesBackOnePageAtATime() {
        show()
        back { dispatchOnBackStarted(event(0f)); dispatchOnBackProgressed(event(0.6f)); onBackPressed() }
        shown(2); gone(3)
        back { onBackPressed() } // a back button sends no drag
        shown(0); gone(2)
        assertEquals(0, page)
    }

    @Test fun changingTabRightAfterACancelledDragWorks() {
        show()
        back { dispatchOnBackStarted(event(0f)); dispatchOnBackProgressed(event(0.4f)); dispatchOnBackCancelled() }
        rule.runOnIdle { page = 1 }
        shown(1); gone(3); gone(2)
    }

    @Test fun theFirstPageLeavesBackToAndroid() {
        page = 0
        show()
        rule.runOnIdle { assertFalse(rule.activity.onBackPressedDispatcher.hasEnabledCallbacks()) }
        page = 1
        rule.runOnIdle { }
        assertTrue(rule.activity.onBackPressedDispatcher.hasEnabledCallbacks())
    }

    @Test fun dialogClosesOnBack() {
        var open by mutableStateOf(true)
        rule.setContent { if (open) BackDialog({ open = false }, "Sure?", "Really", confirm = {}, dismiss = {}) }
        rule.onNodeWithText("Sure?").assertExists()
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
        rule.waitForIdle()
        rule.onNodeWithText("Sure?").assertDoesNotExist()
    }
}
