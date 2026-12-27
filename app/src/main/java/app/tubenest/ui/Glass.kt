package app.tubenest.ui

import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.SideEffect
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SheetState
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import kotlinx.coroutines.delay
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.view.Window
import android.view.WindowManager
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** Whether the user turned Liquid Glass on. As with Apple's, only what floats is real glass; content sits on calm, clear panels. */
val LocalGlass = staticCompositionLocalOf { false }

/** The page as drawn, for glass lying over it to look through. */
@Stable
class GlassSource(internal val layer: GraphicsLayer) {
    internal var at by mutableStateOf(Offset.Zero)
}

@Composable
fun rememberGlassSource(): GlassSource {
    val layer = rememberGraphicsLayer()
    return remember(layer) { GlassSource(layer) }
}

/** Glass must never be inside its own source. */
fun Modifier.glassSource(source: GlassSource): Modifier = onGloballyPositioned { source.at = it.positionInRoot() }.drawWithContent {
    source.layer.record { this@drawWithContent.drawContent() }
    drawLayer(source.layer)
}

private val ColorScheme.isDark get() = background.luminance() < 0.3f

/** Clear enough to see through, solid enough to read text over any picture. */
fun glassTint(c: ColorScheme): Color = if (c.isDark) c.surfaceContainerHigh.copy(alpha = 0.7f) else c.surfaceContainerLowest.copy(alpha = 0.62f)

/** Panels and wells become clear, so the wash behind them shows through. */
fun glassScheme(c: ColorScheme): ColorScheme = c.copy(
    surfaceContainerLow = if (c.isDark) Color.White.copy(alpha = 0.07f) else Color.White.copy(alpha = 0.6f),
    surfaceContainerHighest = c.onSurface.copy(alpha = if (c.isDark) 0.12f else 0.08f),
    outlineVariant = c.onSurface.copy(alpha = if (c.isDark) 0.2f else 0.14f).compositeOver(c.background), // solid, because some lines set their own alpha
)

/** A line of light along the edge, brightest where it faces the light. */
@Composable
fun Modifier.rim(shape: Shape, strength: Float = 1f): Modifier {
    if (!LocalGlass.current) return this
    val k = strength * if (MaterialTheme.colorScheme.isDark) 0.45f else 1f
    return border(1.dp, Brush.linearGradient(0f to Color.White.copy(alpha = 0.9f * k), 0.45f to Color.White.copy(alpha = 0.12f * k), 1f to Color.White.copy(alpha = 0.55f * k)), shape)
}

/** Soft light in the theme's colours. On a plain page glass would have nothing to bend. [at] is where the page starts in the window. */
@Composable
fun Modifier.wash(at: () -> Offset = { Offset.Zero }): Modifier {
    val bg = MaterialTheme.colorScheme.background
    if (!LocalGlass.current) return background(bg)
    val glow = LocalBrushes.current.glow
    val shape = LocalWindowShape.current
    val a = if (MaterialTheme.colorScheme.isDark) 0.2f else 0.17f
    return drawBehind {
        drawRect(bg)
        val w = shape.width.toPx()
        val h = shape.height.toPx()
        val o = at()
        fun light(color: Color, x: Float, y: Float, r: Float) {
            val center = Offset(w * x, h * y) - o
            drawRect(Brush.radialGradient(listOf(color.copy(alpha = a), color.copy(alpha = 0f)), center, maxOf(w, h) * r))
        }
        light(glow.first(), 1f, 0.02f, 0.5f)
        light(glow.last(), 0f, 0.5f, 0.45f)
        light(glow[glow.size / 2], 0.9f, 1f, 0.5f)
    }
}

/**
 * A lens with a rounded rim: flat in the middle, bending what is behind it towards the edge, where the colours part a
 * little. Light falls from the top left. Everything is worked out per pixel from the distance to the edge.
 */
