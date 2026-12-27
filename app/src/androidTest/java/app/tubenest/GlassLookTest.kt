package app.tubenest

import android.os.Build
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.tubenest.data.AppSettings
import app.tubenest.ui.GlassBar
import app.tubenest.ui.Screen
import app.tubenest.ui.TubeNestTheme
import app.tubenest.ui.glass
import app.tubenest.ui.glassSource
import app.tubenest.ui.rememberGlassSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GlassLookTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun choiceIsRemembered() = runBlocking {
        val settings = App.of(InstrumentationRegistry.getInstrumentation().targetContext).settings
        val before = settings.flow.first().glass
        settings.setGlass(!before)
        assertEquals(!before, settings.flow.first().glass)
        settings.setGlass(before)
    }

    @Test fun eachSiteHasItsOwnChoice() = runBlocking {
        val settings = App.of(InstrumentationRegistry.getInstrumentation().targetContext).settings
        val before = settings.flow.first()
        settings.setGlassVideo(true); settings.setGlassMusic(false)
        settings.flow.first().let { assertTrue(it.glassVideo && !it.glassMusic && it.glass == before.glass) }
        settings.setGlassVideo(before.glassVideo); settings.setGlassMusic(before.glassMusic)
    }

    /** The left half of the page is red and the right half blue; the glass lies across both, and must follow when they swap. */
    @Test fun showsWhatIsBehindItAndFollowsChanges() {
        assumeTrue(Build.VERSION.SDK_INT >= 31)
        var left by mutableStateOf(Color.Red)
        var right by mutableStateOf(Color.Blue)
        rule.setContent {
            TubeNestTheme(AppSettings(glass = true)) {
                val source = rememberGlassSource()
                Box(Modifier.size(300.dp)) {
                    Canvas(Modifier.fillMaxSize().glassSource(source)) {
                        drawRect(left, size = Size(size.width / 2, size.height))
                        drawRect(right, Offset(size.width / 2, 0f), Size(size.width / 2, size.height))
                    }
                    Box(Modifier.offset(50.dp, 100.dp).size(200.dp, 70.dp).glass(source, 35.dp).testTag("glass"))
                }
            }
        }
        fun side(part: Float) = rule.onNodeWithTag("glass").captureToImage().toPixelMap().let { it[(it.width * part).toInt(), it.height / 2] }
        assertTrue("${side(.25f)}", side(.25f).let { it.red > it.blue + 0.1f })
        assertTrue("${side(.75f)}", side(.75f).let { it.blue > it.red + 0.1f })
        left = Color.Blue; right = Color.Red
        rule.waitForIdle()
        assertTrue("${side(.25f)}", side(.25f).let { it.blue > it.red + 0.1f })
    }

    @Test fun barWorksByTapAndBySliding() {
        var at by mutableStateOf(Screen.HOME)
        var changes by mutableIntStateOf(0)
        rule.setContent {
            TubeNestTheme(AppSettings(glass = true)) {
                val source = rememberGlassSource()
                Box(Modifier.size(360.dp, 100.dp)) {
                    Canvas(Modifier.fillMaxSize().glassSource(source)) { drawRect(Color.Gray) }
                    GlassBar(at, source, Modifier.testTag("bar")) { at = it; changes++ }
                }
            }
        }
        rule.onNodeWithText("Downloads", useUnmergedTree = false).performClick()
        rule.waitForIdle()
        assertEquals(Screen.LIBRARY, at)
        rule.onNodeWithTag("bar").performTouchInput {
            down(Offset(width * .5f, centerY))
            repeat(10) { moveBy(Offset(width * .034f, 0f)) }
            up()
        }
        rule.waitForIdle()
        assertEquals(Screen.SETTINGS, at)
        assertEquals(2, changes)
        rule.onNodeWithText("Settings").assertIsSelected()
    }
}
