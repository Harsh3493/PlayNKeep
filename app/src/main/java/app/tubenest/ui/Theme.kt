package app.tubenest.ui

import android.app.Activity
import androidx.activity.compose.LocalActivity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import app.tubenest.R
import app.tubenest.data.AppSettings
import app.tubenest.data.ColorTheme
import app.tubenest.data.ThemeMode

/** Gradients of the chosen colour theme. */
class Brushes(val button: Brush, val bright: Brush, val glow: List<Color>)

val LocalBrushes = staticCompositionLocalOf { palette(ColorTheme.EMBER).brushes() }

private fun Palette.brushes() = Brushes(Brush.linearGradient(button), Brush.linearGradient(bright), bright)

val wallpaperColors = Build.VERSION.SDK_INT >= 31

internal val Dark = darkColorScheme(
    primary = Color(0xFFFF8B6E), onPrimary = Color(0xFF2B0A03),
    primaryContainer = Color(0xFF4A1C12), onPrimaryContainer = Color(0xFFFFDBD1),
    secondary = Color(0xFF7ADBB4), onSecondary = Color(0xFF00382A),
    secondaryContainer = Color(0xFF123D30), onSecondaryContainer = Color(0xFFB9F2DA),
    background = Color(0xFF0E0F12), onBackground = Color(0xFFF1EEEA),
    surface = Color(0xFF0E0F12), onSurface = Color(0xFFF1EEEA),
    surfaceVariant = Color(0xFF24262C), onSurfaceVariant = Color(0xFFB4B1AC),
    surfaceContainerLowest = Color(0xFF0A0B0D), surfaceContainerLow = Color(0xFF15171B),
    surfaceContainer = Color(0xFF191B20), surfaceContainerHigh = Color(0xFF202329), surfaceContainerHighest = Color(0xFF292C33),
    outline = Color(0xFF7C7974), outlineVariant = Color(0xFF2E3138),
    error = Color(0xFFFFB3AE), onError = Color(0xFF5F0B10),
    errorContainer = Color(0xFF4B1518), onErrorContainer = Color(0xFFFFDAD7),
)

internal val Light = lightColorScheme(
    primary = Color(0xFFBF3518), onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE1D8), onPrimaryContainer = Color(0xFF5A1405),
    secondary = Color(0xFF0C6B50), onSecondary = Color.White,
    secondaryContainer = Color(0xFFCDF3E3), onSecondaryContainer = Color(0xFF00382A),
    background = Color(0xFFFBF8F5), onBackground = Color(0xFF1B1A19),
    surface = Color(0xFFFBF8F5), onSurface = Color(0xFF1B1A19),
    surfaceVariant = Color(0xFFEDE7E1), onSurfaceVariant = Color(0xFF5E5954),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFF5F0EB), surfaceContainerHigh = Color(0xFFEFE9E3), surfaceContainerHighest = Color(0xFFE8E1DA),
    outline = Color(0xFF8A847D), outlineVariant = Color(0xFFE3DCD5),
    error = Color(0xFFB3261E), onError = Color.White,
    errorContainer = Color(0xFFFFE0DD), onErrorContainer = Color(0xFF5F0B10),
)

@OptIn(ExperimentalTextApi::class)
private val Manrope = FontFamily(
    listOf(400, 500, 600, 700, 800).map {
        Font(R.font.manrope, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it)))
    },
)

private fun style(size: Int, line: Int, weight: Int, spacing: Double = 0.0) =
    TextStyle(fontFamily = Manrope, fontSize = size.sp, lineHeight = line.sp, fontWeight = FontWeight(weight), letterSpacing = spacing.sp)

private val Type = Typography(
    displaySmall = style(34, 40, 800, -0.8),
    headlineLarge = style(30, 36, 800, -0.6),
    headlineMedium = style(26, 32, 800, -0.5),
    headlineSmall = style(22, 28, 700, -0.3),
    titleLarge = style(20, 26, 700, -0.2),
    titleMedium = style(16, 22, 700),
    titleSmall = style(14, 20, 700),
    bodyLarge = style(16, 24, 500),
    bodyMedium = style(14, 20, 500),
    bodySmall = style(13, 18, 500),
    labelLarge = style(15, 20, 700),
    labelMedium = style(13, 18, 600),
    labelSmall = style(12, 16, 600),
)

/** Digits that keep their width, so counters don't wobble. */
fun TextStyle.tabular() = copy(fontFeatureSettings = "tnum")

@Composable
fun TubeNestTheme(settings: AppSettings, content: @Composable () -> Unit) {
    val dark = when (settings.theme) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val view = LocalView.current
    val window = LocalActivity.current?.window
    // Not for every changed setting: YouTube's screens choose their own colour over this one.
    if (window != null) DisposableEffect(window, dark) {
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
        onDispose {}
    }
    val d = LocalDensity.current
    val density = if (settings.largeControls) Density(d.density * 1.2f, d.fontScale) else d
    val context = LocalContext.current
    val (scheme, brushes) = remember(settings.colors, dark, context) {
        if (settings.colors == ColorTheme.WALLPAPER && Build.VERSION.SDK_INT >= 31) {
            val light = dynamicLightColorScheme(context)
            // The light scheme's main colour is the dark enough one for white text, in both modes.
            (if (dark) dynamicDarkColorScheme(context) else light) to
                Brushes(Brush.linearGradient(listOf(light.primary, light.primary)), Brush.linearGradient(listOf(light.inversePrimary, light.primary)), listOf(light.inversePrimary, light.primary, light.tertiary))
        } else palette(settings.colors).let { (if (dark) it.dark else it.light) to it.brushes() }
    }
    CompositionLocalProvider(LocalDensity provides density, LocalBrushes provides brushes, LocalGlass provides settings.glass) {
        MaterialTheme(
            colorScheme = if (settings.glass) remember(scheme) { glassScheme(scheme) } else scheme,
            typography = Type,
            shapes = Shapes(
                small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(18.dp),
                large = RoundedCornerShape(24.dp), extraLarge = RoundedCornerShape(32.dp),
            ),
            content = content,
        )
    }
}

/** Asks the display for its fastest mode (120 Hz on this phone); some makers cap unknown apps at 60. */
fun Activity.useFastestRefreshRate() {
    @Suppress("DEPRECATION") val display = windowManager.defaultDisplay
    val now = display.mode
    val best = display.supportedModes
        .filter { it.physicalWidth == now.physicalWidth && it.physicalHeight == now.physicalHeight }
        .maxByOrNull { it.refreshRate } ?: return
    window.attributes = window.attributes.apply { preferredDisplayModeId = best.modeId }
}
