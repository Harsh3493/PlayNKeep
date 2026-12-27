package app.tubenest.ui.tube

import app.tubenest.ui.siteGlass
import app.tubenest.ui.LocalGlass
import androidx.compose.runtime.remember
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val Red = Color(0xFFFF0033)

private val Dark = darkColorScheme(
    primary = Color(0xFFF1F1F1), onPrimary = Color(0xFF0F0F0F), background = Color(0xFF0F0F0F), onBackground = Color(0xFFF1F1F1), surface = Color(0xFF0F0F0F), onSurface = Color(0xFFF1F1F1),
    onSurfaceVariant = Color(0xFFAAAAAA), surfaceVariant = Color(0xFF272727), surfaceContainer = Color(0xFF212121), surfaceContainerLow = Color(0xFF212121), surfaceContainerHigh = Color(0xFF272727), surfaceContainerHighest = Color(0xFF3F3F3F),
    outline = Color(0xFF717171), outlineVariant = Color(0xFF3F3F3F), secondaryContainer = Color(0xFF3F3F3F), onSecondaryContainer = Color(0xFFF1F1F1), error = Color(0xFFFF8983),
    primaryContainer = Color(0xFF5C5C5C), onPrimaryContainer = Color.White,
)
private val Light = lightColorScheme(
    primary = Color(0xFF0F0F0F), onPrimary = Color.White, background = Color.White, onBackground = Color(0xFF0F0F0F), surface = Color.White, onSurface = Color(0xFF0F0F0F),
    onSurfaceVariant = Color(0xFF606060), surfaceVariant = Color(0xFFF2F2F2), surfaceContainer = Color.White, surfaceContainerLow = Color.White, surfaceContainerHigh = Color(0xFFF2F2F2), surfaceContainerHighest = Color(0xFFE5E5E5),
    outline = Color(0xFF909090), outlineVariant = Color(0xFFE5E5E5), secondaryContainer = Color(0xFFE5E5E5), onSecondaryContainer = Color(0xFF0F0F0F), error = Color(0xFFC00000),
    primaryContainer = Color(0xFFDCDCDC), onPrimaryContainer = Color(0xFF0F0F0F),
)

// The phone's own font, as in YouTube.
private val Type = Typography(
    titleLarge = TextStyle(fontSize = 19.sp, lineHeight = 25.sp, fontWeight = FontWeight.Bold), titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold), titleSmall = TextStyle(fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 22.sp), bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp), bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium), labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium), labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium),
)

fun tubeScheme(dark: Boolean, glass: Boolean) = (if (dark) Dark else Light).let { if (glass) siteGlass(it) else it }

/** YouTube's look, dark or light like the rest of the app. */
@Composable
fun TubeTheme(dark: Boolean = MaterialTheme.colorScheme.background.luminance() < 0.5f, content: @Composable () -> Unit) = MaterialTheme(LocalGlass.current.let { remember(dark, it) { tubeScheme(dark, it) } }, typography = Type) {
    // Text without a colour of its own follows the surface it is on, and there is none in between.
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface, content = content)
}
