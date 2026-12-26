package app.tubenest.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tubenest.core.formatDuration
import app.tubenest.data.DownloadItem
import app.tubenest.data.Kind
import app.tubenest.data.Status
import app.tubenest.download.DownloadQueue
import coil3.compose.AsyncImage

/** Click that also gives a little under the finger. */
fun Modifier.pressable(shape: Shape, enabled: Boolean = true, role: Role = Role.Button, onClick: () -> Unit): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium), label = "press")
    graphicsLayer { scaleX = scale; scaleY = scale }
        .clip(shape)
        .clickable(source, ripple(), enabled, role = role, onClick = onClick)
}

/** The brand mark: a play triangle turned down, landing in a nest. [drop] runs 0 (high) to 1 (landed). */
@Composable
fun BrandMark(modifier: Modifier = Modifier, color: Color = Color.White, drop: () -> Float = { 1f }) {
    Canvas(modifier) {
        val u = size.minDimension / 56f
        val ox = -26f * u
        val nest = Path().apply { moveTo(33 * u, 57 * u); cubicTo(35.5f * u, 81 * u, 72.5f * u, 81 * u, 75 * u, 57 * u) }
        val tri = Path().apply { moveTo(41 * u, 34.5f * u); lineTo(67 * u, 34.5f * u); lineTo(54 * u, 55 * u); close() }
        translate(ox, ox) {
            drawPath(nest, color, style = Stroke(6.5f * u, cap = StrokeCap.Round))
            val d = drop()
            translate(0f, (d - 1f) * 22 * u) {
                val c = color.copy(alpha = color.alpha * (d * 2.5f).coerceIn(0f, 1f))
                drawPath(tri, c, style = Fill)
                drawPath(tri, c, style = Stroke(7 * u, join = StrokeJoin.Round))
            }
        }
    }
}

@Composable
fun BrandTile(size: Dp, modifier: Modifier = Modifier, drop: () -> Float = { 1f }) {
    val brushes = LocalBrushes.current
    Box(modifier.size(size).background(brushes.bright, RoundedCornerShape(size * 0.28f)), Alignment.Center) {
        BrandMark(Modifier.size(size * 0.56f), drop = drop)
    }
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true) {
    val brushes = LocalBrushes.current
    val shape = if (LocalGlass.current) CircleShape else RoundedCornerShape(20.dp)
    val c = MaterialTheme.colorScheme
    Row(
        modifier.pressable(shape, enabled, onClick = onClick)
            .then(if (enabled) Modifier.background(brushes.button) else Modifier.background(c.surfaceContainerHighest)).rim(shape, 0.6f)
            .defaultMinSize(minHeight = 58.dp).padding(horizontal = 24.dp, vertical = 12.dp),
        Arrangement.Center, Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(LocalContentColor provides if (enabled) Color.White else c.onSurfaceVariant) {
            if (icon != null) { Icon(icon, null, Modifier.size(22.dp)); Spacer(Modifier.width(10.dp)) }
            Text(text, style = MaterialTheme.typography.titleMedium.tabular())
        }
    }
}

@Composable
fun QuietButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true) {
    val shape = if (LocalGlass.current) CircleShape else RoundedCornerShape(16.dp)
    Row(
        modifier.pressable(shape, enabled, onClick = onClick).background(MaterialTheme.colorScheme.surfaceContainerHighest).rim(shape)
            .defaultMinSize(minHeight = 48.dp).padding(horizontal = 18.dp, vertical = 10.dp),
        Arrangement.Center, Alignment.CenterVertically,
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun RoundIconButton(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, filled: Boolean = true) {
    Box(
        modifier.size(48.dp).pressable(CircleShape, onClick = onClick)
            .then(if (filled) Modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest).rim(CircleShape) else Modifier),
        Alignment.Center,
    ) { Icon(icon, label, Modifier.size(22.dp)) }
}

/** Sliding two- or three-way switch. */
@Composable
fun <T> Segmented(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier, icon: ((T) -> ImageVector)? = null) {
    if (LocalGlass.current) return GlassSegmented(options, selected, label, onSelect, modifier, icon)
    val c = MaterialTheme.colorScheme
    val index by animateFloatAsState(options.indexOf(selected).toFloat(), spring(0.8f, Spring.StiffnessMediumLow), label = "segment")
    Row(
        modifier.background(c.surfaceContainerHighest, RoundedCornerShape(18.dp)).padding(4.dp).drawBehind {
            val w = size.width / options.size
            drawRoundRect(c.surface, Offset(w * index, 0f), size.copy(width = w), androidx.compose.ui.geometry.CornerRadius(14.dp.toPx()))
        },
    ) {
        options.forEach { o ->
            val on = o == selected
            Row(
                Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).selectable(on, role = Role.RadioButton) { onSelect(o) }
                    .defaultMinSize(minHeight = 48.dp).padding(horizontal = 6.dp),
                Arrangement.Center, Alignment.CenterVertically,
            ) {
                val tint = if (on) c.onSurface else c.onSurfaceVariant
                if (icon != null) { Icon(icon(o), null, Modifier.size(18.dp), tint); Spacer(Modifier.width(8.dp)) }
                Text(label(o), color = tint, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun Thumb(item: DownloadItem, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val model: Any? = remember(item.id, item.status) { if (item.status == Status.DONE) DownloadQueue.thumbFile(context, item.id).takeIf { it.exists() } ?: item.thumbnail else item.thumbnail }
    ThumbBox(model, modifier) {
        if (item.durationSec > 0) DurationChip(item.durationSec, Modifier.align(Alignment.BottomEnd))
        Icon(
            if (item.kind == Kind.AUDIO) Icons.Rounded.MusicNote else Icons.Rounded.PlayArrow, null,
            Modifier.align(Alignment.TopStart).padding(5.dp).background(Color(0xB3000000), CircleShape).padding(3.dp).size(13.dp), Color.White,
        )
    }
}

@Composable
fun ThumbBox(model: Any?, modifier: Modifier = Modifier, overlay: @Composable BoxScope.() -> Unit = {}) {
    Box(modifier.aspectRatio(16 / 9f).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
        AsyncImage(model, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        overlay()
    }
}

@Composable
fun DurationChip(sec: Long, modifier: Modifier = Modifier) {
    Text(
        formatDuration(sec), modifier.padding(5.dp).background(Color(0xCC000000), RoundedCornerShape(7.dp)).padding(horizontal = 6.dp, vertical = 1.dp),
        Color.White, style = MaterialTheme.typography.labelSmall.tabular(),
    )
}

/** Placeholder block with a slow light passing over it. */
@Composable
fun Skeleton(modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(14.dp)) {
    val c = MaterialTheme.colorScheme
    val x by rememberInfiniteTransition(label = "skeleton").animateFloat(-1f, 2f, infiniteRepeatable(tween(1300, easing = LinearEasing), RepeatMode.Restart), label = "x")
    Box(
        modifier.clip(shape).drawBehind {
            drawRect(c.surfaceContainerHighest)
            drawRect(Brush.linearGradient(listOf(Color.Transparent, c.onSurface.copy(alpha = 0.08f), Color.Transparent), Offset(size.width * x, 0f), Offset(size.width * (x + 0.6f), size.height)))
        },
    )
}

@Composable
fun Modifier.card(): Modifier = clip(MaterialTheme.shapes.large)
    .background(MaterialTheme.colorScheme.surfaceContainerLow)
    .then(if (LocalGlass.current) Modifier.rim(MaterialTheme.shapes.large) else Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), MaterialTheme.shapes.large))
