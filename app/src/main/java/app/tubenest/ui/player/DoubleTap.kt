package app.tubenest.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import app.tubenest.watch.Watch
import kotlin.math.abs

/** Two taps on the left or the right half of a song's cover skip 10 seconds; every further tap skips 10 more. */
@Composable
fun DoubleTap(watch: Watch, modifier: Modifier = Modifier) {
    var skipped by remember { mutableIntStateOf(0) }
    var at by remember { mutableLongStateOf(0L) }
    val run = remember { Animatable(0f) }
    LaunchedEffect(at) {
        if (at == 0L) return@LaunchedEffect
        run.snapTo(0f)
        run.animateTo(1f, tween(750, easing = LinearEasing))
        skipped = 0
    }
    Box(modifier.clip(RoundedCornerShape(12.dp)).testTag("doubleTap").pointerInput(Unit) {
        fun skip(x: Float) {
            val p = watch.playing.value ?: return
            val by = if (x < size.width / 2f) -10 else 10
            skipped = if (skipped != 0 && (skipped > 0) == (by > 0)) skipped + by else by
            at = System.nanoTime()
            watch.seek((p.positionMs + by * 1000L).coerceIn(0, if (p.durationMs > 0) p.durationMs else Long.MAX_VALUE))
        }
        detectTapGestures(onDoubleTap = { skip(it.x) }, onTap = { if (skipped != 0) skip(it.x) })
    }) {
        if (skipped == 0) return@Box
        val on = skipped > 0
        // A dark half circle, so that the white can be read on every cover.
        Canvas(Modifier.fillMaxSize()) {
            val round = size.height * 1.1f
            val edge = if (on) size.width * 0.56f + round else size.width * 0.44f - round
            drawCircle(Color.Black.copy(alpha = 0.5f * (1f - (run.value - 0.8f).coerceAtLeast(0f) * 5f)), round, Offset(edge, size.height / 2))
        }
        Column(Modifier.align(if (on) Alignment.CenterEnd else Alignment.CenterStart).fillMaxHeight().fillMaxWidth(0.44f), Arrangement.Center, Alignment.CenterHorizontally) {
            Canvas(Modifier.size(44.dp, 16.dp)) {
                val wide = size.width / 3
                for (n in 0..2) {
                    // One after the other lights up, in the direction of the skip.
                    val light = 1f - (abs(run.value * 4f - 0.5f - n) / 1.6f).coerceAtMost(0.75f)
                    val x = if (on) n * wide else size.width - n * wide
                    val tip = if (on) x + wide else x - wide
                    drawPath(Path().apply { moveTo(x, 0f); lineTo(tip, size.height / 2); lineTo(x, size.height); close() }, Color.White.copy(alpha = light))
                }
            }
            Text("${abs(skipped)} seconds", Modifier.padding(top = 8.dp), Color.White, style = MaterialTheme.typography.labelLarge)
        }
    }
}