private const val LENS = """
uniform shader content;
uniform float2 size;
uniform float radius;
uniform float rim;
uniform float bend;
uniform float px;
uniform float light;
uniform float4 tint;
uniform float pad;
uniform float shade;

float edge(float2 p) {
    float2 q = abs(p - size * 0.5) - size * 0.5 + radius;
    return min(max(q.x, q.y), 0.0) + length(max(q, float2(0.0))) - radius;
}
float2 outward(float2 p) {
    float2 c = p - size * 0.5;
    float2 q = abs(c) - size * 0.5 + radius;
    float2 s = float2(c.x < 0.0 ? -1.0 : 1.0, c.y < 0.0 ? -1.0 : 1.0);
    if (q.x > 0.0 && q.y > 0.0) return s * normalize(q);
    return q.x > q.y ? float2(s.x, 0.0) : float2(0.0, s.y);
}
half4 main(float2 at) {
    float2 p = at - pad;
    float d = edge(p);
    float shadow = 0.0;
    if (shade > 0.0) {
        float far = clamp(1.0 - max(edge(p - float2(0.0, pad * 0.2)), 0.0) / (pad * 0.8), 0.0, 1.0);
        shadow = shade * far * far;
    }
    if (d > 1.0) return half4(0.0, 0.0, 0.0, shadow);
    float t = clamp(1.0 + d / rim, 0.0, 1.0);
    float k = 1.0 - sqrt(max(1.0 - t * t, 0.0));
    float2 n = outward(p);
    float2 o = -n * k * bend;
    float4 mid = content.eval(at + o);
    float3 c = mid.rgb;
    if (k > 0.004) c = float3(content.eval(at + o * 1.14).r, mid.g, content.eval(at + o * 0.86).b);
    float grey = dot(c, float3(0.2126, 0.7152, 0.0722));
    c = clamp(mix(float3(grey), c, 1.4), 0.0, 1.0);
    c = mix(c, tint.rgb, tint.a);
    float solid = mix(mid.a, 1.0, tint.a);
    float facing = dot(n, float2(-0.5, -0.866));
    float shine = facing > 0.0 ? facing * facing : 0.55 * facing * facing;
    float line = 1.0 - smoothstep(0.3 * px, 1.3 * px, abs(d + 0.7 * px));
    float lit = light * (line * (0.12 + 0.88 * shine) + 0.16 * t * t * t * shine);
    solid = clamp(max(solid, lit), 0.0, 1.0);
    c = clamp(c + lit, 0.0, solid);
    float cover = clamp(0.5 - d, 0.0, 1.0);
    return half4(half3(c) * cover, solid * cover + shadow * (1.0 - cover));
}
"""

@RequiresApi(33)
private class Lens {
    private val shader = RuntimeShader(LENS)

    fun effect(size: Size, radius: Float, rim: Float, bend: Float, px: Float, light: Float, tint: Color, blur: Float, pad: Float = 0f, shade: Float = 0f): RenderEffect {
        shader.setFloatUniform("pad", pad)
        shader.setFloatUniform("shade", shade)
        shader.setFloatUniform("size", size.width, size.height)
        shader.setFloatUniform("radius", minOf(radius, size.minDimension / 2))
        shader.setFloatUniform("rim", rim)
        shader.setFloatUniform("bend", bend)
        shader.setFloatUniform("px", px)
        shader.setFloatUniform("light", light)
        shader.setFloatUniform("tint", tint.red, tint.green, tint.blue, tint.alpha)
        val lens = RenderEffect.createRuntimeShaderEffect(shader, "content")
        return if (blur > 0f) RenderEffect.createChainEffect(lens, RenderEffect.createBlurEffect(blur, blur, Shader.TileMode.CLAMP)) else lens
    }
}

