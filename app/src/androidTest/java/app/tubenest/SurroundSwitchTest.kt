package app.tubenest

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.tubenest.data.AppSettings
import app.tubenest.ui.DownloadSheet
import app.tubenest.ui.TubeNestTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Asks YouTube about a real video with 5.1 sound and one without. */
@RunWith(AndroidJUnit4::class)
class SurroundSwitchTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun open(id: String) {
        rule.setContent { TubeNestTheme(AppSettings()) { DownloadSheet("https://youtu.be/$id", AppSettings()) {} } }
        rule.waitUntil(60_000) { rule.onAllNodesWithText("Download, about", substring = true).fetchSemanticsNodes().isNotEmpty() }
    }
    private fun count() = rule.onAllNodesWithText("5.1 surround sound").fetchSemanticsNodes().size

    @Test fun startsOffAndGoesAwayWithTheSound() {
        open("s4tm8Ly3coI")
        val switch = rule.onNode(isToggleable())
        switch.performScrollTo().assertIsOff()
        rule.onNodeWithText("5.1 surround sound").performClick()
        switch.assertIsOn()
        rule.onNodeWithText("No sound").performScrollTo().performClick()
        assertEquals(0, count())
        rule.onNodeWithText("With sound").performClick()
        rule.onNodeWithText("MP3").performScrollTo().performClick()
        assertEquals(0, count())
    }

    @Test fun isNotShownForStereoVideos() {
        open("jNQXAC9IVRw")
        assertEquals(0, count())
    }
}
