package app.tubenest.ui

import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.foundation.ScrollState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.produceState
import app.tubenest.core.folderLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.unit.dp
import app.tubenest.App
import app.tubenest.BuildConfig
import app.tubenest.core.MP3_BITRATES
import app.tubenest.core.qualityName
import app.tubenest.data.AppSettings
import app.tubenest.data.ColorTheme
import app.tubenest.data.ThemeMode
import app.tubenest.download.Engine
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(s: AppSettings, onGuide: () -> Unit, bottom: PaddingValues) {
    if (LocalWindowShape.current.twoPane) TwoPane({ SettingsList(s, null, bottom) }, { Guide(null, bottom) })
    else SettingsList(s, onGuide, bottom)
}

@Composable
private fun SettingsList(s: AppSettings, onGuide: (() -> Unit)?, bottom: PaddingValues) {
    val app = App.of(LocalContext.current)
    val scope = rememberCoroutineScope()
    var version by remember { mutableStateOf("") }
    var updating by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    var checkingRules by remember { mutableStateOf(false) }
    var rulesNote by remember { mutableStateOf<String?>(null) }
    var askClear by remember { mutableStateOf(false) }
    var cleared by remember { mutableStateOf(false) }
    LaunchedEffect(updating) { runCatching { app.engine.ready() }; version = app.engine.version() }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp).padding(bottom = bottom.calculateBottomPadding()), Arrangement.spacedBy(12.dp)) {
        Text("Settings", style = MaterialTheme.typography.headlineLarge)

        Heading("Downloads")
        Group {
            Pick("Parallel downloads", "How many run at the same time", Icons.Rounded.SwapVert, (1..6).toList(), s.maxParallel, { if (it == 3) "3 (default)" else "$it" }, { "$it" }) { scope.launch { app.settings.setMaxParallel(it) } }
            Line()
            Pick("Video quality", "Chosen first when it's available", Icons.Rounded.HighQuality, listOf(2160, 1440, 1080, 720, 480, 360, 240, 144), s.videoQuality, { q -> "${q}p" + (qualityName(q)?.let { ", $it" } ?: "") }, { "${it}p" }) { scope.launch { app.settings.setVideoQuality(it) } }
            Line()
            Pick("MP3 bitrate", "Higher sounds better and takes more space", Icons.Rounded.MusicNote, MP3_BITRATES, s.mp3Bitrate, { "$it kbps" }, { "$it kbps" }) { scope.launch { app.settings.setMp3Bitrate(it) } }
            Line()
            SaveTo(s.saveTo)
        }

        Heading("YouTube and YouTube Music")
        Group {
            Entry(
                "Floating download button", "Shown while music plays small, and on TubeNest's own pages. Hold it to move it.", Icons.Rounded.Download,
                Modifier.toggleable(s.floatingDownload, null, if (s.glass) null else ripple(), role = Role.Switch) { scope.launch { app.settings.setFloatingDownload(it) } },
            ) { Toggle(s.floatingDownload, { scope.launch { app.settings.setFloatingDownload(it) } }) }
            Line()
            Entry(
                "Hide Shorts", "Leaves only normal videos", Icons.Rounded.VisibilityOff,
                Modifier.toggleable(s.hideShorts, null, if (s.glass) null else ripple(), role = Role.Switch) { scope.launch { app.settings.setHideShorts(it) } },
            ) { Toggle(s.hideShorts, { scope.launch { app.settings.setHideShorts(it) } }) }
            Line()
            Entry("Ad rules", rulesNote ?: "Refresh themselves every day. Update them here if ads come back.", Icons.Rounded.Block) {
                QuietButton(if (checkingRules) "Checking" else "Update", {
                    checkingRules = true
                    scope.launch {
                        val ok = app.rules.refresh(force = true) == true
                        if (ok) app.watch.rulesChanged()
                        rulesNote = if (ok) "Updated just now." else "Couldn't update. Check your internet connection."
                        checkingRules = false
                    }
                }, enabled = !checkingRules)
            }
            Line()
            Entry("Clear YouTube data", if (cleared) "Cleared." else "Forgets what was watched, heard and searched for", Icons.Rounded.DeleteSweep) { QuietButton("Clear", { askClear = true }) }
        }
        if (askClear) BackDialog(
            { askClear = false }, "Clear YouTube data?", "What plays now stops, and suggestions start from nothing. Your downloads, likes, subscriptions and playlists stay.",
            confirm = { TextButton({ askClear = false; app.deck.close(); app.mine.forget(); app.tube.forget(); app.watch.clear(); cleared = true }) { Text("Clear") } },
            dismiss = { TextButton({ askClear = false }) { Text("Keep it") } },
        )

        Heading("Look")
        Group {
            Column(Modifier.padding(16.dp)) {
                Segmented(ThemeMode.entries, s.theme, { when (it) { ThemeMode.SYSTEM -> "System"; ThemeMode.LIGHT -> "Light"; ThemeMode.DARK -> "Dark" } }, { scope.launch { app.settings.setTheme(it) } }, Modifier.fillMaxWidth())
            }
            Line()
            Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) {
                Text("Colour theme", style = MaterialTheme.typography.titleMedium)
                Swatches(s.colors) { scope.launch { app.settings.setColors(it) } }
            }
            Line()
            Entry(
                "Larger controls", "Easier to tap on a car screen", Icons.Rounded.DirectionsCar,
                Modifier.toggleable(s.largeControls, null, if (s.glass) null else ripple(), role = Role.Switch) { scope.launch { app.settings.setLargeControls(it) } },
            ) { Toggle(s.largeControls, { scope.launch { app.settings.setLargeControls(it) } }) }
            Line()
            Entry(
                "Liquid Glass", if (Build.VERSION.SDK_INT >= 33) "Clear, floating controls that bend the light behind them" else "Clear, floating controls. Looks simpler on this Android version", Icons.Rounded.WaterDrop,
                Modifier.toggleable(s.glass, null, if (s.glass) null else ripple(), role = Role.Switch) { scope.launch { app.settings.setGlass(it) } },
            ) { Toggle(s.glass, { scope.launch { app.settings.setGlass(it) } }) }
        }

        Heading("Download engine")
        Group {
            Entry("yt-dlp $version", note ?: "Refreshes itself every few days. Update it here if downloads stop working.", Icons.Rounded.Autorenew) {
                QuietButton(if (updating) "Checking" else "Update", {
                    updating = true
                    scope.launch {
                        note = when (runCatching { app.engine.ready(); app.engine.update() }.getOrDefault(Engine.UpdateResult.FAILED)) {
                            Engine.UpdateResult.UPDATED -> "Updated just now."
                            Engine.UpdateResult.CURRENT -> "You already have the newest version."
                            Engine.UpdateResult.BUSY -> "Wait for running downloads to finish, then update."
                            Engine.UpdateResult.FAILED -> "Couldn't update. Check your internet connection."
                        }
                        updating = false
                    }
                }, enabled = !updating)
            }
        }

        Heading("Help")
        Group {
            if (onGuide != null) {
                Entry("App guide", "Everything TubeNest can do", Icons.AutoMirrored.Rounded.MenuBook, Modifier.pressable(RoundedCornerShape(0.dp), onClick = onGuide)) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null) }
                Line()
            }
            Entry("Show the intro again", null, Icons.Rounded.Slideshow, Modifier.pressable(RoundedCornerShape(0.dp)) { scope.launch { app.settings.setIntroDone(false) } }) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null) }
        }
        Text("TubeNest ${BuildConfig.VERSION_NAME}, for personal use", Modifier.padding(4.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Where the picker opens at first. It would otherwise start in a folder Android doesn't allow. */
private val defaultFolder = DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Download/TubeNest")

/** Files already saved stay where they are, and stay playable, because access to earlier folders is kept. */
@Composable
private fun SaveTo(chosen: String?) {
    val app = App.of(LocalContext.current)
    val scope = rememberCoroutineScope()
    var noPicker by remember { mutableStateOf(false) }
    val label = remember(chosen) { chosen?.let { runCatching { folderLabel(DocumentsContract.getTreeDocumentId(Uri.parse(it))) }.getOrNull() } }
    val usable by produceState(true, chosen) { value = chosen == null || withContext(Dispatchers.IO) { app.publisher.usable(chosen) } }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            app.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            scope.launch { app.settings.setSaveTo(uri.toString()) }
        }
    }
    val body = when {
        noPicker -> "This device has no folder picker, so files stay in Download/TubeNest"
        chosen == null -> "Download/TubeNest. Tap to choose another folder"
        !usable -> "Can't reach ${label ?: "this folder"}, so files go to Download/TubeNest. Tap to choose again"
        else -> label ?: "The folder you chose"
    }
    Entry("Download location", body, Icons.Rounded.Folder, Modifier.pressable(RoundedCornerShape(0.dp)) {
        noPicker = runCatching { picker.launch(chosen?.let(Uri::parse) ?: defaultFolder) }.isFailure
    }) {
        if (chosen != null) QuietButton("Reset", { scope.launch { app.settings.setSaveTo(null) } })
        else Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null)
    }
}