/** Real glass over [source]. Android 13 bends light, Android 12 only blurs, and anything older gets a nearly solid panel. */
@Composable
fun Modifier.glass(source: GlassSource?, radius: Dp, layer: GraphicsLayer = rememberGraphicsLayer(), blur: Dp = 9.dp, tint: Color = glassTint(MaterialTheme.colorScheme)): Modifier {
    val c = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(radius)
    val shadow = Shadow(radius = 22.dp, color = Color.Black.copy(alpha = if (c.isDark) 0.4f else 0.16f), offset = DpOffset(0.dp, 7.dp))
    if (source == null) return background(c.surfaceContainerLow, shape).rim(shape) // nothing passes under it
    if (Build.VERSION.SDK_INT < 31) return dropShadow(shape, shadow).background(glassTint(c).copy(alpha = 0.96f), shape).rim(shape)
    val light = if (c.isDark) 0.55f else 0.9f
    var at by remember { mutableStateOf(Offset.Zero) }
    val lens = if (Build.VERSION.SDK_INT >= 33) remember { Lens() } else null
    val base = onGloballyPositioned { at = it.positionInRoot() }.dropShadow(shape, shadow)
    return base.then(if (lens == null) Modifier.clip(shape).rim(shape) else Modifier).drawWithCache {
        val soft = blur.toPx()
        layer.renderEffect = (
            if (lens != null && Build.VERSION.SDK_INT >= 33) lens.effect(size, radius.toPx(), 18.dp.toPx(), 26.dp.toPx(), 1.dp.toPx(), light, tint, soft)
            else RenderEffect.createBlurEffect(soft * 2, soft * 2, Shader.TileMode.CLAMP)
        ).asComposeRenderEffect()
        onDrawBehind {
            layer.record { translate(source.at.x - at.x, source.at.y - at.y) { drawLayer(source.layer) } }
            drawLayer(layer)
            if (lens == null) drawRect(tint)
        }
    }
}

/** A panel that lets the page through on the screens of the two sites, whose own schemes know only solid ones. */
fun siteGlass(c: ColorScheme): ColorScheme = glassScheme(c).copy(surfaceVariant = c.onSurface.copy(alpha = if (c.isDark) 0.13f else 0.07f))

