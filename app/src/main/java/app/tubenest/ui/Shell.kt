package app.tubenest.ui

import android.content.Intent
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tubenest.App
import app.tubenest.core.Links
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import app.tubenest.data.AppSettings
import app.tubenest.playback.ArtProvider
import app.tubenest.playback.PlayerActivity
import app.tubenest.playback.PlayerState

enum class Screen(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Rounded.Home),
    LIBRARY("Downloads", Icons.Rounded.VideoLibrary),
    SETTINGS("Settings", Icons.Rounded.Settings),
}

/** Provides the window shape to everything below. */
@Composable
fun Adaptive(content: @Composable () -> Unit) {
    val hinge = rememberHinge()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        CompositionLocalProvider(
            LocalWindowShape provides WindowShape(maxWidth, maxHeight, hinge),
            LocalContentColor provides MaterialTheme.colorScheme.onBackground,
        ) { Box(Modifier.fillMaxSize().wash()) { content() } }
    }
}

@Composable
fun Shell(settings: AppSettings, player: PlayerState, place: Place, onPlace: (Place) -> Unit, onLink: (String) -> Unit) {
    val app = App.of(LocalContext.current)
    val queue = app.queue
    val items by queue.items.collectAsStateWithLifecycle()
    val shape = LocalWindowShape.current
    val holder = rememberSaveableStateHolder()
    val before = place.back(shape.twoPane)
    val back = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val body = @Composable { modifier: Modifier, pad: PaddingValues ->
        BackPages(place.page(shape.twoPane), before?.page(shape.twoPane), { before?.let(onPlace) }, modifier) { p ->
            holder.SaveableStateProvider(p) {
                val list = items.orEmpty()
                when (p) {
                    0 -> Home(list, player.controller, onLink, app.watch::show, { onPlace(Place(Screen.LIBRARY, from = Screen.HOME)) }, { onPlace(Place(Screen.SETTINGS, guide = true, from = Screen.HOME)) }, pad)
                    1 -> Library(list, player.controller, pad)
                    2 -> SettingsScreen(settings, { onPlace(Place(Screen.SETTINGS, guide = true)) }, pad)
                    else -> Guide({ back?.onBackPressed() }, pad)
                }
            }
        }
    }
    val go = { s: Screen -> onPlace(Place(s)) }

    MenuHost { if (shape.rail) Row(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        Rail(place.screen, go)
        Column(Modifier.weight(1f)) {
            body(Modifier.weight(1f), PaddingValues())
            MiniPlayer(player, Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
        }
    } else Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
        // Only whether, not what: the position changes every second, and the pages needn't be drawn again for that.
        val watching by remember { app.watch.playing.map { it != null }.distinctUntilChanged() }.collectAsStateWithLifecycle(app.watch.playing.value != null)
        val hasPlayer = watching || player.item != null && !player.isVideo
        val glass = LocalGlass.current
        val source = rememberGlassSource()
        body(if (glass) Modifier.fillMaxSize().glassSource(source) else Modifier.fillMaxSize(), PaddingValues(bottom = if (hasPlayer) 200.dp else 116.dp))
        val bg = MaterialTheme.colorScheme.background
        // Under glass the page only fades at the very edge.
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(if (glass) 72.dp else 150.dp).background(Brush.verticalGradient(listOf(bg.copy(alpha = 0f), bg))))
        Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 12.dp)) {
            MiniPlayer(player, Modifier.padding(bottom = 10.dp), source)
            if (glass) GlassBar(place.screen, source, go = go) else BottomBar(place.screen, go)
        }
    } }
}

@Composable
private fun BottomBar(screen: Screen, go: (Screen) -> Unit) {
    val c = MaterialTheme.colorScheme
    val x by animateFloatAsState(screen.ordinal.toFloat(), spring(0.75f, Spring.StiffnessMediumLow), label = "tab")
    val shape = RoundedCornerShape(26.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(c.surfaceContainerHigh).border(1.dp, c.outlineVariant, shape).padding(6.dp).drawBehind {
            val w = size.width / Screen.entries.size
            drawRoundRect(c.primaryContainer, Offset(w * x, 0f), Size(w, size.height), CornerRadius(20.dp.toPx()))
        },
    ) {
        Screen.entries.forEach { s ->
            val on = s == screen
            val tint = if (on) c.onPrimaryContainer else c.onSurfaceVariant
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).selectable(on, role = Role.Tab) { go(s) }.padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(s.icon, null, Modifier.size(24.dp), tint)
                Text(s.label, color = tint, style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
        }
    }
}

