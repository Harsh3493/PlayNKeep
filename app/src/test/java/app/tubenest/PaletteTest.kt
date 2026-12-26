package app.tubenest

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import app.tubenest.data.ColorTheme
import app.tubenest.ui.palette
import org.junit.Assert.*
import org.junit.Test

class PaletteTest {
    private fun contrast(a: Color, b: Color): Double {
        val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (hi + 0.05) / (lo + 0.05)
    }
    private fun check(name: String, min: Double, a: Color, b: Color) = assertTrue("$name is ${contrast(a, b)}", contrast(a, b) >= min)

    @Test fun everyThemeIsReadableInLightAndDark() {
        ColorTheme.entries.filter { it != ColorTheme.WALLPAPER }.forEach { t ->
            val p = palette(t)
            p.button.forEach { check("$t button", 4.0, Color.White, it) }
            listOf("dark" to p.dark, "light" to p.light).forEach { (mode, c) ->
                check("$t $mode primary", 4.5, c.primary, c.background)
                check("$t $mode primary on card", 4.5, c.primary, c.surfaceContainerLow)
                check("$t $mode on primary", 4.5, c.onPrimary, c.primary)
                check("$t $mode container", 4.5, c.onPrimaryContainer, c.primaryContainer)
                check("$t $mode text", 7.0, c.onSurface, c.background)
                check("$t $mode quiet text", 4.5, c.onSurfaceVariant, c.surfaceContainerHighest)
            }
        }
    }

    @Test fun themesLookDifferent() {
        val p = ColorTheme.entries.filter { it != ColorTheme.WALLPAPER }.map { palette(it).dark.primary }
        assertEquals(p.size, p.toSet().size)
    }
}