/** A menu from below that shows a little of what is behind it. Android's own when Liquid Glass is off. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlassSheet(
    onClose: () -> Unit, modifier: Modifier = Modifier, state: SheetState = rememberModalBottomSheetState(), shape: Shape = BottomSheetDefaults.ExpandedShape,
    color: Color = MaterialTheme.colorScheme.surfaceContainer, dragHandle: (@Composable () -> Unit)? = { BottomSheetDefaults.DragHandle() }, content: @Composable ColumnScope.() -> Unit,
) {
    var solid by remember { mutableFloatStateOf(1f) }
    ModalBottomSheet(
        onClose, modifier, state, shape = shape, containerColor = color.copy(alpha = solid), dragHandle = dragHandle,
        scrimColor = if (LocalGlass.current) Color.Black.copy(alpha = 0.2f) else BottomSheetDefaults.ScrimColor,
    ) {
        // Its small words need a calmer ground than the download sheet, also where the phone does not blur.
        blurBehind(state.targetValue != SheetValue.Hidden).let { SideEffect { solid = it.coerceAtLeast(0.98f) } }
        content()
    }
}

class GlassTab(val label: String, val icon: ImageVector, val chosen: ImageVector = icon)

@Composable
fun GlassBar(screen: Screen, source: GlassSource?, modifier: Modifier = Modifier, go: (Screen) -> Unit) =
    GlassBar(remember { Screen.entries.map { GlassTab(it.label, it.icon) } }, screen.ordinal, source, modifier) { go(Screen.entries[it]) }

/** The tab bar: a capsule of glass with a drop in it that runs to the chosen tab and can be dragged there. */
@Composable
fun GlassBar(tabs: List<GlassTab>, at: Int, source: GlassSource?, modifier: Modifier = Modifier, go: (Int) -> Unit) {
    val c = MaterialTheme.colorScheme
    val state = rememberDrop(at)
    val pos = state.pos
    val lift by state.lift

    val panel = rememberGraphicsLayer()
    val icons = rememberGraphicsLayer()
    val drop = rememberGraphicsLayer()
    val lens = if (Build.VERSION.SDK_INT >= 33) remember { Lens() } else null
    val fill = c.primaryContainer.copy(alpha = if (c.isDark) 0.75f else 0.8f)
    val shine = if (c.isDark) 0.4f else 0.75f
    Box(
        modifier.fillMaxWidth().height(66.dp).glass(source, 33.dp, panel).slides(state, tabs.size, { (it.width - 10.dp.toPx()) / tabs.size }, { 5.dp.toPx() + (it.width - 10.dp.toPx()) / tabs.size / 2 }, go),
    ) {
        val inside: androidx.compose.ui.graphics.drawscope.DrawScope.(Boolean) -> Unit = { bent ->
            val each = size.width / tabs.size
            // It stretches along the way and gives a little in height, like a drop.
            val pull = (abs(pos.velocity) / 26f).coerceIn(0f, 0.22f)
            val w = each * (1f + pull + 0.06f * lift)
            val h = size.height * (1f - pull * 0.35f)
            val x = (each * (pos.value + 0.5f) - w / 2).coerceIn(-2.dp.toPx(), size.width - w + 2.dp.toPx())
            val y = (size.height - h) / 2
            if (bent && lens != null && Build.VERSION.SDK_INT >= 33) {
                val moving = maxOf(lift, pull / 0.22f)
                drop.renderEffect = lens.effect(Size(w, h), h / 2, 12.dp.toPx(), (2 + 6 * moving).dp.toPx(), 1.dp.toPx(), shine, Color.Transparent, 0f).asComposeRenderEffect()
                val inset = 5.dp.toPx()
                drop.record(IntSize(w.roundToInt(), h.roundToInt())) {
                    translate(-x - inset, -y - inset) { drawLayer(panel) }
                    drawRect(fill)
                    translate(-x, -y) { drawLayer(icons) }
                }
                translate(x, y) { drawLayer(drop) }
            } else drawRoundRect(fill, Offset(x, y), Size(w, h), CornerRadius(h / 2))
        }
        val real = lens != null && source != null
        Row(
            Modifier.fillMaxSize().padding(5.dp).drawWithContent {
                if (!real) inside(false)
                icons.record { this@drawWithContent.drawContent() }
                drawLayer(icons)
                if (real) inside(true)
            },
        ) {
            tabs.forEachIndexed { n, s ->
                val on = n == at
                val tint = if (on) c.onPrimaryContainer else c.onSurface
                Column(
                    Modifier.weight(1f).fillMaxHeight().clip(CircleShape).selectable(on, null, null, role = Role.Tab) { go(n) },
                    Arrangement.Center, Alignment.CenterHorizontally,
                ) {
                    Icon(if (on) s.chosen else s.icon, null, Modifier.size(24.dp), tint)
                    Text(s.label, color = tint, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
            }
        }
    }
}

/** The part that marks the choice: where it is, between the choices, and how far it is lifted by a finger. */
@Stable
private class Drop(start: Int) {
    val pos = Animatable(start.toFloat())
    var held by mutableStateOf(false)
    lateinit var lift: State<Float>

    /** Chosen by sliding, until the choice comes back from the settings. */
    var aim: Int? = null

    /** 0 to 0.22, the faster the longer. It stretches along the way, like a drop. */
    val pull get() = (abs(pos.velocity) / 26f).coerceIn(0f, 0.22f)

    /** 0 is solid, 1 is clear glass. */
    val clear get() = maxOf(lift.value, pull / 0.22f).coerceIn(0f, 1f)
}

@Composable
private fun rememberDrop(index: Int): Drop {
    val drop = remember { Drop(index) }
    drop.lift = animateFloatAsState(if (drop.held) 1f else 0f, spring(0.62f, Spring.StiffnessMediumLow), label = "lift")
    LaunchedEffect(index, drop.held) {
        if (drop.held) return@LaunchedEffect
        val settle = spring<Float>(0.72f, Spring.StiffnessMediumLow)
        drop.aim?.takeIf { it != index }?.let { drop.pos.animateTo(it.toFloat(), settle); delay(300) }
        drop.aim = null
        drop.pos.animateTo(index.toFloat(), settle)
    }
    return drop
}

private const val HOLD_MS = 90L

/**
 * Lifts the drop once a finger rests on the control, or moves sideways, and lets it be slid to another of [count]
 * choices, [step] apart from [first] on. Taps are left to the choices themselves, and up and down to the page.
 */
@Composable
private fun Modifier.slides(drop: Drop, count: Int, step: Density.(IntSize) -> Float, first: Density.(IntSize) -> Float, pick: (Int) -> Unit): Modifier {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val done by rememberUpdatedState(pick)
    return pointerInput(drop, count) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val slop = viewConfiguration.touchSlop
            val each = step(size)
            val zero = first(size)
            val go = withTimeoutOrNull(HOLD_MS) {
                var sideways: Boolean? = null
                while (sideways == null) {
                    val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                    val by = if (c == null || !c.pressed) null else c.position - down.position
                    sideways = when {
                        by == null || abs(by.y) > slop -> false
                        abs(by.x) > slop / 2 && abs(by.x) > abs(by.y) -> true
                        else -> null
                    }
                }
                sideways
            } ?: true
            if (!go) return@awaitEachGesture

            val began = drop.pos.value
            // Taken by the drop itself it keeps its distance to the finger; from anywhere else it comes to the finger.
            val from = if (abs(down.position.x - zero - began * each) <= each * 0.75f) began else (down.position.x - zero) / each
            var sliding = false
            var near = began.roundToInt()
            drop.held = true
            try {
                while (true) {
                    val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    val by = c.position - down.position
                    if (!c.pressed) {
                        if (sliding) {
                            c.consume()
                            if (near != began.roundToInt()) { drop.aim = near; done(near) }
                        }
                        break
                    }
                    if (!sliding) {
                        if (abs(by.y) > slop) break
                        sliding = abs(by.x) > 3.dp.toPx() && abs(by.x) > abs(by.y)
                    }
                    if (sliding) {
                        c.consume()
                        val to = (from + by.x / each).coerceIn(0f, count - 1f)
                        if (to.roundToInt() != near) { near = to.roundToInt(); haptics.performHapticFeedback(HapticFeedbackType.SegmentTick) }
                        scope.launch { drop.pos.snapTo(to) }
                    }
                }
            } finally { drop.held = false }
        }
    }
}

