package app.tubenest

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.tubenest.data.AppSettings
import app.tubenest.ui.Guide
import app.tubenest.ui.TubeNestTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GuideTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    /** The app keeps the place on its other pages the same way. */
    @Test fun opensAtTheTopEveryTime() {
        var shown by mutableStateOf(true)
        rule.setContent {
            val holder = rememberSaveableStateHolder()
            // Plenty of room at the bottom, so it scrolls on any screen.
            TubeNestTheme(AppSettings()) { if (shown) holder.SaveableStateProvider("guide") { Guide({}, PaddingValues(bottom = 1500.dp)) } }
        }
        val last = "If downloads stop working"
        rule.onNodeWithText("App guide").assertIsDisplayed()
        rule.onNodeWithText(last).performScrollTo()
        rule.onNodeWithText(last).performTouchInput { swipeUp(centerY, centerY - 1200f) }
        rule.waitForIdle()
        rule.onNodeWithText("App guide").assertIsNotDisplayed()
        rule.runOnIdle { shown = false }
        rule.runOnIdle { shown = true }
        rule.onNodeWithText("App guide").assertIsDisplayed()
    }
}
