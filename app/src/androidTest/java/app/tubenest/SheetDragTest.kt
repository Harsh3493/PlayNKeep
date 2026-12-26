package app.tubenest

import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.tubenest.data.AppSettings
import app.tubenest.ui.DownloadSheet
import app.tubenest.ui.TubeNestTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The sheet stays where it is until it is closed on purpose, and what is being downloaded stays in sight at its top. */
@RunWith(AndroidJUnit4::class)
class SheetDragTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private var closed = 0

    /** A real video: the options stay whether YouTube has answered yet or not. */
    private fun open(glass: Boolean = false, link: String = "https://youtu.be/LXb3EKWsInQ") {
        val settings = AppSettings(glass = glass)
        rule.runOnUiThread { rule.activity.enableEdgeToEdge() }
        rule.setContent { TubeNestTheme(settings) { DownloadSheet(link, settings) { closed++ } } }
        rule.waitForIdle()
    }

    private fun top(tag: String) = rule.onNodeWithTag(tag).getBoundsInRoot().top.value

    private fun swipe(glass: Boolean) {
        open(glass)
        rule.onNodeWithText("Full length").performTouchInput { swipeDown(centerY, centerY + 1500f, 150) }
        rule.waitForIdle()
        assertEquals(0, closed)
    }

    /** Without a link, because YouTube's answer changes the sheet's height. */
    @Test fun swipingDownDoesNotMoveIt() {
        open(link = "no link")
        val before = top("sheetTitle")
        rule.onNodeWithTag("sheetTitle").performTouchInput { swipeDown(centerY, centerY + 1500f, 150) }
        rule.waitForIdle()
        assertEquals(0, closed)
        assertEquals(before, top("sheetTitle"), 0.5f)
    }

    @Test fun swipingDownDoesNotCloseIt() = swipe(false)
    @Test fun swipingDownDoesNotCloseTheGlassOne() = swipe(true)

    @Test fun closeButtonClosesIt() {
        open()
        rule.onNodeWithContentDescription("Close").performClick()
        rule.waitUntil(3000) { closed == 1 }
    }

    @Test fun hasNoHandle() {
        open()
        assertTrue(rule.onAllNodesWithContentDescription("handle", substring = true, ignoreCase = true).fetchSemanticsNodes().isEmpty())
    }

    @Test fun titleStaysWhileTheRestScrolls() {
        open()
        rule.onNodeWithText("Only a part").performClick() // now it is too tall for the sheet on a phone
        rule.waitForIdle()
        val before = top("sheetTitle")
        rule.onNodeWithText("144p").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("sheetTitle").assertIsDisplayed()
        assertEquals(before, top("sheetTitle"), 0.5f)
    }
}
