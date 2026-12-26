package app.tubenest.ui

import app.tubenest.core.Surround
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.foundation.selection.toggleable
import android.media.MediaCodecList
import androidx.compose.ui.draw.clip
import app.tubenest.core.Lock
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material.icons.rounded.Close
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material3.TextButton
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tubenest.data.Status
import app.tubenest.data.existing
import app.tubenest.playback.play
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.SheetValue
import androidx.compose.material3.BottomSheetDefaults
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import app.tubenest.App
import app.tubenest.core.MP3_BITRATES
import app.tubenest.core.VideoDetails
import app.tubenest.core.Links
import app.tubenest.core.PlaylistDetails
import app.tubenest.core.previewDetails
import app.tubenest.core.Clip
import app.tubenest.core.formatDuration
import app.tubenest.core.parseTime
import app.tubenest.core.typedTime
import app.tubenest.core.formatBytes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Timelapse
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import app.tubenest.core.friendlyError
import app.tubenest.core.qualityName
import app.tubenest.data.AppSettings
import app.tubenest.data.DownloadItem
import app.tubenest.data.Kind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch

private sealed interface Load {
    data object List : Load
    data class Failed(val message: String) : Load
    data class Locked(val id: String, val lock: Lock, val title: String, val author: String) : Load
    data class Video(val video: VideoDetails) : Load
    data class Playlist(val playlist: PlaylistDetails) : Load
}