@Composable
private fun Swatches(value: ColorTheme, onPick: (ColorTheme) -> Unit) {
    val c = MaterialTheme.colorScheme
    val context = LocalContext.current
    val themes = ColorTheme.entries.filter { it != ColorTheme.WALLPAPER || wallpaperColors }
    Column(Modifier.selectableGroup(), Arrangement.spacedBy(12.dp)) {
        themes.chunked(4).forEach { row ->
            Row {
                row.forEach { t ->
                    val on = t == value
                    val brush = remember(t) {
                        if (t == ColorTheme.WALLPAPER && Build.VERSION.SDK_INT >= 31) dynamicLightColorScheme(context).let { Brush.linearGradient(listOf(it.inversePrimary, it.primary, it.tertiary)) }
                        else Brush.linearGradient(palette(t).bright)
                    }
                    Column(
                        Modifier.weight(1f).pressable(MaterialTheme.shapes.medium, role = Role.RadioButton) { onPick(t) }.semantics { selected = on }.padding(vertical = 6.dp),
                        Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally,
                    ) {
                        Box(Modifier.size(56.dp).border(2.dp, if (on) c.primary else Color.Transparent, CircleShape).padding(5.dp).background(brush, CircleShape), Alignment.Center) {
                            if (on) Box(Modifier.size(24.dp).background(Color(0xB3000000), CircleShape), Alignment.Center) { Icon(Icons.Rounded.Check, null, Modifier.size(16.dp), Color.White) }
                        }
                        Text(t.label, style = MaterialTheme.typography.labelMedium, color = if (on) c.onSurface else c.onSurfaceVariant, maxLines = 1)
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable private fun Group(content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth().card(), content = content)
@Composable private fun Line() = HorizontalDivider(Modifier.padding(start = 56.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

@Composable
private fun Entry(title: String, body: String?, icon: ImageVector, modifier: Modifier = Modifier, end: @Composable () -> Unit = {}) {
    val c = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth().defaultMinSize(minHeight = 64.dp).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(24.dp), c.primary)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (body != null) Text(body, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
        }
        end()
    }
}

@Composable
private fun <T> Pick(title: String, body: String, icon: ImageVector, options: List<T>, value: T, label: (T) -> String, short: (T) -> String, onPick: (T) -> Unit) {
    val menu = rememberMenu { options.map { o -> Choice(label(o), selected = o == value) { onPick(o) } } }
    val c = MaterialTheme.colorScheme
    Entry(title, body, icon, Modifier.menuTrigger(menu).pressable(RoundedCornerShape(0.dp), role = Role.DropdownList) { menu.open() }) {
        Box {
            val shape = if (LocalGlass.current) CircleShape else RoundedCornerShape(12.dp)
            Row(Modifier.menuAnchor(menu).background(c.surfaceContainerHighest, shape).rim(shape).padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(short(value), style = MaterialTheme.typography.labelLarge.tabular())
                Icon(Icons.Rounded.ExpandMore, null, Modifier.size(20.dp))
            }
            PlainMenu(menu)
        }
    }
}

private class Topic(val icon: ImageVector, val title: String, val body: String)

private val topics = listOf(
    Topic(Icons.Rounded.SmartDisplay, "YouTube and Music in TubeNest", "Tap YouTube or YouTube Music on Home. No account is needed. Play something, then tap Download under the video, or above the time bar of a song. While music plays small, a floating Download button does the same. Hold it and move it if it is in the way, or turn it off in Settings.\n\nThe sound goes on when you leave, open another app or lock the phone. Stop it with the cross in the bar at the bottom of TubeNest."),
    Topic(Icons.Rounded.Swipe, "Moving around in the player", "Swipe the video down to make it small and keep searching. Tap it to make it large again, or swipe it away to close it. Swipe up, or turn the phone, for the full screen.\n\nDouble tap the left or right side to skip 10 seconds. Hold a finger on the video for double speed. The gear on the video has quality, speed, captions and a sleep timer.\n\nIn YouTube Music, swipe the cover sideways for the next song and up for what comes next."),
    Topic(Icons.Rounded.Subscriptions, "Subscriptions, likes and playlists", "Subscribe, Like and Save work without an account and stay on this phone. Find them under You in YouTube and under Library in YouTube Music. Home suggests videos from what was watched here. Comments can be read, not written."),
    Topic(Icons.Rounded.Block, "If ads come back", "YouTube changes often. In Settings, tap Update next to Ad rules, then close and open the video again. If that doesn't help, a newer TubeNest is needed."),
    Topic(Icons.Rounded.Share, "Download from the YouTube app", "Open a video in YouTube, tap Share and pick TubeNest. If you don't see it, tap More at the end of the row. The quality list opens over YouTube, and you can keep watching after you tap Download."),
    Topic(Icons.Rounded.TouchApp, "Download with a link", "Copy a video's link, open TubeNest and tap Paste link. Normal videos and Shorts both work."),
    Topic(Icons.AutoMirrored.Rounded.PlaylistPlay, "Whole playlists and albums", "Share a playlist from YouTube or YouTube Music, pick one quality and untick what you don't want. When you share a video from inside a playlist, tap Get the whole playlist. The files go in their own folder, numbered in the playlist's order. Watch later, Liked and endless mixes can't be downloaded."),
    Topic(Icons.Rounded.HighQuality, "Choose a video quality", "Tap Download as soon as the list opens, or wait a few seconds to see the size of every quality the video really has, from 4K down to 144p. If it doesn't have the one you picked, you get the next lower one."),
    Topic(Icons.AutoMirrored.Rounded.VolumeOff, "Video without sound", "In the Video tab pick No sound to save only the picture."),
    Topic(Icons.Rounded.SurroundSound, "5.1 surround sound", "When a video really has 5.1 sound, a switch for it appears in the quality list. It is off, so you get normal stereo. Turn it on for a TV or home theatre that supports Dolby. Most videos don't have it, even some with 5.1 in the title."),
    Topic(Icons.Rounded.ContentCut, "Only a part of a video", "In the quality list pick Only a part, then type the start and end or drag the two handles. Type 130 for 1:30. It works for videos and MP3s. If you pause a part, it starts again from its beginning."),
    Topic(Icons.Rounded.MusicNote, "Music as MP3", "Pick the MP3 tab, then a bitrate from 320 to 64 kbps. Title, artist and cover picture are saved in the file."),
    Topic(Icons.Rounded.Notifications, "Follow the progress", "Each download has its own notification with percent, speed and time left. When it ends, a notification tells you if it is complete, failed, paused or cancelled. The same is shown on Home and in Downloads."),
    Topic(Icons.Rounded.Pause, "Pause, resume and try again", "Pause from the app or the notification. Resume continues from where it stopped. If the internet drops, tap the retry button."),
    Topic(Icons.Rounded.SwapVert, "Several downloads at once", "Three run together by default and the rest wait their turn. Change this from 1 to 6 under Parallel downloads."),
    Topic(Icons.Rounded.Folder, "Find your files", "Open your file manager and go to Download, then TubeNest. Videos are in Video, music is in Audio. File names contain the title and the quality.\n\nTo save somewhere else, such as an SD card, tap Download location in Settings and choose a folder. Android doesn't allow the Download folder itself, but any folder inside it works. Files you already have stay where they are.\n\nIf you delete a file in another app, it also disappears from TubeNest. Restore it from the trash and it comes back."),
    Topic(Icons.Rounded.DirectionsCar, "In the car", "Android Auto: your MP3s appear under TubeNest. Because this app isn't from the Play Store, first open Android Auto settings on the phone, tap the version 10 times, open Developer settings and turn on Unknown sources.\n\nAndroid car screen: install the same app file on it. Turn on Larger controls if buttons feel small."),
    Topic(Icons.Rounded.Palette, "Change the colours", "In Settings, under Look, choose light or dark and a colour theme. Wallpaper takes the colours from your wallpaper on Android 12 and newer."),
    Topic(Icons.Rounded.Devices, "Tablets, foldables and split screen", "The layout rearranges itself when you rotate, unfold or share the screen with another app."),
    Topic(Icons.Rounded.Autorenew, "If downloads stop working", "YouTube changes often. Tap Update under Download engine in Settings, then try again. Private, members-only and live videos can't be downloaded."),
)

@Composable
fun Guide(onBack: (() -> Unit)?, bottom: PaddingValues) {
    var open by rememberSaveable { mutableIntStateOf(0) }
    val scroll = remember { ScrollState(0) } // not saved like the other pages' places, so every visit starts at the top
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(20.dp).padding(bottom = bottom.calculateBottomPadding()), Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) { RoundIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack); Spacer(Modifier.width(12.dp)) }
            Text("App guide", style = MaterialTheme.typography.headlineLarge)
        }
        Spacer(Modifier)
        topics.forEachIndexed { i, t ->
            val on = open == i
            val turn by animateFloatAsState(if (on) 180f else 0f, label = "arrow")
            Column(Modifier.fillMaxWidth().pressable(MaterialTheme.shapes.large) { open = if (on) -1 else i }.card().padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(t.icon, null, tint = MaterialTheme.colorScheme.primary)
                    Text(t.title, Modifier.weight(1f).padding(horizontal = 14.dp), style = MaterialTheme.typography.titleMedium)
                    Icon(Icons.Rounded.ExpandMore, if (on) "Close" else "Open", Modifier.graphicsLayer { rotationZ = turn })
                }
                AnimatedVisibility(on) { Text(t.body, Modifier.padding(start = 38.dp, top = 10.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }
}
