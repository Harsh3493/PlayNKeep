package app.tubenest

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.tubenest.data.AppSettings
import app.tubenest.ui.DownloadSheet
import app.tubenest.ui.TubeNestTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Asks YouTube about a real private video. */
@RunWith(AndroidJUnit4::class)
class LockedVideoTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun count(text: String) = rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().size

    @Test fun privateVideoSaysSoAndOffersNoDownload() {
        rule.setContent { TubeNestTheme(AppSettings()) { DownloadSheet("https://youtu.be/yZIXLfi8CZQ", AppSettings()) {} } }
        rule.waitUntil(15_000) { count("This video is private") == 1 }
        rule.waitForIdle()
        assertEquals(0, count("Download in"))
        assertEquals(0, count("1080p"))
        rule.onNodeWithContentDescription("Close").assertExists()
        // The engine's own, much later answer must not replace it.
        Thread.sleep(8000)
        assertEquals(1, count("This video is private"))
    }
}
