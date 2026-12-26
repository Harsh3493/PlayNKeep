package app.tubenest.ui.player

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.PlayCircle
import app.tubenest.core.Site
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.SlowMotionVideo
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.tubenest.core.Playing
import app.tubenest.tube.Deck
import app.tubenest.tube.Repeat
import app.tubenest.watch.Watch

/** What was chosen, for this and all later videos. */
class PlayerChoices {
    /** "auto", "higher", "saver" or one of YouTube's names. */
    var quality by mutableStateOf("auto")
    var rate by mutableStateOf(1f)
    var captions by mutableStateOf<String?>(null)
}

private enum class Part { ALL, QUALITY, EXACT, SPEED, CAPTIONS, SLEEP, MORE }

private val SPEEDS = listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)

private fun speed(r: Float) = if (r == 1f) "Normal" else "${if (r % 1f == 0f) r.toInt().toString() else r.toString()}x"

/** The sheet behind the gear. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerMenu(watch: Watch, deck: Deck, now: Playing?, choices: PlayerChoices, onClose: () -> Unit) {
    var part by remember { mutableStateOf(Part.ALL) }
    fun done(what: () -> Unit) { what(); onClose() }
    ModalBottomSheet(onClose, Modifier.padding(horizontal = 8.dp), sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), shape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp), containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 8.dp)) {
            val label = now?.levels?.firstOrNull { it.first == now.level }?.second.orEmpty()
            when (part) {
                Part.ALL -> {
                    Line(Icons.Outlined.Tune, "Quality", when (choices.quality) { "auto" -> if (label.isEmpty()) "Auto" else "Auto ($label)"; "higher" -> "Higher picture quality"; "saver" -> "Data saver"; else -> label }) { part = Part.QUALITY }
                    Line(Icons.Outlined.SlowMotionVideo, "Playback speed", speed(choices.rate)) { part = Part.SPEED }
                    if (now?.captions?.isNotEmpty() == true) Line(Icons.Outlined.ClosedCaption, "Captions", now.captions.firstOrNull { it.first == choices.captions }?.second ?: "Off") { part = Part.CAPTIONS }
                    // A song has too few choices to hide any.
                    if (deck.queue?.site == Site.MUSIC) {
                        Line(Icons.Outlined.Repeat, "Loop song", if (deck.repeat == Repeat.ONE) "On" else "Off") { done { deck.repeat = if (deck.repeat == Repeat.ONE) Repeat.OFF else Repeat.ONE } }
                        Line(Icons.Outlined.Bedtime, "Sleep timer", when (val at = deck.sleepAt) { null -> "Off"; Long.MAX_VALUE -> "End of video"; else -> "${((at - System.currentTimeMillis()) / 60_000 + 1).coerceAtLeast(1)} min left" }) { part = Part.SLEEP }
                    } else Line(Icons.Outlined.Settings, "More", "") { part = Part.MORE }
                }
                Part.MORE -> {
                    if (deck.queue?.site != Site.MUSIC) Line(Icons.Outlined.PlayCircle, "Autoplay next video", if (deck.autoplay) "On" else "Off") { done { deck.autoplay = !deck.autoplay } }
                    Line(Icons.Outlined.Repeat, "Loop video", if (deck.repeat == Repeat.ONE) "On" else "Off") { done { deck.repeat = if (deck.repeat == Repeat.ONE) Repeat.OFF else Repeat.ONE } }
                    Line(Icons.Outlined.Bedtime, "Sleep timer", when (val at = deck.sleepAt) { null -> "Off"; Long.MAX_VALUE -> "End of video"; else -> "${((at - System.currentTimeMillis()) / 60_000 + 1).coerceAtLeast(1)} min left" }) { part = Part.SLEEP }
                }
                Part.QUALITY -> {
                    Head("Quality for all videos" + if (label.isEmpty()) "" else "  ·  $label")
                    fun pick(q: String) = done { choices.quality = q; watch.quality(level(q, now)) }
                    Pick("Auto", "Fits the picture to the connection", choices.quality == "auto") { pick("auto") }
                    Pick("Higher picture quality", "Uses more data", choices.quality == "higher") { pick("higher") }
                    Pick("Data saver", "Lower picture quality", choices.quality == "saver") { pick("saver") }
                    Pick("Advanced", "Choose an exact quality", choices.quality !in setOf("auto", "higher", "saver")) { part = Part.EXACT }
                }
                Part.EXACT -> {
                    Head("Quality for this video")
                    now?.levels.orEmpty().forEach { (name, text) -> Pick(text, null, choices.quality == name) { done { choices.quality = name; watch.quality(name) } } }
                    if (now?.levels.isNullOrEmpty()) Head("Not known yet. Try again when the video plays.")
                }
                Part.SPEED -> { Head("Playback speed"); SPEEDS.forEach { r -> Pick(speed(r), null, choices.rate == r) { done { choices.rate = r; watch.rate(r) } } } }
                Part.CAPTIONS -> {
                    Head("Captions")
                    Pick("Off", null, choices.captions == null) { done { choices.captions = null; watch.captions(null) } }
                    now?.captions.orEmpty().forEach { (code, name) -> Pick(name, null, choices.captions == code) { done { choices.captions = code; watch.captions(code) } } }
                }
                Part.SLEEP -> {
                    Head("Sleep timer")
                    listOf(null to "Off", 10 to "10 minutes", 15 to "15 minutes", 20 to "20 minutes", 30 to "30 minutes", 45 to "45 minutes", 60 to "1 hour", 0 to "End of video").forEach { (m, text) -> Pick(text, null, m == null && deck.sleepAt == null) { done { deck.sleepIn(m) } } }
                }
            }
        }
    }
}

/** YouTube's own name for a choice. The two in between depend on what the video has. */
fun level(choice: String, now: Playing?): String = when (choice) {
    "higher" -> now?.levels?.firstOrNull { (name) -> name in setOf("hd1080", "hd720") }?.first ?: "hd1080"
    "saver" -> now?.levels?.firstOrNull { (name) -> name in setOf("medium", "small") }?.first ?: "medium"
    else -> choice
}

@Composable
private fun Head(text: String) = Text(text, Modifier.padding(horizontal = 20.dp, vertical = 10.dp), style = MaterialTheme.typography.titleMedium)

@Composable
private fun Line(icon: ImageVector, title: String, value: String, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Icon(icon, null, Modifier.size(24.dp))
    Spacer(Modifier.width(20.dp))
    Text(title, style = MaterialTheme.typography.bodyLarge)
    Text(value, Modifier.weight(1f).padding(start = 12.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, textAlign = androidx.compose.ui.text.style.TextAlign.End)
}

@Composable
private fun Pick(title: String, more: String?, on: Boolean, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(role = Role.RadioButton, onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
) {
    if (on) Icon(Icons.Rounded.Check, "Chosen", Modifier.size(24.dp)) else Spacer(Modifier.width(24.dp))
    Spacer(Modifier.width(20.dp))
    Column {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        if (more != null) Text(more, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
}