/**
 * Draws [below] and [labels] with the marker over them: solid at rest, and a clear lens with a shadow while it is lifted.
 * Only the lens itself bends what it covers, so that part is left out underneath it.
 */
private fun DrawScope.marker(lens: Any?, layer: GraphicsLayer, box: Rect, clear: Float, solid: Color, glass: Color, dark: Boolean, below: DrawScope.() -> Unit, labels: DrawScope.() -> Unit) {
    val r = box.height / 2
    val fill = lerp(solid, glass, clear)
    if (lens == null || Build.VERSION.SDK_INT < 33) {
        below()
        drawRoundRect(fill, box.topLeft, box.size, CornerRadius(r))
        drawRoundRect(Color.White.copy(alpha = if (dark) 0.35f else 0.9f), box.topLeft, box.size, CornerRadius(r), style = Stroke(1.dp.toPx()))
        labels()
        return
    }
    val hole = Path().apply { addRoundRect(RoundRect(box.deflate(0.5f), CornerRadius(r))) }
    clipPath(hole, ClipOp.Difference) { below(); labels() }
    val pad = 10.dp.toPx()
    layer.renderEffect = (lens as Lens).effect(
        box.size, r, r * 0.6f, r * 0.45f * clear, 1.dp.toPx(), (if (dark) 0.35f else 0.6f) + 0.35f * clear, Color.Transparent, 0f, pad, (if (dark) 0.3f else 0.12f) + 0.1f * clear,
    ).asComposeRenderEffect()
    layer.record(IntSize((box.width + 2 * pad).roundToInt(), (box.height + 2 * pad).roundToInt())) {
        translate(pad - box.left, pad - box.top) {
            below()
            drawRoundRect(fill, box.topLeft, box.size, CornerRadius(r))
            labels()
        }
    }
    translate(box.left - pad, box.top - pad) { drawLayer(layer) }
}

