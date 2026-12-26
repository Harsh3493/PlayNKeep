package app.tubenest

import app.tubenest.ui.music.shadeOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShadeTest {
    private fun of(vararg colours: Long) = shadeOf(IntArray(100) { colours[it % colours.size].toInt() })

    @Test fun takesTheStrongestColourAndDarkensIt() {
        val red = of(0xFFE01010, 0xFFE01010, 0xFFDDDDDD)
        assertTrue("red", red.red > red.green * 2 && red.red > red.blue * 2)
        assertTrue("dark enough for white text", red.red < 0.3f)
        val blue = of(0xFF1040E0)
        assertTrue("blue", blue.blue > blue.red * 2)
    }

    @Test fun greyCoversGiveGrey() {
        val grey = of(0xFF000000, 0xFFFFFFFF, 0xFF808080)
        assertEquals(grey.red, grey.blue, 0.01f)
    }
}
