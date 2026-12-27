package app.tubenest.ui

import android.content.Intent
import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import app.tubenest.App
import app.tubenest.core.formatBytes
import app.tubenest.data.AppSettings
import app.tubenest.update.Step
import app.tubenest.update.Update
import kotlinx.coroutines.launch

/** "Later" was tapped a short while ago, and nothing is on its way. */
fun Update.waits(s: AppSettings) = release == null || step == Step.IDLE && System.currentTimeMillis() < s.updateLater

/** What the update is doing, in one line. */
fun Update.line(checkedAt: Long): String {
    val now = System.currentTimeMillis()
    return problem ?: when {
        step == Step.CHECKING -> "Asking GitHub"
        step == Step.LOADING -> "Downloading, ${(done * 100).toInt()}%"
        step == Step.READY -> "Downloaded. Tap Install and confirm it in Android's window."
        release != null -> "PlayNKeep ${release.version} is ready, ${formatBytes(release.size)}"
        checkedAt == 0L -> "Looks for a new version once a day"
        now - checkedAt < DateUtils.MINUTE_IN_MILLIS -> "You have the newest version. Checked just now."
        else -> "You have the newest version. Checked ${DateUtils.getRelativeTimeSpanString(checkedAt, now, DateUtils.MINUTE_IN_MILLIS).toString().replaceFirstChar { it.lowercase() }}."
    }
}

/** Download, stop or install, whichever comes next. */
@Composable
fun UpdateButton(u: Update) {
    val updater = App.of(LocalContext.current).updater
    when (u.step) {
        Step.LOADING -> QuietButton("Cancel", { updater.cancel() })
        Step.READY -> QuietButton("Install", { updater.download() })
        else -> QuietButton("Update", { updater.download() }, enabled = u.step == Step.IDLE)
    }
}

/** On Home, while there is a new version. */
@Composable
fun UpdateCard(u: Update, modifier: Modifier = Modifier) {
    val release = u.release ?: return
    val c = MaterialTheme.colorScheme
    val context = LocalContext.current
    val app = App.of(context)
    Column(modifier.fillMaxWidth().card().padding(16.dp), Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.SystemUpdate, null, Modifier.size(24.dp), c.primary)
            Spacer(Modifier.width(14.dp))
            Column {
                Text("PlayNKeep ${release.version} is ready", style = MaterialTheme.typography.titleMedium)
                Text(if (u.step == Step.IDLE && u.problem == null) "${formatBytes(release.size)}. Your downloads and settings stay." else u.line(0), color = if (u.problem != null) c.error else c.onSurfaceVariant, style = MaterialTheme.typography.bodySmall.tabular())
            }
        }
        if (u.step == Step.LOADING) Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(c.surfaceContainerHighest)) {
            Box(Modifier.fillMaxWidth(u.done).fillMaxHeight().background(LocalBrushes.current.bright, CircleShape))
        }
        // Whole buttons go to the next line in a narrow window or with large text.
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            UpdateButton(u)
            TextButton({ runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, release.page.toUri())) } }) { Text("What's new", style = MaterialTheme.typography.labelLarge) }
            if (u.step == Step.IDLE) TextButton({ app.scope.launch { app.settings.setUpdateLater(System.currentTimeMillis() + LATER_MS) } }) { Text("Later", style = MaterialTheme.typography.labelLarge) }
        }
    }
}

private const val LATER_MS = 3 * DateUtils.DAY_IN_MILLIS
