package app.tubenest.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import kotlin.math.roundToInt

class Choice(val text: String, val icon: ImageVector? = null, val selected: Boolean = false, val danger: Boolean = false, val pick: () -> Unit)

/** One menu and the button it belongs to. With Liquid Glass it opens in the [MenuHost], otherwise as Android's own menu. */
@Stable
class Menu internal constructor(private val menus: Menus?, internal val choices: () -> List<Choice>) {
    internal var plain by mutableStateOf(false)
    internal var anchor: LayoutCoordinates? = null

    fun open() {
        if (menus == null) plain = true
        else if (menus.menu == null) anchor?.takeIf { it.isAttached }?.let { menus.show(this, it.rect()) }
    }
}

private fun LayoutCoordinates.rect() = Rect(positionInRoot(), size.toSize())

/** What the host shows. Only one menu is open at a time. */
@Stable
class Menus internal constructor() {
    internal var menu by mutableStateOf<Menu?>(null)
    internal var closing by mutableStateOf(false)
    internal var hover by mutableStateOf<Int?>(null)
    internal var from = Rect.Zero
    internal val rows = HashMap<Int, LayoutCoordinates>()

    /** 0 is the button, 1 the open menu; it runs a little past both. */
    internal val grown = Animatable(0f)

    internal fun show(m: Menu, at: Rect) { from = at; hover = null; rows.clear(); closing = false; menu = m }
    internal fun close() { closing = true; hover = null }
    internal fun hit(at: Offset): Int? = rows.entries.firstOrNull { it.value.isAttached && it.value.rect().contains(at) }?.key
    internal fun choose() {
        val picked = hover?.let { menu?.choices()?.getOrNull(it) } ?: return
        close()
        picked.pick()
    }
}

private val LocalMenus = staticCompositionLocalOf<Menus?> { null }

@Composable
fun rememberMenu(choices: () -> List<Choice>): Menu {
    val now by rememberUpdatedState(choices)
    val menus = LocalMenus.current
    return remember(menus) { Menu(menus) { now() } }
}

/** The part of the button that turns into the menu. */
fun Modifier.menuAnchor(menu: Menu): Modifier = composed {
    val menus = LocalMenus.current
    onGloballyPositioned { menu.anchor = it }.graphicsLayer { alpha = if (menus?.menu === menu) 1f - (menus.grown.value * 4).coerceIn(0f, 1f) else 1f }
}

/** Lets a finger press, slide onto a choice and let go, in one go. Put it before the click, which still opens it by a tap. */
fun Modifier.menuTrigger(menu: Menu): Modifier = composed {
    val menus = LocalMenus.current ?: return@composed Modifier
    val haptics = LocalHapticFeedback.current
    var at by remember { mutableStateOf<LayoutCoordinates?>(null) }
    onGloballyPositioned { at = it }.pointerInput(menu) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val slop = viewConfiguration.touchSlop
            val left = withTimeoutOrNull(300) {
                while (true) {
                    val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                    if (c == null || !c.pressed || (c.position - down.position).getDistance() > slop) break
                }
            }
            if (left != null) return@awaitEachGesture
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            menu.open()
            var moved = false
            while (true) {
                val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                c.consume()
                if (!c.pressed) break
                moved = moved || (c.position - down.position).getDistance() > slop
                if (moved) menus.point(at?.let { menus.hit(it.positionInRoot() + c.position) }) { haptics.performHapticFeedback(HapticFeedbackType.SegmentTick) }
            }
            if (moved) { if (menus.hover != null) menus.choose() else menus.close() }
        }
    }
}

private fun Menus.point(row: Int?, tick: () -> Unit) {
    if (row == hover || closing) return
    hover = row
    if (row != null) tick()
}

/** Android's own menu, for when Liquid Glass is off. */
@Composable
fun PlainMenu(menu: Menu) {
    val c = MaterialTheme.colorScheme
    DropdownMenu(menu.plain, { menu.plain = false }, shape = MaterialTheme.shapes.medium, containerColor = c.surfaceContainerHigh) {
        menu.choices().forEach { o ->
            DropdownMenuItem(
                { Text(o.text, style = MaterialTheme.typography.bodyLarge) }, { menu.plain = false; o.pick() },
                leadingIcon = o.icon?.let { { Icon(it, null) } },
                trailingIcon = if (o.selected) ({ Icon(Icons.Rounded.Check, "Selected", tint = c.primary) }) else null,
            )
        }
    }
}

/** Shows glass menus over [content], in the same window, because glass can only look through what is drawn there. */
@Composable
fun MenuHost(content: @Composable () -> Unit) {
    val glass = LocalGlass.current
    val menus = remember { Menus() }
    val source = rememberGlassSource()
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalMenus provides if (glass) menus else null) {
            // The same boxes with and without glass, so switching it doesn't throw the screen's state away.
            Box(if (glass && menus.menu != null) Modifier.fillMaxSize().glassSource(source).wash() else Modifier.fillMaxSize()) { content() }
        }
        menus.menu?.let { GlassMenu(menus, it, source) }
    }
}