@Composable
private fun Rail(screen: Screen, go: (Screen) -> Unit) {
    val c = MaterialTheme.colorScheme
    val short = LocalWindowShape.current.short
    Column(Modifier.fillMaxHeight().width(104.dp).padding(vertical = 12.dp, horizontal = 8.dp), Arrangement.spacedBy(8.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        if (!short) { BrandTile(48.dp); Spacer(Modifier.height(20.dp)) }
        Screen.entries.forEach { s ->
            val on = s == screen
            val grow by animateFloatAsState(if (on) 1f else 0f, spring(0.75f, Spring.StiffnessMediumLow), label = "rail")
            val tint = if (on) c.onPrimaryContainer else c.onSurfaceVariant
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).drawBehind {
                    val w = size.width * (0.6f + 0.4f * grow)
                    drawRoundRect(c.primaryContainer, Offset((size.width - w) / 2, 0f), Size(w, size.height), CornerRadius(20.dp.toPx()), alpha = grow.coerceIn(0f, 1f))
                }.selectable(on, role = Role.Tab) { go(s) }.padding(vertical = if (short) 10.dp else 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(s.icon, null, Modifier.size(26.dp), tint)
                Text(s.label, color = tint, style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
        }
    }
}

/** What is playing: a downloaded song, or something on YouTube's pages. The one that can be heard comes first. */
@Composable
private fun MiniPlayer(player: PlayerState, modifier: Modifier, source: GlassSource? = null) {
    val context = LocalContext.current
    val watch = App.of(context).watch
    val page by watch.playing.collectAsStateWithLifecycle()
    val song = player.item != null && !player.isVideo
    val p = page?.takeIf { !song || !player.playing }
    AnimatedVisibility(song || p != null, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
        if (p != null) MiniBar(
            modifier, source, Links.thumbnail(p.id), p.title, p.author, if (p.durationMs > 0) p.positionMs.toFloat() / p.durationMs else 0f, p.playing,
            { watch.show(p.site) }, watch::toggle, watch::next, watch::stop,
        ) else MiniBar(
            modifier, source, player.itemId?.let(ArtProvider::uri), player.item?.mediaMetadata?.title?.toString().orEmpty(), player.item?.mediaMetadata?.artist?.toString().orEmpty(),
            if (player.duration > 0) player.position.toFloat() / player.duration else 0f, player.playing,
            { context.startActivity(Intent(context, PlayerActivity::class.java)) }, player::toggle,
            if (player.hasNext) ({ player.controller?.seekToNextMediaItem() }) else null, { player.controller?.run { stop(); clearMediaItems() } },
        )
    }
}

@Composable
private fun MiniBar(
    modifier: Modifier, source: GlassSource?, picture: Any?, title: String, author: String, progress: Float, playing: Boolean,
    onOpen: () -> Unit, onToggle: () -> Unit, onNext: (() -> Unit)?, onStop: () -> Unit,
) {
    val brushes = LocalBrushes.current
    val c = MaterialTheme.colorScheme
    val glass = LocalGlass.current
    val radius = if (glass) 28.dp else 22.dp
    val shape = RoundedCornerShape(radius)
    Row(
        modifier.fillMaxWidth().then(if (glass) Modifier.glass(source, radius) else Modifier).pressable(shape, onClick = onOpen)
            .then(if (glass) Modifier else Modifier.background(c.surfaceContainerHighest)).drawBehind {
                drawRect(brushes.bright, Offset(0f, size.height - 3.dp.toPx()), Size(size.width * progress, 3.dp.toPx()))
            }.padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ThumbBox(picture, Modifier.widthIn(max = 78.dp))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(author, style = MaterialTheme.typography.bodySmall, color = if (glass) c.onSurface else c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        RoundIconButton(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (playing) "Pause" else "Play", onToggle, filled = false)
        if (onNext != null) RoundIconButton(Icons.Rounded.SkipNext, "Next", onNext, filled = false)
        RoundIconButton(Icons.Rounded.Close, "Stop", onStop, filled = false)
    }
}
