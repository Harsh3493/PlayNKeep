package app.tubenest.ui

import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlin.math.abs

private const val MOVE_MS = 340
private val Smooth = CubicBezierEasing(0.2f, 0f, 0f, 1f)

private class Pop

/** Calls [onMove] with how far the finger has gone, as a part of [width]. */
suspend fun Flow<BackEventCompat>.travel(width: Int, onMove: suspend (Float) -> Unit) {
    var start = Float.NaN
    collect { e ->
        if (start.isNaN()) start = e.touchX
        val moved = abs(e.touchX - start) / width.coerceAtLeast(1)
        onMove((if (moved.isNaN()) e.progress else moved).coerceIn(0f, 1f)) // no position when it isn't a swipe
    }
}

/**
 * Slides between pages the way Android's own Settings does. A page that has a [previous] one comes in from the right
 * and leaves to the right, staying under the finger; the page below moves a little and is dimmed. Tabs, which have no
 * [previous], only shift slightly. With no [previous], back belongs to Android, which closes the app.
 */
@Composable
fun BackPages(page: Int, previous: Int?, onBack: () -> Unit, modifier: Modifier = Modifier, content: @Composable (Int) -> Unit) {
    val seek = remember { SeekableTransitionState(page) }
    val transition = rememberTransition(seek, "pages")
    val width = LocalWindowInfo.current.containerSize.width
    var pop by remember { mutableStateOf<Pop?>(null) }
    var cancelled by remember { mutableIntStateOf(0) }

    @Suppress("NoCollectCallFound") // travel() collects
    PredictiveBackHandler(previous != null) { drag ->
        pop = Pop()
        try {
            drag.travel(width) { if (previous != null) seek.seekTo(it, previous) }
            onBack()
        } catch (e: CancellationException) {
            cancelled++
            throw e
        }
    }
    LaunchedEffect(page, cancelled) {
        val mine = pop
        if (seek.currentState != page) {
            if (mine != null) seek.animateTo(page, tween(MOVE_MS, easing = Smooth)) else seek.animateTo(page)
        } else if (seek.targetState != page) {
            // Let go early: play the drag backwards.
            animate(seek.fraction, 0f, animationSpec = tween(220, easing = Smooth)) { value, _ ->
                launch { if (value > 0f) seek.seekTo(value) else seek.snapTo(page) }
            }
        }
        if (pop === mine) pop = null
    }

    var at by remember { mutableStateOf(Offset.Zero) }
    transition.AnimatedContent(
        modifier.onGloballyPositioned { at = it.positionInRoot() },
        transitionSpec = {
            val even = tween<IntOffset>(MOVE_MS, easing = LinearEasing) // so the page stays exactly under the finger
            val move = tween<IntOffset>(MOVE_MS, easing = Smooth)
            when {
                pop != null -> (slideInHorizontally(even) { -it / 4 } togetherWith slideOutHorizontally(even) { it }).apply { targetContentZIndex = -1f }
                previous != null -> slideInHorizontally(move) { it } togetherWith slideOutHorizontally(move) { -it / 4 }
                else -> {
                    val dir = if (targetState > initialState) 1 else -1
                    (slideInHorizontally(move) { dir * it / 9 } + fadeIn(tween(170))) togetherWith slideOutHorizontally(move) { -dir * it / 9 }
                }
            }
        },
    ) { p ->
        val shade by this.transition.animateFloat({ tween(MOVE_MS, easing = LinearEasing) }, "shade") {
            val below = if (pop != null) EnterExitState.PreEnter else if (previous != null) EnterExitState.PostExit else null
            if (it == below) 1f else 0f
        }
        // Solid pages, so the two never show through each other while they move.
        Box(
            Modifier.fillMaxSize().wash { at }.drawWithContent {
                drawContent()
                if (shade > 0f) drawRect(Color.Black, alpha = 0.4f * shade)
            },
        ) { content(p) }
    }
}

/** 0 at rest, following the finger up to 1. [onBack] runs when the gesture is completed, while this carries on to 1. */
@Composable
fun backProgress(enabled: Boolean = true, onBack: () -> Unit): Animatable<Float, AnimationVector1D> {
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val width = LocalWindowInfo.current.containerSize.width
    @Suppress("NoCollectCallFound") // travel() collects
    PredictiveBackHandler(enabled) { drag ->
        try {
            drag.travel(width) { progress.snapTo(it) }
            onBack()
            scope.launch { progress.animateTo(1f, tween(260, easing = Smooth)) }
        } catch (e: CancellationException) {
            scope.launch { progress.animateTo(0f, tween(220, easing = Smooth)) }
            throw e
        }
    }
    return progress
}

/** Confirmation that fades away under a back gesture. */
@Composable
fun BackDialog(onClose: () -> Unit, title: String, text: String, confirm: @Composable () -> Unit, dismiss: @Composable () -> Unit) {
    var progress by remember { mutableStateOf<Animatable<Float, AnimationVector1D>?>(null) }
    var solid by remember { mutableFloatStateOf(1f) }
    AlertDialog(
        onDismissRequest = onClose,
        modifier = Modifier.graphicsLayer {
            alpha = 1f - 0.6f * (progress?.value ?: 0f)
        },
        title = {
            progress = backProgress(onBack = onClose) // in here, because the dialog is a window with its own back handling
            blurBehind().let { SideEffect { solid = maxOf(it, 0.86f) } }
            Text(title)
        },
        text = { Text(text) }, confirmButton = confirm, dismissButton = dismiss, containerColor = AlertDialogDefaults.containerColor.copy(alpha = solid),
    )
}
