package app.tubenest.ui.music

import app.tubenest.ui.rim
import app.tubenest.ui.LocalGlass
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import app.tubenest.ui.GlassSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tubenest.tube.Item
import app.tubenest.ui.tube.MenuRow

typealias Choice = Triple<ImageVector, String, () -> Unit>

/** A song's three dots, built like YouTube Music's: what is used most as [tiles], the rest as [rows]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongMenu(item: Item, liked: Boolean, onLike: () -> Unit, tiles: List<Choice>, rows: List<Choice>, onClose: () -> Unit) =
    GlassSheet(onClose, Modifier.padding(horizontal = 8.dp), rememberModalBottomSheetState(true), RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp), Color(0xFF1F1F1F), null) {
        Row(Modifier.padding(start = 16.dp, end = 4.dp).height(60.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(item.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                Text(item.under(), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
            }
            Top(if (liked) Icons.Rounded.ThumbUp else Icons.Outlined.ThumbUp, if (liked) "Remove like" else "Like this song", onLike)
            Top(Icons.Rounded.Close, "Close", onClose)
        }
        HorizontalDivider(color = Color(0xFF3A3A3A))
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(16.dp, 16.dp, 16.dp, 12.dp), Arrangement.spacedBy(16.dp)) {
                tiles.forEach { (icon, text, act) ->
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { act(); onClose() }, Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
                        Box(Modifier.fillMaxWidth().height(64.dp).background(if (LocalGlass.current) MaterialTheme.colorScheme.surfaceVariant else Color(0xFF333333), RoundedCornerShape(8.dp)).rim(RoundedCornerShape(8.dp)), Alignment.Center) { Icon(icon, null, Modifier.size(24.dp)) }
                        Text(text, Modifier.padding(bottom = 4.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            rows.forEach { (icon, text, act) -> MenuRow(icon, text) { act(); onClose() } }
        }
    }

@Composable
private fun Top(icon: ImageVector, label: String, onClick: () -> Unit) = Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick), Alignment.Center) { Icon(icon, label, Modifier.size(24.dp)) }