private class Spots { var now = Rect.Zero; var full = Rect.Zero }

@Composable
private fun GlassMenu(menus: Menus, menu: Menu, source: GlassSource) {
    val c = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val grown = menus.grown
    val choices = menu.choices()
    val spots = remember(menu) { Spots() }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val scroll = rememberScrollState()

    LaunchedEffect(menu, menus.closing) {
        if (menus.closing) { grown.animateTo(0f, spring(1f, 620f)); menus.menu = null; menus.closing = false }
        else grown.animateTo(1f, spring(0.72f, 340f))
    }
    BackHandler(!menus.closing) { menus.close() }

    Box(Modifier.fillMaxSize().pointerInput(menu) { awaitEachGesture { awaitFirstDown().consume(); menus.close() } })
    Layout(
        {
            Box(Modifier.graphicsLayer { alpha = (grown.value * 5).coerceIn(0f, 1f) }.glass(source, 28.dp, blur = 22.dp, tint = glassTint(c).let { it.copy(alpha = it.alpha + 0.08f) }))
            Column(
                Modifier.graphicsLayer { alpha = ((grown.value - 0.3f) * 2).coerceIn(0f, 1f) }
                    .drawWithContent {
                        grown.value // redraw while it grows
                        val r = spots.now.translate(-spots.full.topLeft)
                        clipPath(Path().apply { addRoundRect(RoundRect(r, CornerRadius(minOf(28.dp.toPx(), r.minDimension / 2)))) }) { this@drawWithContent.drawContent() }
                    }
                    .semantics { paneTitle = "Menu" }
                    .pointerInput(menu) {
                        val slop = viewConfiguration.touchSlop
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            var c = down
                            while (true) {
                                // A menu taller than the screen scrolls instead.
                                if (scroll.maxValue > 0 && (c.position - down.position).getDistance() > slop) { menus.hover = null; return@awaitEachGesture }
                                if (!c.pressed) { c.consume(); menus.choose(); return@awaitEachGesture }
                                if (scroll.maxValue == 0) c.consume()
                                menus.point(menus.hit(origin + spots.full.topLeft + c.position)) { if (c !== down) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick) }
                                c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: run { menus.hover = null; return@awaitEachGesture }
                            }
                        }
                    }
                    .verticalScroll(scroll).width(IntrinsicSize.Max).padding(8.dp),
            ) {
                val slot = choices.any { it.icon != null || it.selected }
                choices.forEachIndexed { i, o ->
                    val on = menus.hover == i
                    val bg by animateColorAsState(c.onSurface.copy(alpha = if (on) 0.12f else 0f), label = "row")
                    val ink = if (o.danger) c.error else c.onSurface
                    Row(
                        Modifier.fillMaxWidth().onGloballyPositioned { menus.rows[i] = it }.background(bg, RoundedCornerShape(20.dp))
                            .semantics(mergeDescendants = true) { role = Role.Button; selected = o.selected; onClick { menus.hover = i; menus.choose(); true } }
                            .defaultMinSize(minHeight = 48.dp).padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (slot) {
                            Box(Modifier.size(22.dp)) { (o.icon ?: Icons.Rounded.Check.takeIf { o.selected })?.let { Icon(it, null, Modifier.size(22.dp), if (o.selected) c.primary else ink) } }
                            Spacer(Modifier.width(12.dp))
                        }
                        Text(o.text, Modifier.padding(end = 10.dp), ink, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                    }
                }
            }
        },
        Modifier.fillMaxSize().safeDrawingPadding().padding(8.dp).onGloballyPositioned { origin = it.positionInRoot() },
    ) { (panel, list), limits ->
        val w = limits.maxWidth
        val h = limits.maxHeight
        val rows = list.measure(Constraints(minWidth = minOf(190.dp.roundToPx(), w), maxWidth = minOf(320.dp.roundToPx(), w), maxHeight = h))
        val from = menus.from.translate(-origin)
        // It covers its button and grows away from the nearer side, upwards when there is no room below.
        val left = (if (from.center.x > w / 2f) from.right - rows.width else from.left).coerceIn(0f, (w - rows.width).toFloat())
        val top = (if (from.top + rows.height <= h) from.top else from.bottom - rows.height).coerceIn(0f, (h - rows.height).toFloat())
        spots.full = Rect(Offset(left.roundToInt().toFloat(), top.roundToInt().toFloat()), androidx.compose.ui.geometry.Size(rows.width.toFloat(), rows.height.toFloat()))
        spots.now = lerp(from, spots.full, grown.value.coerceAtLeast(0f))
        val glass = panel.measure(Constraints.fixed(spots.now.width.roundToInt().coerceAtLeast(1), spots.now.height.roundToInt().coerceAtLeast(1)))
        layout(w, h) {
            glass.place(spots.now.left.roundToInt(), spots.now.top.roundToInt())
            rows.place(left.roundToInt(), top.roundToInt())
        }
    }
}
