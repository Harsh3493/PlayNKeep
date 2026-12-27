package app.tubenest.ui

import app.tubenest.ui.tube.LocalUnder
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.tubenest.App
import app.tubenest.core.Site
import app.tubenest.data.AppSettings
import app.tubenest.data.Mine
import app.tubenest.ui.tube.Press
import app.tubenest.ui.tube.Red
import kotlinx.coroutines.launch

private class Question(val title: String, val text: String, val yes: String, val act: () -> Unit)

/** The settings of YouTube or of YouTube Music, opened from their own screens. */
@Composable
fun SiteSettings(site: Site, s: AppSettings, onBack: () -> Unit) {
    val app = App.of(LocalContext.current)
    val scope = rememberCoroutineScope()
    val music = site == Site.MUSIC
    val name = if (music) "YouTube Music" else "YouTube"
    var asks by remember { mutableStateOf<Question?>(null) }
    var checking by remember { mutableStateOf(false) }
    var rules by remember { mutableStateOf<String?>(null) }
    var cleared by remember { mutableStateOf(emptySet<Long>()) }

    @Composable
    fun Pausing(list: Long, title: String, off: String, on: String) {
        val paused = app.mine.isPaused(list, site)
        Switched(title, if (paused) on else off, paused) { scope.launch { app.settings.setPaused(app.mine.pauseKey(list, site), it) } }
    }

    @Composable
    fun Clearing(list: Long, title: String, text: String, question: String) =
        Line(title, if (list in cleared) "Cleared." else text) { asks = Question("$title?", question, "Clear") { app.mine.clear(list, site); app.tube.forget(); cleared = cleared + list } }

    Column(Modifier.fillMaxSize().then(if (LocalGlass.current) Modifier else Modifier.background(MaterialTheme.colorScheme.background))) {
        Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            Press(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onClick = onBack)
            Text("$name settings", Modifier.padding(start = 4.dp), style = MaterialTheme.typography.titleLarge, maxLines = 1)
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).testTag("siteSettings").padding(bottom = 140.dp + LocalUnder.current)) {
            Part("General")
            if (music) Switched("Floating download button", "Shown while a song plays small. Hold it to move it.", s.floatingDownload) { scope.launch { app.settings.setFloatingDownload(it) } }
            else {
                Switched("Background playback", if (s.backgroundVideo) "Videos go on with the screen off and in other apps" else "Videos pause when the screen goes off or you leave the app", s.backgroundVideo) { scope.launch { app.settings.setBackgroundVideo(it) } }
                if (LocalFloating.current.offered) Switched("Picture-in-picture", "Leaving the app shows the video in a small window", s.pipVideo) { scope.launch { app.settings.setPipVideo(it) } }
                Switched("Hide Shorts", "Leaves only normal videos", s.hideShorts) { scope.launch { app.settings.setHideShorts(it) } }
                Switched("Floating download button", "Shown on PlayNKeep's own pages while a video plays. Hold it to move it.", s.floatingVideo) { scope.launch { app.settings.setFloatingVideo(it) } }
            }
            Switched("Liquid Glass", "Clear, floating bars and menus that let the page shine through", if (music) s.glassMusic else s.glassVideo) { scope.launch { if (music) app.settings.setGlassMusic(it) else app.settings.setGlassVideo(it) } }
            HorizontalDivider()
            Part("History and privacy")
            Pausing(Mine.HISTORY, "Pause watch history", if (music) "Songs you play are remembered for Listen again" else "Videos you watch are remembered and shape your Home", if (music) "Paused. New songs aren't remembered." else "Paused. New videos aren't remembered.")
            Clearing(Mine.HISTORY, "Clear watch history", "Kept only on this phone", if (music) "Listen again on Home is then empty. Likes and playlists stay." else "Home then starts from the beginning with its suggestions. Likes, subscriptions and playlists stay.")
            Pausing(Mine.SEARCHES, "Pause search history", "What you search for is offered again", "Paused. New searches aren't remembered.")
            Clearing(Mine.SEARCHES, "Clear search history", "Kept only on this phone", "Your earlier $name searches are no longer offered.")
            HorizontalDivider()
            Part("If something is wrong")
            Line("Update ad rules", if (checking) "Checking..." else rules ?: "They refresh every day. Tap if ads come back.") {
                if (!checking) {
                    checking = true
                    scope.launch {
                        val ok = app.rules.refresh(force = true) == true
                        if (ok) app.watch.rulesChanged()
                        rules = if (ok) "Updated just now." else "Couldn't update. Check your internet connection."
                        checking = false
                    }
                }
            }
            if (!music) Line("Clear all YouTube data", "Also YouTube Music's: both histories, searches and cookies") {
                asks = Question("Clear all YouTube data?", "What plays now stops, and suggestions in YouTube and YouTube Music start from nothing. Your downloads, likes, subscriptions and playlists stay.", "Clear") { app.deck.close(); app.mine.forget(); app.tube.forget(); app.watch.clear() }
            }
        }
    }
    asks?.let { q ->
        AlertDialog(
            { asks = null }, title = { Text(q.title) }, text = { Text(q.text) },
            confirmButton = { TextButton({ asks = null; q.act() }) { Text(q.yes) } }, dismissButton = { TextButton({ asks = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Part(name: String) = Text(name, Modifier.padding(16.dp, 20.dp, 16.dp, 6.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.titleSmall)

@Composable
private fun Words(title: String, text: String, modifier: Modifier) = Column(modifier) {
    Text(title, style = MaterialTheme.typography.bodyLarge)
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun Line(title: String, text: String, onClick: () -> Unit) =
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 68.dp).padding(16.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) { Words(title, text, Modifier.weight(1f)) }

@Composable
private fun Switched(title: String, text: String, on: Boolean, onChange: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = onChange).heightIn(min = 68.dp).padding(16.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Words(title, text, Modifier.weight(1f).padding(end = 16.dp))
        if (LocalGlass.current) MaterialTheme(MaterialTheme.colorScheme.copy(primary = Red)) { Toggle(on, onChange) }
        else Switch(on, null, colors = SwitchDefaults.colors(checkedTrackColor = Red, checkedThumbColor = Color.White))
    }
