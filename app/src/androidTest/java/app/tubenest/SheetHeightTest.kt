package app.tubenest

import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.tubenest.data.AppSettings
import app.tubenest.ui.DownloadSheet
import app.tubenest.ui.TubeNestTheme
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SheetHeightTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    /** On a phone the choices are taller than that, so the sheet is exactly as tall as it may be. */
    @Test fun leavesAFifthOfTheScreenFree() {
        rule.runOnUiThread { rule.activity.enableEdgeToEdge() }
        rule.setContent { TubeNestTheme(AppSettings()) { DownloadSheet("https://youtu.be/LXb3EKWsInQ", AppSettings()) {} } }
        rule.onNodeWithText("Only a part").performClick()
        rule.waitForIdle()
        val screen = rule.runOnUiThread { rule.activity.window.decorView.run { height / resources.displayMetrics.density } }
        val wide = rule.runOnUiThread { rule.activity.window.decorView.run { width / resources.displayMetrics.density } }
        assumeTrue(wide < 600)
        val top = rule.onNodeWithTag("sheetTitle").getBoundsInRoot().top.value - 20 // the room above the title
        assertEquals(screen * 0.2f, top, 3f)
        rule.onNodeWithText("Download", substring = true).assertIsDisplayed()
    }
}
