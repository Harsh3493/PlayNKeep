package app.tubenest.playback

import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import coil3.compose.AsyncImage
import app.tubenest.ui.LocalGlass
import android.os.Build
import android.os.Bundle
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import app.tubenest.App
import app.tubenest.core.formatDuration
import app.tubenest.data.Kind
import app.tubenest.ui.Adaptive
import app.tubenest.ui.LocalBrushes
import app.tubenest.ui.LocalWindowShape
import app.tubenest.ui.RoundIconButton
import app.tubenest.ui.ThumbBox
import app.tubenest.ui.TubeNestTheme
import app.tubenest.ui.TwoPane
import app.tubenest.ui.pressable
import app.tubenest.ui.tabular
import app.tubenest.ui.useFastestRefreshRate

/** Full-screen video, or "now playing" for music. */
class PlayerActivity : ComponentActivity() {
    private var request by mutableLongStateOf(-1)
    private var state: PlayerState? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        useFastestRefreshRate()
        if (savedInstanceState == null) request = intent.getLongExtra(ITEM, -1)
        val app = App.of(this)
        setContent {
            val settings by app.settings.flow.collectAsStateWithLifecycle(null)
            val s = settings ?: return@setContent
            val player = rememberPlayerState().also { state = it }
            var asVideo by remember { mutableStateOf(false) }
            LaunchedEffect(request, player.controller) {
                val c = player.controller ?: return@LaunchedEffect
                if (request <= 0) return@LaunchedEffect
                val item = app.db.downloads().get(request) ?: return@LaunchedEffect finish()
                asVideo = item.kind == Kind.VIDEO
                c.setMediaItem(item.toMediaItem())
                c.prepare()
                c.play()
                request = -1
            }
            // The file was deleted while it was open.
            var opened by remember { mutableStateOf(false) }
            LaunchedEffect(player.item == null) { if (player.item != null) opened = true else if (opened) finish() }
            TubeNestTheme(s) {
                if (asVideo || player.isVideo) Video(player, ::finish)
                else Adaptive { if (player.item != null) NowPlaying(player, ::finish) }
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        request = intent.getLongExtra(ITEM, -1)
    }

    /** Music keeps playing in the background, a video doesn't. */
    override fun onStop() {
        super.onStop()
        state?.takeIf { it.isVideo }?.controller?.let { if (isFinishing) { it.stop(); it.clearMediaItems() } else it.pause() }
    }

    @OptIn(UnstableApi::class)
    @Composable
    private fun Video(player: PlayerState, onBack: () -> Unit) {
        var controls by remember { mutableStateOf(false) }
        // Bars stay hidden, so the picture never changes size when the controls come and go.
        // The default behaviour lets the back gesture work on the first swipe; with "transient" bars that swipe only shows the bars.
        LaunchedEffect(controls) {
            if (!controls) WindowCompat.getInsetsController(window, window.decorView).apply {
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
                hide(WindowInsetsCompat.Type.systemBars())
            }
        }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            AndroidView({
                PlayerView(it).apply {
                    layoutParams = ViewGroup.LayoutParams(-1, -1)
                    keepScreenOn = true
                    setShowNextButton(false); setShowPreviousButton(false)
                    setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { v -> controls = v == android.view.View.VISIBLE })
                }
            }, Modifier.fillMaxSize(), onRelease = { it.player = null }) { it.player = player.controller }
            AnimatedVisibility(controls, enter = fadeIn(), exit = fadeOut()) {
                Row(
                    Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xCC000000), Color.Transparent))).safeDrawingPadding().padding(8.dp).padding(bottom = 24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CompositionLocalProvider(LocalContentColor provides Color.White) {
                        RoundIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack, filled = false)
                    }
                    Text(player.item?.mediaMetadata?.title?.toString().orEmpty(), Modifier.padding(horizontal = 12.dp), Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (player.error) Text("This phone can't play this video format. Try Open with another player, or download a lower quality.", Modifier.align(Alignment.Center).padding(40.dp), Color.White, textAlign = TextAlign.Center)
        }
    }

    @Composable
    private fun NowPlaying(player: PlayerState, onBack: () -> Unit) {
        val shape = LocalWindowShape.current
        val art = @Composable { ThumbBox(player.itemId?.let(ArtProvider::uri), Modifier.widthIn(max = 560.dp).fillMaxWidth()) }
        val controls = @Composable {
            Column(Modifier.widthIn(max = 560.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(player.item?.mediaMetadata?.title?.toString().orEmpty(), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                Text(player.item?.mediaMetadata?.artist?.toString().orEmpty(), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(if (shape.short) 8.dp else 24.dp))
                var drag by remember { mutableFloatStateOf(-1f) }
                val max = player.duration.coerceAtLeast(1).toFloat()
                Slider(
                    if (drag >= 0) drag else player.position.toFloat().coerceAtMost(max), { drag = it }, valueRange = 0f..max,
                    onValueChangeFinished = { player.controller?.seekTo(drag.toLong()); player.position = drag.toLong(); drag = -1f },
                    colors = SliderDefaults.colors(inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest),
                )
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                    val now = if (drag >= 0) drag.toLong() else player.position
                    listOf(now, player.duration).forEach { Text(formatDuration(it / 1000), style = MaterialTheme.typography.labelMedium.tabular(), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                Spacer(Modifier.height(if (shape.short) 4.dp else 16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
                    RoundIconButton(Icons.Rounded.SkipPrevious, "Previous", { player.controller?.seekToPrevious() }, Modifier.size(60.dp))
                    Box(Modifier.size(80.dp).pressable(CircleShape, onClick = player::toggle).background(LocalBrushes.current.button), Alignment.Center) {
                        Icon(if (player.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (player.playing) "Pause" else "Play", Modifier.size(38.dp), Color.White)
                    }
                    RoundIconButton(Icons.Rounded.SkipNext, "Next", { player.controller?.seekToNext() }, Modifier.size(60.dp))
                }
            }
        }
        // The cover's own colours fill the room behind the glass.
        if (LocalGlass.current && Build.VERSION.SDK_INT >= 31) AsyncImage(
            player.itemId?.let(ArtProvider::uri), null, Modifier.fillMaxSize().blur(90.dp, BlurredEdgeTreatment.Unbounded), contentScale = ContentScale.Crop, alpha = 0.4f,
        )
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 24.dp, vertical = 8.dp)) {
            RoundIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
            if (shape.twoPane || shape.short) TwoPane(
                { Box(Modifier.fillMaxSize().padding(end = 16.dp), Alignment.Center) { art() } },
                { Box(Modifier.fillMaxSize().padding(start = 16.dp), Alignment.Center) { controls() } },
            ) else Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
                art()
                Spacer(Modifier.height(36.dp))
                controls()
            }
        }
    }

    companion object { const val ITEM = "item" }
}
