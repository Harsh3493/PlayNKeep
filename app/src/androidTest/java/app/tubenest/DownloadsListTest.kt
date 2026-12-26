package app.tubenest

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.tubenest.data.AppSettings
import app.tubenest.data.DownloadItem
import app.tubenest.data.Kind
import app.tubenest.data.Status
import app.tubenest.ui.DownloadSheet
import app.tubenest.ui.Library
import app.tubenest.ui.TubeNestTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DownloadsListTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun item(id: Long, title: String, status: Status, video: String = "v$id") =
        DownloadItem(id, video, title, "", null, 60, Kind.VIDEO, 1080, true, "f", 1, status, createdAt = id)

    private fun gone(text: String) = assertTrue(text, rule.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty())

    /** With a long queue the finished ones are one tap away. */
    @Test fun eachListOnItsOwnOrTogether() {
        val items = (1L..30L).map { item(it, "Waiting $it", Status.PAUSED) } + item(99, "Finished one", Status.DONE)
        rule.setContent { TubeNestTheme(AppSettings()) { Library(items, null, PaddingValues()) } }
        rule.onNodeWithText("Waiting 1").assertIsDisplayed()
        rule.onNodeWithText("Completed").performClick()
        rule.onNodeWithText("Finished one").assertIsDisplayed()
        gone("Waiting 1"); gone("In progress, 30")
        rule.onNodeWithText("In progress").performClick()
        rule.onNodeWithText("Waiting 1").assertIsDisplayed()
        gone("Finished one"); gone("Completed, 1")
        rule.onNodeWithText("All").performClick()
        rule.onNodeWithText("In progress, 30").assertIsDisplayed()
    }

    @Test fun emptyListsSaySo() {
        rule.setContent { TubeNestTheme(AppSettings()) { Library(listOf(item(99, "Finished one", Status.DONE)), null, PaddingValues()) } }
        rule.onNodeWithText("In progress").performClick()
        rule.onNodeWithText("Nothing is downloading").assertIsDisplayed()
    }

    @Test fun asksBeforeDownloadingTheSameAgain() {
        val dao = App.of(InstrumentationRegistry.getInstrumentation().targetContext).db.downloads()
        // Paused, so nothing is really downloaded; with an id YouTube doesn't have, so the sheet keeps its first list.
        val id = runBlocking { dao.insert(item(0, "Copy test", Status.PAUSED, video = "zzzzzzzzzz0")) }
        try {
            var closed = 0
            rule.setContent { TubeNestTheme(AppSettings()) { DownloadSheet("https://youtu.be/zzzzzzzzzz0", AppSettings()) { closed++ } } }
            rule.waitUntil(5000) { rule.onAllNodesWithText("Download in 1080p").fetchSemanticsNodes().isNotEmpty() }
            rule.onNodeWithText("Download in 1080p").performClick()
            rule.onNodeWithText("Already in your downloads").assertIsDisplayed()
            rule.onNodeWithText("Cancel").performClick()
            rule.waitForIdle()
            assertEquals(0, closed)
            assertEquals(1, runBlocking { dao.observeAll().first().count { it.videoId == "zzzzzzzzzz0" } })
        } finally { runBlocking { dao.delete(id) } }
    }
}
