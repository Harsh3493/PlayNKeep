package app.tubenest.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import kotlin.math.roundToInt
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

private class Page(val title: String, val body: String, val art: @Composable () -> Unit)

private val pages = listOf(
    Page("Keep the videos you like", "TubeNest saves YouTube videos and songs to your phone, so they play without internet.") { DropArt() },
    Page("Share it straight from YouTube", "Under any video tap Share, then pick TubeNest. You can also copy a link and paste it here.") { ShareArt() },
    Page("Choose exactly what you get", "Any quality from 4K down to 144p, with or without sound. Or only the music, as an MP3.") { QualityArt() },
    Page("Carry on, it downloads by itself", "Progress shows in your notifications. Files land in Download/TubeNest, or in a folder you choose in Settings.") { ProgressArt() },
)

@Composable
fun Intro(onDone: () -> Unit) {
    val pager = rememberPagerState { pages.size }
    val scope = rememberCoroutineScope()
    val shape = LocalWindowShape.current
    val last = pager.currentPage == pages.lastIndex
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onDone() }
    val finish = { if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else onDone() }
    var dragging by remember { mutableStateOf(false) }
    val width = LocalWindowInfo.current.containerSize.width
    PredictiveBackHandler(dragging || pager.settledPage > 0) { drag ->
        val from = pager.settledPage
        var to = from
        dragging = true
        try {
            drag.travel(width) { // the pages stay under the finger
                val at = (from - it).coerceAtLeast(0f)
                pager.scrollToPage(at.roundToInt(), at - at.roundToInt())
            }
            to = (from - 1).coerceAtLeast(0)
        } finally {
            dragging = false
            scope.launch { pager.animateScrollToPage(to) }
        }
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()) {
        HorizontalPager(pager, Modifier.weight(1f)) { i ->
            val page = pages[i]
            // Art moves further than the text, which gives the swipe some depth.
            val art = @Composable {
                Box(Modifier.graphicsLayer {
                    val o = (pager.currentPage - i) + pager.currentPageOffsetFraction
                    translationX = -o * size.width * 0.35f
                    alpha = 1f - o.absoluteValue.coerceIn(0f, 1f)
                }, Alignment.Center) { page.art() }
            }
            val words = @Composable { centered: Boolean ->
                Column(horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start) {
                    val align = if (centered) TextAlign.Center else TextAlign.Start
                    Text(page.title, Modifier.widthIn(max = 420.dp), style = MaterialTheme.typography.displaySmall, textAlign = align)
                    Spacer(Modifier.height(12.dp))
                    Text(page.body, Modifier.widthIn(max = 420.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = align)
                }
            }
            if (shape.twoPane || shape.short) TwoPane(
                { Box(Modifier.fillMaxSize().padding(24.dp), Alignment.Center) { art() } },
                { Box(Modifier.fillMaxSize().padding(24.dp).verticalScroll(rememberScrollState()), Alignment.CenterStart) { words(false) } },
            ) else Column(Modifier.fillMaxSize().padding(horizontal = 28.dp).verticalScroll(rememberScrollState()), Arrangement.Center, Alignment.CenterHorizontally) {
                Box(Modifier.heightIn(min = 300.dp), Alignment.Center) { art() }
                Spacer(Modifier.height(28.dp))
                words(true)
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = if (shape.short) 8.dp else 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
                pages.indices.forEach { i ->
                    val w by animateDpAsState(if (i == pager.currentPage) 26.dp else 8.dp, label = "dot")
                    Box(Modifier.height(8.dp).width(w).background(if (i == pager.currentPage) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest, CircleShape))
                }
            }
            if (!last) TextButton(onDone) { Text("Skip", style = MaterialTheme.typography.labelLarge) }
            Spacer(Modifier.width(8.dp))
            PrimaryButton(if (last) "Get started" else "Next", { if (last) finish() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } })
        }
    }
}

@Composable
private fun loop(ms: Int): State<Float> =
    rememberInfiniteTransition(label = "loop").animateFloat(0f, 1f, infiniteRepeatable(tween(ms, easing = LinearEasing)), label = "t")