/** Quality picker shown over the app, or over YouTube when the link was shared. [text] is whatever was shared or pasted. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadSheet(text: String?, settings: AppSettings, onClosed: (queued: Int) -> Unit) {
    val context = LocalContext.current
    val app = App.of(context)
    LaunchedEffect(Unit) { app.queue.refresh() } // so that files deleted elsewhere don't count as downloaded
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val shared = remember(text) { Links.shared(text) }
    var attempt by remember { mutableIntStateOf(0) }
    var wholeList by rememberSaveable { mutableStateOf(shared?.videoId == null) }
    // A video can be chosen and started straight away; what YouTube really offers replaces this a few seconds later.
    fun first(): Load = when {
        shared == null -> Load.Failed(linkProblem(text))
        wholeList -> Load.List
        else -> Load.Video(previewDetails(shared.videoId!!, "", ""))
    }
    var load by remember { mutableStateOf(first()) }

    /** Keeps the title that is on the screen already. */
    fun locked(id: String, lock: Lock) = (load as? Load.Video)?.video.let { Load.Locked(id, lock, it?.title.orEmpty(), it?.author.orEmpty()) }

    LaunchedEffect(shared, wholeList, attempt) {
        if (shared == null) return@LaunchedEffect
        load = first()
        try {
            if (wholeList) {
                val p = app.engine.playlist(shared.playlistId!!)
                load = if (p.entries.isEmpty()) Load.Failed("There's nothing to download in this playlist. It may be empty or private.") else Load.Playlist(p)
                return@LaunchedEffect
            }
            val id = shared.videoId!!
            val title = launch {
                app.engine.headline(id)?.let { h ->
                    load = (load as? Load.Locked)?.copy(title = h.title, author = h.author) ?: Load.Video(previewDetails(id, h.title, h.author))
                }
            }
            val lock = launch { app.engine.lock(id)?.let { load = locked(id, it) } }
            val v = app.engine.details(id)
            title.cancelAndJoin()
            lock.cancelAndJoin()
            load = when {
                v.live -> Load.Failed("This is a live stream or hasn't started yet. Try again after it ends.")
                v.videos.isEmpty() && v.mp3SourceId == null -> Load.Failed("YouTube didn't offer any file for this video. Try again later.")
                else -> Load.Video(v.copy(thumbnail = Links.thumbnail(id))) // the same small picture, so it doesn't blink
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w("DownloadSheet", "lookup failed", e)
            val lock = Lock.of(e.message)
            if (load !is Load.Locked) load = if (lock != null && shared.videoId != null && !wholeList) locked(shared.videoId, lock) else Load.Failed(friendlyError(e.message))
        }
    }
    val start = { items: List<DownloadItem> ->
        app.queue.enqueue(items)
        scope.launch { sheet.hide() }.invokeOnCompletion { onClosed(items.size) }
        Unit
    }

    val toVideo = wholeList && shared?.videoId != null
    var closing by remember { mutableStateOf<Animatable<Float, AnimationVector1D>?>(null) }
    var solid by remember { mutableFloatStateOf(1f) }
    // Four fifths of the screen at most, so YouTube stays in sight above it. All of it when the phone lies on its side.
    val screen = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    val tallest = if (screen < 480.dp) screen else screen * 0.8f
    ModalBottomSheet(
        onDismissRequest = { onClosed(0) },
        // Closed with its button, Back or a tap above it. A swipe only scrolls.
        sheetGesturesEnabled = false, dragHandle = null,
        // Always below the status bar.
        contentWindowInsets = { WindowInsets(0) },
        modifier = Modifier.statusBarsPadding().graphicsLayer { translationY = (closing?.value ?: 0f) * 160.dp.toPx() }, // sinks with the finger
        sheetState = sheet, containerColor = MaterialTheme.colorScheme.background.copy(alpha = solid), contentColor = MaterialTheme.colorScheme.onBackground, sheetMaxWidth = 760.dp,
        scrimColor = if (LocalGlass.current) Color.Black.copy(alpha = 0.2f) else BottomSheetDefaults.ScrimColor,
    ) {
        blurBehind(sheet.targetValue != SheetValue.Hidden).let { SideEffect { solid = it } }
        // Back from a playlist that was opened from a video slides it away and shows the video again; otherwise it closes the sheet.
        val leaving = backProgress(toVideo) { wholeList = false }
        val shut: () -> Unit = { scope.launch { sheet.hide() }.invokeOnCompletion { onClosed(0) } }
        val close = backProgress(!toVideo) { shut() }
        SideEffect { closing = close }
        val openList = { scope.launch { leaving.snapTo(0f) }; wholeList = true }
        AnimatedContent(
            load, Modifier.heightIn(max = tallest).navigationBarsPadding(),
            transitionSpec = { fadeIn(tween(220, 60)) togetherWith fadeOut(tween(120)) using SizeTransform(clip = false) { _, _ -> tween(320, easing = FastOutSlowInEasing) } }, contentKey = { it::class }, label = "sheet") { l ->
            Box(Modifier.graphicsLayer { if (l !is Load.Video) translationX = leaving.value * size.width }) {
            when (l) {
                Load.List -> Busy(shut)
                is Load.Failed -> Failed(l.message, shut, retry = if (shared != null) ({ attempt++ }) else null)
                is Load.Locked -> LockedVideo(l, shut)
                is Load.Video -> Picker(l.video, shared?.music == true, settings, wholeList = if (shared?.playlistId != null) openList else null, onClose = shut, onPlay = { play(context, null, it); onClosed(0) }) { start(listOf(it)) }
                is Load.Playlist -> PlaylistPicker(l.playlist, shared?.music == true, settings, shut, start)
            }
            }
        }
    }
}

/** Asks once for notifications (or storage on old Android), then goes ahead whatever the answer was. */
@Composable
fun withStoragePermission(go: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { go() }
    return {
        val need = when {
            Build.VERSION.SDK_INT >= 33 -> Manifest.permission.POST_NOTIFICATIONS
            Build.VERSION.SDK_INT <= 28 -> Manifest.permission.WRITE_EXTERNAL_STORAGE
            else -> null
        }
        if (need != null && ContextCompat.checkSelfPermission(context, need) != PackageManager.PERMISSION_GRANTED) permission.launch(need) else go()
    }
}

