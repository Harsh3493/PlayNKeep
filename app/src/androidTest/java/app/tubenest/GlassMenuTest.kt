package app.tubenest

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.tubenest.data.AppSettings
import app.tubenest.ui.Adaptive
import app.tubenest.ui.Choice
import app.tubenest.ui.MenuHost
import app.tubenest.ui.PlainMenu
import app.tubenest.ui.TubeNestTheme
import app.tubenest.ui.menuAnchor
import app.tubenest.ui.menuTrigger
import app.tubenest.ui.pressable
import app.tubenest.ui.rememberMenu
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GlassMenuTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private var picked by mutableStateOf("One")
    private var picks = 0

    private fun show(glass: Boolean, corner: Alignment = Alignment.TopEnd) = rule.setContent {
        TubeNestTheme(AppSettings(glass = glass)) {
            Adaptive {
                MenuHost {
                    Box(Modifier.fillMaxSize().background(Color.Gray).padding(40.dp)) {
                        val menu = rememberMenu { listOf("One", "Two", "Three").map { Choice(it, selected = it == picked) { picked = it; picks++ } } }
                        Box(Modifier.align(corner).menuTrigger(menu).pressable(androidx.compose.ui.graphics.RectangleShape) { menu.open() }.testTag("button")) {
                            Text("Open", Modifier.menuAnchor(menu).size(90.dp, 40.dp))
                            PlainMenu(menu)
                        }
                    }
                }
            }
        }
    }

    private fun closed() = rule.onAllNodesWithText("Two").fetchSemanticsNodes().isEmpty()

    @Test fun tapOpensAndTapChooses() {
        show(glass = true)
        assertTrue(closed())
        rule.onNodeWithTag("button").performClick()
        rule.onNodeWithText("One").assertIsSelected()
        rule.onNodeWithText("Two").assertIsDisplayed().performClick()
        rule.waitForIdle()
        assertEquals("Two", picked); assertEquals(1, picks); assertTrue(closed())
    }

    @Test fun tapOutsideAndBackOnlyClose() {
        show(glass = true)
        rule.onNodeWithTag("button").performClick()
        rule.waitForIdle()
        rule.onNode(isRoot()).performTouchInput { down(Offset(20f, height - 200f)); up() }
        rule.waitForIdle()
        assertTrue(closed())
        rule.onNodeWithTag("button").performClick()
        rule.waitForIdle()
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
        assertTrue(closed()); assertEquals(0, picks)
        assertTrue(!rule.activity.isFinishing)
    }

    /** Press, slide onto a choice and let go, without lifting in between. */
    @Test fun holdSlideAndRelease() {
        show(glass = true)
        rule.onNodeWithTag("button").performTouchInput { down(center); advanceEventTime(600) }
        rule.mainClock.advanceTimeBy(1500)
        val row = rule.onNodeWithText("Three").getBoundsInRoot()
        val button = rule.onNodeWithTag("button").getBoundsInRoot()
        rule.onNodeWithTag("button").performTouchInput {
            val to = Offset((row.left - button.left + (row.right - row.left) / 2).toPx(), (row.top - button.top + (row.bottom - row.top) / 2).toPx())
            for (i in 1..8) moveTo(center + (to - center) * (i / 8f))
            up()
        }
        rule.waitForIdle()
        assertEquals("Three", picked); assertEquals(1, picks); assertTrue(closed())
    }

    @Test fun holdAndReleaseLeavesItOpen() {
        show(glass = true)
        rule.onNodeWithTag("button").performTouchInput { down(center); advanceEventTime(600) }
        rule.mainClock.advanceTimeBy(1500)
        rule.onNodeWithTag("button").performTouchInput { up() }
        rule.waitForIdle()
        rule.onNodeWithText("Two").assertIsDisplayed()
        assertEquals(0, picks)
    }

    @Test fun slidingAwayAndReleasingCloses() {
        show(glass = true)
        rule.onNodeWithTag("button").performTouchInput { down(center); advanceEventTime(600) }
        rule.mainClock.advanceTimeBy(1500)
        rule.onNodeWithTag("button").performTouchInput { for (i in 1..8) moveBy(Offset(-10f, 150f)); up() }
        rule.waitForIdle()
        assertTrue(closed()); assertEquals(0, picks)
    }

    @Test fun staysOnScreenNearTheBottom() {
        show(glass = true, Alignment.BottomStart)
        rule.onNodeWithTag("button").performClick()
        rule.waitForIdle()
        val root = rule.onNode(isRoot()).getBoundsInRoot()
        listOf("One", "Three").forEach { assertTrue(rule.onNodeWithText(it).assertIsDisplayed().getBoundsInRoot().bottom <= root.bottom) }
    }

    @Test fun ordinaryMenuStillWorks() {
        show(glass = false)
        rule.onNodeWithTag("button").performClick()
        rule.onNodeWithText("Two").performClick()
        rule.waitForIdle()
        assertEquals("Two", picked); assertTrue(closed())
    }
}