@Composable
private fun DropArt() {
    val drop by rememberInfiniteTransition(label = "drop").animateFloat(
        0f, 1f,
        infiniteRepeatable(keyframes { durationMillis = 2600; 0f at 0 using FastOutSlowInEasing; 1f at 620; 0.86f at 780; 1f at 940; 1f at 2600 }),
        label = "drop",
    )
    BrandTile(208.dp, drop = { drop })
}

@Composable
private fun ShareArt() {
    val t by loop(3600)
    val hot by remember { derivedStateOf { t in 0.12f..0.42f } }
    Column(Modifier.width(280.dp).card().padding(16.dp), Arrangement.spacedBy(12.dp)) {
        Box(Modifier.fillMaxWidth().height(110.dp).background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(14.dp)))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Chip(Icons.Rounded.Share, "Share", hot)
            Chip(Icons.Rounded.ContentCopy, "Copy link", false)
        }
        Row(
            Modifier.graphicsLayer {
                val a = ((t - 0.4f) / 0.12f).coerceIn(0f, 1f) * (1f - ((t - 0.93f) / 0.07f).coerceIn(0f, 1f))
                alpha = a; translationY = (1 - a) * 60f
            }.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(18.dp)).padding(12.dp),
            Arrangement.spacedBy(16.dp),
        ) {
            BrandTile(48.dp)
            repeat(3) { Box(Modifier.size(48.dp).background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(14.dp))) }
        }
    }
}

@Composable
private fun Chip(icon: ImageVector, text: String, hot: Boolean) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.background(if (hot) c.primaryContainer else c.surfaceContainerHighest, CircleShape).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        val tint = if (hot) c.onPrimaryContainer else c.onSurface
        Icon(icon, null, Modifier.size(16.dp), tint)
        Spacer(Modifier.width(6.dp))
        Text(text, color = tint, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun QualityArt() {
    val t by loop(6000)
    val rows = listOf("2160p" to "4K", "1080p" to "Full HD", "720p" to "HD", "144p" to "Smallest", "320 kbps" to "MP3")
    val on by remember { derivedStateOf { (t * rows.size).toInt().coerceIn(rows.indices) } }
    val c = MaterialTheme.colorScheme
    Column(Modifier.width(270.dp), Arrangement.spacedBy(8.dp)) {
        rows.forEachIndexed { i, (name, note) ->
            val pad by animateDpAsState(if (i == on) 0.dp else 14.dp, label = "row")
            Row(
                Modifier.padding(horizontal = pad).fillMaxWidth().background(if (i == on) c.primaryContainer else c.surfaceContainerHigh, RoundedCornerShape(16.dp)).padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val fg = if (i == on) c.onPrimaryContainer else c.onSurface
                Text(name, Modifier.weight(1f), fg, style = MaterialTheme.typography.titleMedium.tabular())
                if (i == rows.lastIndex) Icon(Icons.Rounded.MusicNote, null, Modifier.size(16.dp), fg)
                Text(note, color = fg.copy(alpha = 0.8f), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun ProgressArt() {
    val brushes = LocalBrushes.current
    val t by rememberInfiniteTransition(label = "p").animateFloat(0f, 1.25f, infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart), label = "p")
    val c = MaterialTheme.colorScheme
    Column(Modifier.width(290.dp), Arrangement.spacedBy(12.dp)) {
        listOf("Holiday song" to 1.25f, "Cooking class, part 2" to 1f, "Cricket highlights" to 0.8f).forEach { (name, speed) ->
            val percent by remember { derivedStateOf { ((t * speed).coerceIn(0f, 1f) * 100).toInt() } }
            Column(Modifier.fillMaxWidth().card().padding(14.dp), Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                    AnimatedContent(percent >= 100, label = "done") { done ->
                        if (done) Icon(Icons.Rounded.Check, null, Modifier.size(20.dp).background(c.secondary, CircleShape).padding(3.dp), c.onSecondary)
                        else Text("$percent%", style = MaterialTheme.typography.labelMedium.tabular(), color = c.primary)
                    }
                }
                Box(Modifier.fillMaxWidth().height(6.dp).drawBehind {
                    val p = (t * speed).coerceIn(0f, 1f)
                    val r = CornerRadius(size.height / 2)
                    drawRoundRect(c.surfaceContainerHighest, cornerRadius = r)
                    if (p > 0.02f) drawRoundRect(brushes.bright, size = Size(size.width * p, size.height), cornerRadius = r)
                })
            }
        }
    }
}