/** Says that this is on the phone already. */
@Composable
internal fun Owned(text: String) = Row(verticalAlignment = Alignment.CenterVertically) {
    val c = MaterialTheme.colorScheme
    Icon(Icons.Rounded.DownloadDone, null, Modifier.size(18.dp), c.secondary)
    Spacer(Modifier.width(8.dp))
    Text(text, color = c.secondary, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** What the sheet is about, with the close button. Stays put while everything below it scrolls. */
@Composable
internal fun SheetTop(onClose: () -> Unit, content: @Composable RowScope.() -> Unit) = Row(Modifier.fillMaxWidth().padding(top = 20.dp).testTag("sheetTitle")) {
    Row(Modifier.weight(1f).align(Alignment.CenterVertically), verticalAlignment = Alignment.CenterVertically, content = content)
    Spacer(Modifier.width(8.dp))
    RoundIconButton(Icons.Rounded.Close, "Close", onClose)
}

/** Room between the pinned top and what scrolls under it. */
internal val UNDER_TOP = 14.dp

/** Fades the upper edge out as [scrolled] (in pixels) grows, so the contents slip softly under the pinned top. */
internal fun Modifier.fadeTop(scrolled: () -> Int) = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    val fade = scrolled().toFloat().coerceAtMost(32.dp.toPx())
    if (fade > 0f) drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black), 0f, fade), blendMode = BlendMode.DstIn)
}

