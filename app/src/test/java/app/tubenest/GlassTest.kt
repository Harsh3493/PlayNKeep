package app.tubenest

import androidx.compose.material3.ColorScheme
import app.tubenest.ui.music.musicScheme
import app.tubenest.ui.tube.tubeScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import app.tubenest.data.AppSettings
import app.tubenest.data.ColorTheme
import app.tubenest.ui.glassTint
import app.tubenest.ui.palette
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GlassTest {
    private fun contrast(a: Color, b: Color): Float {
        val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (hi + 0.05f) / (lo + 0.05f)
    }

    @Test fun offUntilTheUserWantsIt() = AppSettings().run { assertFalse(glass || glassVideo || glassMusic) }

    /** Any video thumbnail can end up behind the bar, from pure black to pure white. */
    @Test fun textOnGlassStaysReadableOverAnything() {
        for (t in ColorTheme.entries) for (scheme in listOf(palette(t).light, palette(t).dark)) readable("$t", scheme)
        for (dark in listOf(true, false)) readable("YouTube, dark $dark", tubeScheme(dark, true))
        readable("Music", musicScheme(true))
    }

    private fun readable(t: String, scheme: ColorScheme) {
        for (behind in listOf(Color.Black, Color.White)) {
            val glass = glassTint(scheme)
            assertTrue("$t must stay see-through", glass.alpha <= 0.75f)
            val r = contrast(scheme.onSurface, glass.compositeOver(behind))
            assertTrue("$t over $behind: $r", r >= 4.5f)
        }
    }
}