/** Two or three choices in a well. The chip on the chosen one turns to glass under a finger and can be slid. */
@Composable
fun <T> GlassSegmented(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier, icon: ((T) -> ImageVector)? = null) {
    val c = MaterialTheme.colorScheme
    val dark = c.isDark
    val index = options.indexOf(selected).coerceAtLeast(0)
    val drop = rememberDrop(index)
    val words = rememberGraphicsLayer()
    val layer = rememberGraphicsLayer()
    val lens: Any? = if (Build.VERSION.SDK_INT >= 33) remember { Lens() } else null
    val under by remember { derivedStateOf { drop.pos.value.roundToInt() } }
    Row(
        modifier.slides(drop, options.size, { (it.width - 8.dp.toPx()) / options.size }, { 4.dp.toPx() + (it.width - 8.dp.toPx()) / options.size / 2 }) { onSelect(options[it]) }
            .drawWithContent {
                words.record { this@drawWithContent.drawContent() }
                val whole = size // the lens is recorded with a size of its own
                val inset = 4.dp.toPx()
                val each = (size.width - 2 * inset) / options.size
                val lift = drop.lift.value
                val w = each * (1f + drop.pull * 0.6f) + 10.dp.toPx() * lift
                val h = size.height - 2 * inset + 14.dp.toPx() * lift
                val box = Rect(Offset(inset + each * (drop.pos.value + 0.5f) - w / 2, (size.height - h) / 2), Size(w, h))
                marker(
                    lens, layer, box, drop.clear, Color.White.copy(alpha = if (dark) 0.18f else 0.88f), Color.White.copy(alpha = if (dark) 0.05f else 0.16f), dark,
                    { drawRoundRect(c.surfaceContainerHighest, size = whole, cornerRadius = CornerRadius(whole.height / 2)) }, { drawLayer(words) },
                )
            }.padding(4.dp),
    ) {
        options.forEachIndexed { i, o ->
            Row(
                Modifier.weight(1f).clip(CircleShape).selectable(o == selected, null, null, role = Role.RadioButton) { onSelect(o) }
                    .defaultMinSize(minHeight = 48.dp).padding(horizontal = 6.dp),
                Arrangement.Center, Alignment.CenterVertically,
            ) {
                val tint = if (i == under) c.onSurface else c.onSurfaceVariant
                if (icon != null) { Icon(icon(o), null, Modifier.size(18.dp), tint); Spacer(Modifier.width(8.dp)) }
                Text(label(o), color = tint, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/**
 * The plain Android switch, or a capsule whose white knob swells into clear glass while it is held and shows the
 * track's colour through it. The row around it takes the taps and speaks for it; this only adds sliding.
 */
@Composable
fun Toggle(on: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    if (!LocalGlass.current) return Switch(on, null, modifier)
    val c = MaterialTheme.colorScheme
    val dark = c.isDark
    val drop = rememberDrop(if (on) 1 else 0)
    val layer = rememberGraphicsLayer()
    val lens: Any? = if (Build.VERSION.SDK_INT >= 33) remember { Lens() } else null
    Spacer(
        modifier.size(64.dp, 48.dp).slides(drop, 2, { 22.dp.toPx() }, { 21.dp.toPx() }) { onChange(it == 1) }.drawBehind {
            val high = 30.dp.toPx()
            val wide = size.width
            val top = (size.height - high) / 2
            val at = drop.pos.value
            val lift = drop.lift.value
            val w = 36.dp.toPx() * (1f + drop.pull * 0.8f) + 16.dp.toPx() * lift
            val h = 24.dp.toPx() + 15.dp.toPx() * lift
            val x = 21.dp.toPx() + 22.dp.toPx() * at
            val track = lerp(c.onSurface.copy(alpha = if (dark) 0.26f else 0.2f), c.primary, at.coerceIn(0f, 1f))
            marker(
                lens, layer, Rect(Offset(x - w / 2, (size.height - h) / 2), Size(w, h)), drop.clear, Color.White, Color.White.copy(alpha = if (dark) 0.08f else 0.14f), dark,
                { drawRoundRect(track, Offset(0f, top), Size(wide, high), CornerRadius(high / 2)) }, {},
            )
        },
    )
}

/**
 * Blurs whatever is behind this dialog or sheet, which may be another app, and returns how solid the panel itself has
 * to be. Phones may switch window blur off, for example while saving power, and then the panel stays nearly solid.
 */
@Composable
fun blurBehind(shown: Boolean = true): Float {
    if (!LocalGlass.current) return 1f
    val view = LocalView.current
    val window = remember(view) { generateSequence(view.parent) { it.parent }.filterIsInstance<DialogWindowProvider>().firstOrNull()?.window }
    val can = window != null && Build.VERSION.SDK_INT >= 31 && view.context.getSystemService(WindowManager::class.java).isCrossWindowBlurEnabled
    val amount = remember { Animatable(0f) }
    LaunchedEffect(can, shown) { if (can) amount.animateTo(if (shown) 1f else 0f, tween(260)) { window?.blur((value * 70).roundToInt()) } }
    return if (can) 0.93f else 0.96f // some phones say they can and hardly blur, so it has to be readable without
}

private fun Window.blur(radius: Int) {
    if (Build.VERSION.SDK_INT < 31) return
    addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
    attributes = attributes.apply { blurBehindRadius = radius; dimAmount = minOf(dimAmount, 0.2f) }
}