@Composable
private fun Busy(onClose: () -> Unit) = Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp), Arrangement.spacedBy(14.dp)) {
    SheetTop(onClose) {
        Skeleton(Modifier.width(132.dp).height(74.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) {
            Skeleton(Modifier.fillMaxWidth().height(16.dp))
            Skeleton(Modifier.fillMaxWidth(0.6f).height(16.dp))
        }
    }
    Skeleton(Modifier.fillMaxWidth().height(56.dp))
    repeat(2) { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { repeat(3) { Skeleton(Modifier.weight(1f).height(72.dp)) } } }
    Text("Reading the playlist", Modifier.fillMaxWidth(), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Instead of the choices, because there is nothing to choose. */
@Composable
private fun LockedVideo(v: Load.Locked, onClose: () -> Unit) = Column(
    Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 32.dp), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally,
) {
    SheetTop(onClose) {
        ThumbBox(Links.thumbnail(v.id), Modifier.width(132.dp))
        Spacer(Modifier.width(14.dp))
        Column {
            Text(v.title.ifEmpty { "YouTube video" }, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (v.author.isNotEmpty()) Text(v.author, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    Spacer(Modifier.height(6.dp))
    Icon(Icons.Rounded.Lock, null, Modifier.size(44.dp), MaterialTheme.colorScheme.error)
    Text(v.lock.title, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge)
    Text(v.lock.text, Modifier.padding(horizontal = 12.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Failed(message: String, onClose: () -> Unit, retry: (() -> Unit)?) = Column(
    Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 32.dp), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally,
) {
    SheetTop(onClose) {}
    Icon(Icons.Rounded.CloudOff, null, Modifier.size(44.dp), MaterialTheme.colorScheme.error)
    Text(message, Modifier.padding(horizontal = 12.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
    if (retry != null) QuietButton("Try again", retry, icon = Icons.Rounded.Refresh)
}

@Composable
private fun Picker(v: VideoDetails, music: Boolean, settings: AppSettings, wholeList: (() -> Unit)?, onClose: () -> Unit, onPlay: (DownloadItem) -> Unit, onStart: (DownloadItem) -> Unit) {
    val context = LocalContext.current
    var wantedKind by rememberSaveable { mutableStateOf(if (music) Kind.AUDIO else Kind.VIDEO) }
    var sound by rememberSaveable { mutableStateOf(true) }
    var wantsSurround by rememberSaveable { mutableStateOf(false) }
    // Kept as wished for, because the real list may arrive after the choice and lack that quality.
    var wanted by rememberSaveable { mutableIntStateOf(settings.videoQuality) }
    var kbps by rememberSaveable { mutableIntStateOf(settings.mp3Bitrate) }
    val kind = if (v.videos.isEmpty()) Kind.AUDIO else wantedKind
    val option = v.option(wanted)
    val quality = option?.quality ?: 0

    // Only when the video really has it, and there is a separate sound track to choose.
    val surround = v.surround?.takeIf { kind == Kind.VIDEO && sound && option?.muxed == false }
    val inSurround = surround != null && wantsSurround

    var part by rememberSaveable { mutableStateOf(false) }
    var from by rememberSaveable { mutableStateOf("") }
    var to by rememberSaveable { mutableStateOf("") }
    val problem = if (part) Clip.problem(parseTime(from), parseTime(to), v.durationSec) else null
    val clip = if (part && problem == null) Clip.of(parseTime(from), parseTime(to), v.durationSec) else null

    fun sized(whole: Long) = if (clip == null || v.durationSec <= 0) whole else whole * clip.length(v.durationSec) / v.durationSec
    val bytes = sized(if (kind == Kind.AUDIO) v.mp3Bytes(kbps) else option?.let { v.videoBytes(it, sound, inSurround) } ?: 0)
    // Room for the pieces, the joined file and the copy into Download.
    val space = remember { context.filesDir.usableSpace }
    val fits = bytes * 2 < space

    val item = v.choose(kind, if (kind == Kind.AUDIO) kbps else wanted, sound, inSurround)?.let { c ->
        DownloadItem(
            videoId = v.id, title = v.title.ifEmpty { "YouTube video" }, author = v.author, thumbnail = v.thumbnail, durationSec = clip?.length(v.durationSec) ?: v.durationSec,
            kind = kind, quality = c.quality, withSound = c.withSound, format = if (v.preview) "" else c.format, expectedBytes = sized(c.bytes),
            startSec = clip?.start, endSec = clip?.end, surround = inSurround,
        )
    }
    val start = withStoragePermission { item?.let(onStart) }
    val app = App.of(context)
    val mine by app.queue.items.collectAsStateWithLifecycle()
    val copy = remember(mine, item) { item?.let { mine.orEmpty().existing(it, anyQuality = v.preview) } }
    var ask by remember { mutableStateOf<DownloadItem?>(null) }
    ask?.let { old ->
        val done = old.status == Status.DONE
        BackDialog(
            { ask = null }, if (done) "Already downloaded" else "Already in your downloads",
            if (done) "You have this ${if (old.kind == Kind.AUDIO) "song" else "video"} as ${old.tag}, ${formatBytes(old.fileBytes)}. Downloading it again saves a second copy."
            else "This is already in your list as ${old.tag} and hasn't finished yet. Downloading it again saves a second copy.",
            confirm = {
                if (done) TextButton({ ask = null; if (old.stillThere(app)) onPlay(old) }) { Text("Play it") }
                TextButton({ ask = null; start() }) { Text("Download again") }
            },
            dismiss = { TextButton({ ask = null }) { Text("Cancel") } },
        )
    }

    val top: @Composable () -> Unit = {
        SheetTop(onClose) {
            ThumbBox(v.thumbnail, Modifier.width(132.dp)) { if (v.durationSec > 0) DurationChip(v.durationSec, Modifier.align(Alignment.BottomEnd)) }
            Spacer(Modifier.width(14.dp))
            Column {
                if (v.title.isEmpty()) {
                    Skeleton(Modifier.fillMaxWidth().height(16.dp))
                    Spacer(Modifier.height(8.dp))
                    Skeleton(Modifier.fillMaxWidth(0.6f).height(16.dp))
                } else Text(v.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(v.author, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    val head: @Composable () -> Unit = {
        if (copy != null) Owned(if (copy.status == Status.DONE) "Already downloaded, ${copy.tag}" else "Already in your downloads, ${copy.tag}")
        if (wholeList != null) QuietButton("Get the whole playlist", wholeList, Modifier.fillMaxWidth(), Icons.AutoMirrored.Rounded.PlaylistPlay)
        if (v.videos.isNotEmpty()) Segmented(
            Kind.entries, kind, { if (it == Kind.VIDEO) "Video" else "MP3" }, { wantedKind = it }, Modifier.fillMaxWidth(),
            icon = { if (it == Kind.VIDEO) Icons.Rounded.Movie else Icons.Rounded.MusicNote },
        )
        if (kind == Kind.VIDEO && option?.muxed == false) Segmented(
            listOf(true, false), sound, { if (it) "With sound" else "No sound" }, { sound = it }, Modifier.fillMaxWidth(),
            icon = { if (it) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff },
        )
        if (surround != null) SurroundSwitch(surround, wantsSurround) { wantsSurround = it }
        Segmented(
            listOf(false, true), part, { if (it) "Only a part" else "Full length" }, { part = it }, Modifier.fillMaxWidth(),
            icon = { if (it) Icons.Rounded.ContentCut else Icons.Rounded.Timelapse },
        )
        AnimatedVisibility(part) { PartPicker(from, to, v.durationSec, problem, { from = it }, { to = it }) }
    }
    val choices: @Composable () -> Unit = {
        AnimatedContent(kind, Modifier.animateContentSize(spring(1f, Spring.StiffnessMediumLow)), transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "kind") { k ->
            if (k == Kind.VIDEO) Tiles(v.videos, { it.quality == quality }, { wanted = it.quality }) { o ->
                Triple("${o.quality}p", listOfNotNull(qualityName(o.quality), if (o.fps > 30) "${o.fps} fps" else null).joinToString(", "), if (v.preview) "Checking size" else formatBytes(sized(v.videoBytes(o, sound, inSurround))))
            } else Tiles(MP3_BITRATES, { it == kbps }, { kbps = it }) { b ->
                Triple("$b kbps", when (b) { 320 -> "Best"; 256 -> "High"; 192 -> "Balanced"; 128 -> "Normal"; 96 -> "Small"; else -> "Speech" }, if (v.preview) "Checking size" else formatBytes(sized(v.mp3Bytes(b))))
            }
        }
    }
    val button: @Composable () -> Unit = {
        PrimaryButton(
            when {
                !fits -> "Not enough free space"
                bytes > 0 -> "Download, about ${formatBytes(bytes)}"
                kind == Kind.AUDIO -> "Download MP3, $kbps kbps"
                else -> "Download in ${quality}p"
            },
            { if (copy != null) ask = copy else start() }, Modifier.fillMaxWidth(), Icons.Rounded.Download, enabled = fits && item != null && problem == null,
        )
    }

    val left = rememberScrollState()
    val right = rememberScrollState()
    Column(Modifier.imePadding().padding(horizontal = 20.dp).padding(bottom = 16.dp)) {
        top()
        BoxWithConstraints(Modifier.weight(1f, fill = false)) {
            if (maxWidth >= 600.dp) Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Column(Modifier.weight(1f).fadeTop { left.value }.verticalScroll(left).padding(top = UNDER_TOP), Arrangement.spacedBy(12.dp)) { head(); button() }
                Column(Modifier.weight(1f).fadeTop { right.value }.verticalScroll(right).padding(top = UNDER_TOP)) { choices() }
            } else Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                // The button stays put while the qualities scroll.
                Column(Modifier.weight(1f, fill = false).fadeTop { left.value }.verticalScroll(left).padding(top = UNDER_TOP), Arrangement.spacedBy(14.dp)) { head(); choices() }
                button()
            }
        }
    }
}

@Composable
private fun SurroundSwitch(track: Surround, on: Boolean, onChange: (Boolean) -> Unit) {
    val c = MaterialTheme.colorScheme
    val name = when { track.codec.startsWith("ac-3") -> "Dolby Digital"; track.codec.startsWith("ec-3") -> "Dolby Digital Plus"; else -> "6 channels" }
    // Without a decoder the video plays silently, here and in most other players on this phone.
    val plays = remember(track.codec) {
        val type = when { track.codec.startsWith("ac-3") -> "audio/ac3"; track.codec.startsWith("ec-3") -> "audio/eac3"; else -> return@remember true }
        MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.any { i -> !i.isEncoder && i.supportedTypes.any { it.equals(type, true) } }
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(c.surfaceContainerHigh).toggleable(on, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.SurroundSound, null, Modifier.size(22.dp), c.primary)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text("5.1 surround sound", style = MaterialTheme.typography.titleSmall)
            Text(
                if (plays) "$name, for a TV or home theatre" else "$name. This phone can't play it, only a TV or home theatre can.",
                style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant,
            )
        }
        Toggle(on, onChange)
    }
}

/** Start and end of the part to download. The slider needs the video's length, which arrives a few seconds after the sheet. */
@Composable
private fun PartPicker(from: String, to: String, durationSec: Long, problem: String?, onFrom: (String) -> Unit, onTo: (String) -> Unit) {
    val c = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TimeField("Start", from, "0:00", problem != null, onFrom, Modifier.weight(1f))
            TimeField("End", to, if (durationSec > 0) formatDuration(durationSec) else "To the end", problem != null, onTo, Modifier.weight(1f))
        }
        if (durationSec > 1) {
            val a = (parseTime(from) ?: 0).coerceIn(0, durationSec)
            val b = (parseTime(to) ?: durationSec).coerceIn(a, durationSec)
            TrimBar(a, b, durationSec, { onFrom(formatDuration(it)) }, { onTo(formatDuration(it)) })
        }
        Text(
            problem ?: Clip.of(parseTime(from), parseTime(to), durationSec)?.let { clip ->
                val sec = if (clip.end == null && durationSec <= 0) 0 else clip.length(durationSec)
                if (sec > 0) "Saves ${formatDuration(sec)}, ${clip.label}" else "Saves ${clip.label} to the end"
            } ?: "Type the times or drag the handles. 130 means 1:30.",
            color = if (problem != null) c.error else c.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun TimeField(label: String, value: String, hint: String, wrong: Boolean, onChange: (String) -> Unit, modifier: Modifier) = OutlinedTextField(
    TextFieldValue(value, TextRange(value.length)), { if (it.text != value) onChange(typedTime(it.text)) }, modifier,
    label = { Text(label) }, placeholder = { Text(hint) }, isError = wrong, singleLine = true, shape = MaterialTheme.shapes.medium,
    textStyle = MaterialTheme.typography.titleMedium.tabular(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
)

@Composable
internal fun <T> Tiles(items: List<T>, selected: (T) -> Boolean, onSelect: (T) -> Unit, text: (T) -> Triple<String, String, String>) {
    val c = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(18.dp)
    BoxWithConstraints {
        val columns = if (maxWidth < 330.dp) 2 else 3
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items.chunked(columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { item ->
                        val on = selected(item)
                        val (title, note, size) = text(item)
                        val bg by animateColorAsState(if (on) c.primaryContainer else c.surfaceContainerLow, label = "tile")
                        val line by animateColorAsState(if (on) c.primary else c.outlineVariant, label = "tile line")
                        val fg = if (on) c.onPrimaryContainer else c.onSurface
                        Column(
                            Modifier.weight(1f).pressable(shape, role = Role.RadioButton) { onSelect(item) }.semantics { this.selected = on }
                                .background(bg).border(if (on) 2.dp else 1.dp, line, shape)
                                .defaultMinSize(minHeight = 76.dp).padding(horizontal = 12.dp, vertical = 10.dp),
                            Arrangement.Center,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(title, Modifier.weight(1f), fg, style = MaterialTheme.typography.titleSmall.tabular(), maxLines = 1)
                                if (on) Icon(Icons.Rounded.CheckCircle, null, Modifier.size(16.dp), c.primary)
                            }
                            if (note.isNotEmpty()) Text(note, color = fg.copy(alpha = 0.8f), style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(size, color = fg.copy(alpha = 0.8f), style = MaterialTheme.typography.labelSmall.tabular(), maxLines = 1)
                        }
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}
