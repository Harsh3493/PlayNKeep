package app.tubenest.ui.music

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Where the parts of the song's page are, in a window of [width] and [height] that is free from [top] to [under].
 * Upright as on a phone; with the cover beside the buttons where the window is [sideways]; with a small cover beside the title where it is too low for a large one.
 */
data class SongShape(val width: Dp, val height: Dp, val top: Dp, val under: Dp) {
    val sideways = width > height * 1.1f && width >= 480.dp
    private val free = height - top - under
    val low = !sideways && free < 510.dp
    /** The buttons stay in their place while the queue comes up over them, because there is no room for both. */
    val still = sideways || low
    /** What the closed queue shows. */
    val peek = if (still && height < 600.dp) 56.dp else 84.dp
    /** The part of the window that the cover has for itself. */
    val half = if (sideways) width * 0.44f else width
    /** Upright it is as wide as YouTube Music has it, but smaller on short screens, where the buttons need the room. */
    val cover = when {
        sideways -> minOf(half - 48.dp, free - peek - 60.dp, 528.dp).coerceAtLeast(96.dp)
        low -> 48.dp
        else -> minOf(width - 56.dp, height - 484.dp, 528.dp).coerceAtLeast(120.dp)
    }
    val coverX = if (low) 20.dp else (half - cover) / 2
    private val closed = height - under - peek
    private val panel = top + if (sideways) 8.dp else 48.dp
    /** Too low even for the pills. What they do is in the menu as well. */
    val bare = still && closed - panel < 230.dp
    /** Room that is left over beside title, buttons and controls when they stay in place. */
    private val spare = (closed - panel - if (bare) 190.dp else 230.dp).coerceAtLeast(0.dp)
    private val gap = (spare / 3).coerceAtMost(24.dp)
    val title = panel + (spare - gap * 2) / 2
    val coverY = when { sideways -> top + 48.dp + ((closed - top - 48.dp - cover) / 2).coerceAtLeast(0.dp); low -> title + 2.dp; else -> top + 64.dp }
    val marks = title + 70.dp + gap
    val controls = if (bare) marks else marks + 40.dp + gap
}
