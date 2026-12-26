package app.tubenest.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tubenest.core.Playing
import app.tubenest.tube.Deck
import app.tubenest.tube.Item
import app.tubenest.tube.Tube
import app.tubenest.ui.tube.Avatar
import app.tubenest.ui.tube.CommentsSheet
import app.tubenest.watch.Watch
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** On a Short: swipe up for the next one, tap to pause. The next one's still slides in, and stays until that one plays. */
@Composable
fun ShortControls(watch: Watch, deck: Deck, tube: Tube, now: Playing?, liked: Boolean, onLike: () -> Unit, onChannel: (Item) -> Unit, onShare: () -> Unit, onDownload: () -> Unit) {
    val q = deck.queue ?: return
    val item = q.item
    val about = deck.about
    val scope = rememberCoroutineScope()
    val off = remember { Animatable(0f) }
    var comments by remember { mutableStateOf(false) }
    val plays = now?.id == item.id && (now.playing || now.positionMs > 0)
    // Not forever: one that can't be played says why.
    var waited by remember(item.id) { mutableStateOf(false) }
    LaunchedEffect(item.id) { delay(5_000); waited = true }
    Box(
        Modifier.fillMaxSize().testTag("short").pointerInput(Unit) { detectTapGestures { watch.toggle() } }.pointerInput(Unit) {
            val speed = VelocityTracker()
            fun settle(v: Float) {
                val by = if (off.value < -size.height * 0.2f || v < -900) 1 else if (off.value > size.height * 0.2f || v > 900) -1 else 0
                val to = deck.queue?.let { it.at + by } ?: return
                scope.launch {
                    if (by != 0 && to in deck.queue!!.items.indices) { off.animateTo(-by * size.height.toFloat()); deck.jump(to); off.snapTo(0f) } else off.animateTo(0f)
                }
            }
            detectVerticalDragGestures({ speed.resetTracking() }, { settle(speed.calculateVelocity().y) }, { settle(0f) }) { c, dy -> c.consume(); speed.addPosition(c.uptimeMillis, c.position); scope.launch { off.snapTo(off.value + dy) } }
        },
    ) {
        if (!plays && !waited) Still(item.image, Modifier.fillMaxSize())
        q.items.getOrNull(q.at + 1)?.let { Still(it.image, Modifier.fillMaxSize().graphicsLayer { translationY = if (off.value < 0) size.height + off.value else size.height * 2 }) }
        q.items.getOrNull(q.at - 1)?.let { Still(it.image, Modifier.fillMaxSize().graphicsLayer { translationY = if (off.value > 0) off.value - size.height else size.height * 2 }) }
        if (plays && now?.playing == false && !now.waiting) Box(Modifier.align(Alignment.Center).size(72.dp).background(Color(0x80000000), CircleShape), Alignment.Center) { Icon(Icons.Rounded.PlayArrow, "Paused", Modifier.size(44.dp), Color.White) }
        if (now?.error?.isNotEmpty() == true) Text(now.error, Modifier.align(Alignment.Center).padding(40.dp), Color.White)
        Box(Modifier.size(56.dp).clickable(role = Role.Button) { deck.close() }, Alignment.Center) { Icon(Icons.Rounded.Close, "Close Shorts", Modifier.size(28.dp), Color.White) }
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(220.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xB3000000)))))
        Column(Modifier.align(Alignment.BottomEnd).padding(end = 6.dp, bottom = 96.dp), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) {
            Side(if (liked) Icons.Rounded.ThumbUp else Icons.Outlined.ThumbUp, about?.likes?.takeIf { l -> l.any { it.isDigit() } } ?: "Like", onLike)
            if (about?.comments != null) Side(Icons.AutoMirrored.Outlined.Comment, about.commentCount.ifEmpty { "Comments" }) { comments = true }
            Side(Icons.Outlined.Download, "Download", onDownload)
            Side(Icons.Outlined.Share, "Share", onShare)
        }
        Column(Modifier.align(Alignment.BottomStart).padding(start = 14.dp, end = 88.dp, bottom = 22.dp), Arrangement.spacedBy(8.dp)) {
            about?.channel?.let { c ->
                Row(Modifier.clickable { val v = item.copy(by = c.title, byId = c.id, avatar = c.image); deck.close(); onChannel(v) }, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    Avatar(c.image, c.title, 34.dp)
                    Text(c.title, color = Color.White, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Text(item.title, color = Color.White, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (now != null && now.durationMs > 0) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(now.positionMs.toFloat() / now.durationMs).height(2.dp).background(Color.White))
    }
    if (comments) about?.comments?.let { CommentsSheet(tube, it, about.commentCount) { comments = false } } ?: run { comments = false }
}

@Composable
private fun Still(url: String?, modifier: Modifier) = Box(modifier.background(Color.Black)) { AsyncImage(url, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }

@Composable
private fun Side(icon: ImageVector, text: String, onClick: () -> Unit) = Column(Modifier.widthIn(min = 72.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onClick).padding(4.dp), Arrangement.spacedBy(2.dp), Alignment.CenterHorizontally) {
    Box(Modifier.size(44.dp).background(Color(0x40000000), CircleShape), Alignment.Center) { Icon(icon, null, Modifier.size(26.dp), Color.White) }
    Text(text, color = Color.White, style = MaterialTheme.typography.labelMedium, maxLines = 1)
}
