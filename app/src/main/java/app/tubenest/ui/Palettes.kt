package app.tubenest.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import app.tubenest.data.ColorTheme

/** One colour theme. [button] sits behind white text, [bright] is for art and progress, never behind text. */
class Palette(val button: List<Color>, val bright: List<Color>, val dark: ColorScheme, val light: ColorScheme)

private class Accent(val main: Long, val on: Long, val container: Long, val onContainer: Long)

/** [tint] colours the greys a little, so the whole screen belongs to the theme and not only the buttons. */
private fun build(tint: Long, button: List<Long>, bright: List<Long>, dark: Accent, light: Accent): Palette {
    fun ColorScheme.with(a: Accent, amount: Float): ColorScheme {
        // The base greys are slightly warm, which suits Ember only.
        fun Color.t() = ((red + green + blue) / 3).let { g -> lerp(Color(g, g, g), Color(tint), amount) }
        return copy(
            primary = Color(a.main), onPrimary = Color(a.on), primaryContainer = Color(a.container), onPrimaryContainer = Color(a.onContainer),
            background = background.t(), surface = surface.t(), surfaceVariant = surfaceVariant.t(),
            surfaceContainerLowest = surfaceContainerLowest.t(), surfaceContainerLow = surfaceContainerLow.t(), surfaceContainer = surfaceContainer.t(),
            surfaceContainerHigh = surfaceContainerHigh.t(), surfaceContainerHighest = surfaceContainerHighest.t(), outlineVariant = outlineVariant.t(),
        )
    }
    return Palette(button.map { Color(it) }, bright.map { Color(it) }, Dark.with(dark, 0.06f), Light.with(light, 0.05f))
}

private const val WHITE = 0xFFFFFFFF

private val palettes = mapOf(
    ColorTheme.EMBER to Palette(
        listOf(Color(0xFFE2452A), Color(0xFFC9264C)), listOf(Color(0xFFFF9A4D), Color(0xFFFF5A3D), Color(0xFFD92B52)), Dark, Light,
    ),
    ColorTheme.OCEAN to build(
        0xFF2F6FE0, listOf(0xFF1B6FD0, 0xFF2A4FBE), listOf(0xFF5CC8FF, 0xFF3B8CFF, 0xFF2F55D4),
        Accent(0xFF8FC2FF, 0xFF00264D, 0xFF0F3157, 0xFFD3E6FF), Accent(0xFF1A5FB4, WHITE, 0xFFD9E8FF, 0xFF062B5C),
    ),
    ColorTheme.FOREST to build(
        0xFF2FA866, listOf(0xFF1C7A4A, 0xFF0F6B5C), listOf(0xFF9BE07A, 0xFF2FBF71, 0xFF0E8F74),
        Accent(0xFF7EDBA0, 0xFF003919, 0xFF134028, 0xFFC4F4D3), Accent(0xFF17693F, WHITE, 0xFFD2F3DD, 0xFF04381C),
    ),
    ColorTheme.VIOLET to build(
        0xFF8A5CF0, listOf(0xFF7A4BD6, 0xFF9A35B8), listOf(0xFFC49BFF, 0xFF8F63F4, 0xFFB544D0),
        Accent(0xFFCDB2FF, 0xFF2F0F66, 0xFF3B2468, 0xFFEADDFF), Accent(0xFF6A3CC4, WHITE, 0xFFEBDFFF, 0xFF2C0F66),
    ),
    ColorTheme.ROSE to build(
        0xFFE0508A, listOf(0xFFD02F74, 0xFFA8286E), listOf(0xFFFFA8C6, 0xFFF2588F, 0xFFC9337F),
        Accent(0xFFFF9DC0, 0xFF4A0A28, 0xFF541C38, 0xFFFFD9E5), Accent(0xFFB3265F, WHITE, 0xFFFFDDE8, 0xFF550A2B),
    ),
    ColorTheme.GOLD to build(
        0xFFE0A030, listOf(0xFF9A6000, 0xFF8A4B10), listOf(0xFFFFD866, 0xFFFFB02E, 0xFFE07A1B),
        Accent(0xFFFFC861, 0xFF3A2600, 0xFF473109, 0xFFFFE7B8), Accent(0xFF875300, WHITE, 0xFFFFE9C2, 0xFF3F2600),
    ),
    ColorTheme.GRAPHITE to build(
        0xFF7A8394, listOf(0xFF515A6B, 0xFF3A4150), listOf(0xFFC9CFDA, 0xFF98A1B2, 0xFF6A7385),
        Accent(0xFFC9CFDA, 0xFF1E232C, 0xFF323843, 0xFFE6EAF2), Accent(0xFF454C5A, WHITE, 0xFFE2E6EE, 0xFF1B2029),
    ),
)

/** Wallpaper colours come from Android at run time, so here that choice falls back to the first theme. */
fun palette(theme: ColorTheme): Palette = palettes[theme] ?: palettes.getValue(ColorTheme.EMBER)
