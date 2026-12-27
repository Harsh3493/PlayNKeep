package app.tubenest.ui

import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.provider.Settings
import android.view.OrientationEventListener
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.LibraryAdd
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.QueuePlayNext
import androidx.compose.material.icons.outlined.Sensors
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tubenest.App
import app.tubenest.core.Site
import app.tubenest.data.AppSettings
import app.tubenest.data.Mine
import app.tubenest.data.StartAt
import app.tubenest.tube.Deck
import app.tubenest.tube.Item
import app.tubenest.tube.Suggest
import app.tubenest.tube.Target
import app.tubenest.tube.Tube
import app.tubenest.tube.What
import app.tubenest.ui.music.MUSIC_BAR
import app.tubenest.ui.music.MUSIC_MINI
import app.tubenest.ui.music.MusicActions
import app.tubenest.ui.music.MusicShell
import app.tubenest.ui.music.MusicTheme
import app.tubenest.ui.music.SongGlass
import app.tubenest.ui.music.SongMarks
import app.tubenest.ui.music.SongMenu
import app.tubenest.ui.music.SongMini
import app.tubenest.ui.music.SongPage
import app.tubenest.ui.music.SongShape
import app.tubenest.ui.player.Controls
import app.tubenest.ui.player.DoubleTap
import app.tubenest.ui.player.FrameState
import app.tubenest.ui.player.PlayerChoices
import app.tubenest.ui.player.PlayerFrame
import app.tubenest.ui.player.PlayerMenu
import app.tubenest.ui.player.ShortControls
import app.tubenest.ui.player.Spots
import app.tubenest.ui.tube.Actions
import app.tubenest.ui.tube.BAR
import app.tubenest.ui.tube.ItemMenu
import app.tubenest.ui.tube.Marks
import app.tubenest.ui.tube.Nav
import app.tubenest.ui.tube.Press
import app.tubenest.ui.tube.Red
import app.tubenest.ui.tube.SaveSheet
import app.tubenest.ui.tube.TubeShell
import app.tubenest.ui.tube.TubeTheme
import app.tubenest.ui.tube.VideoPage
import app.tubenest.ui.tube.Where
import app.tubenest.ui.tube.barOf
import app.tubenest.watch.Watch
import java.io.IOException
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** The two look-alikes and their player. Stays in place, under the app's own pages, while neither is open. */
@Composable
fun WatchLayer(watch: Watch, tube: Tube, deck: Deck, mine: Mine, suggest: Suggest, s: AppSettings, state: FrameState, onDownload: (String) -> Unit, onDownloads: () -> Unit, onSwitch: () -> Unit, modifier: Modifier = Modifier) {
    val site = watch.open
    var last by remember { mutableStateOf(site) }
    if (site != null) last = site
    val tubeNav = remember { Nav() }
    val musicNav = remember { Nav() }
    val nav = if (last == Site.MUSIC) musicNav else tubeNav
    val choices = remember { PlayerChoices() }
    val context = LocalContext.current
    val heard = watch.playing.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val floating = LocalFloating.current
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    var menu by remember { mutableStateOf(false) }
    // The entry whose three dots were tapped, and the one that is being put into a playlist.
    var about by remember { mutableStateOf<Pair<Site, Item>?>(null) }
    var saving by remember { mutableStateOf<Pair<Site, Item>?>(null) }
    /** Shows the song's video in place of its cover. */
    var wantsPicture by remember { mutableStateOf(false) }
    // Most songs are sound only.
    val hasPicture by remember { derivedStateOf { heard.value?.let { it.site == Site.MUSIC && it.levels.isNotEmpty() } == true } }
    // In a low window the cover is too small for a video.
    val picture = wantsPicture && hasPicture && LocalWindowShape.current.let { it.height >= 560.dp || it.width > it.height * 1.1f }
    // A song that goes on from the notification while YouTube is open is not YouTube's.
    val q = deck.queue?.takeIf { it.site == last }
    val song = q?.site == Site.MUSIC
    val large = q != null && !state.small && site != null
    val short = q?.item?.what == What.SHORT
    // Google asks something itself, like for consent.
    val asks = site != null && watch.pages[site]?.let { it.atDoor && !it.failed } == true

    fun share(site: Site, item: Item) = context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, item.link(site)), null))
    fun download(site: Site, item: Item) {
        if (item.what != What.ALBUM || item.list != null) return onDownload(item.link(site))
        // An album's page knows the list that can be downloaded.
        scope.launch { try { tube.page(site, item.id).header?.list?.let { onDownload(item.copy(list = it).link(site)) } } catch (e: IOException) { /* no connection: the list shows it */ } }
    }
    fun mixed(plays: Boolean) { if (plays) state.open() else Toast.makeText(context, "This mix can't be opened now.", Toast.LENGTH_SHORT).show() }
    /** A page of one site may be asked for from the player over the other. */
    fun go(site: Site, to: Where) { state.shrink(); if (watch.open != site) watch.show(site); (if (site == Site.MUSIC) musicNav else tubeNav).go(to) }

    /** From one Home to the other. Back leads to the app's own Home from both. */
    fun switch(to: Site) { onSwitch(); (if (to == Site.MUSIC) musicNav else tubeNav).pick(0); watch.show(to) }

    val actions = remember {
        Actions(
            open = { item ->
                when (item.what) {
                    What.CHANNEL, What.ARTIST -> go(Site.YOUTUBE, Where.Channel(item))
                    What.PLAYLIST -> if (item.list != null) { deck.playList(Site.YOUTUBE, item.list, item.params, item.title, ::mixed) } else go(Site.YOUTUBE, Where.Playlist(item))
                    else -> { if (deck.queue?.item?.id != item.id) deck.play(Site.YOUTUBE, item); state.open() }
                }
            },
            channel = { v -> v.byId?.let { go(Site.YOUTUBE, Where.Channel(Item(What.CHANNEL, it, v.by, byId = it, image = v.avatar))) } },
            menu = { about = Site.YOUTUBE to it },
            save = { saving = Site.YOUTUBE to it },
        )
    }
    val music = remember {
        MusicActions(
            open = { item, list ->
                when (item.what) {
                    What.GENRE -> go(Site.MUSIC, Where.Page(Target(item.id, item.params), item.title))
                    // An endless mix has no page of its own.
                    What.PLAYLIST -> if (item.id.startsWith("RD") && !item.id.startsWith("RDCLAK")) { deck.playList(Site.MUSIC, item.id, name = item.title, then = ::mixed) } else go(Site.MUSIC, Where.Page(Target(item.id, item.params), item.title, item))
                    What.ALBUM, What.ARTIST, What.CHANNEL -> go(Site.MUSIC, Where.Page(Target(item.id, item.params), item.title, item))
                    else -> {
                        if (deck.queue?.item?.id != item.id) { if (list != null) deck.play(Site.MUSIC, list, list.indexOf(item).coerceAtLeast(0)) else deck.play(Site.MUSIC, item) }
                        state.open()
                    }
                }
            },
            page = { to, title -> go(Site.MUSIC, Where.Page(to, title)) },
            menu = { about = Site.MUSIC to it },
            playAll = { deck.play(Site.MUSIC, it); state.open() },
        )
    }

    val glass = if (last == Site.MUSIC) s.glassMusic else s.glassVideo
    val source = rememberGlassSource()
    CompositionLocalProvider(LocalGlass provides glass) { TubeTheme(dark) {
        // What a camera or Android's buttons at the side take away stays free, except for a video in full screen.
        // The insets stay as they were in Android's small window, or the page would get another size.
        val sides = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal).kept()
        val above = WindowInsets.statusBars.kept()
        val below = WindowInsets.navigationBars.kept()
        val aside = if (state.full) Modifier else Modifier.windowInsetsPadding(sides)
        var origin by remember { mutableStateOf(Offset.Zero) }
        BoxWithConstraints(modifier.fillMaxSize().background(if (last == Site.MUSIC || state.full) Color.Black else MaterialTheme.colorScheme.background).then(aside).onPlaced { if (!floating.now) origin = it.positionInRoot() }) {
            val density = LocalDensity.current
            val top = above.getTop(density).toFloat()
            val under = below.getBottom(density).toFloat()
            val keyboard = WindowInsets.ime.getBottom(density).toFloat()
            val w = constraints.maxWidth.toFloat()
            val h = constraints.maxHeight.toFloat()
            val window = LocalWindowShape.current
            val bar = when { nav.now.where is Where.Search || window.rail -> 0.dp; else -> barOf(if (last == Site.MUSIC) Site.MUSIC else Site.YOUTUBE, glass) }
            val shape = SongShape(maxWidth, maxHeight, with(density) { top.toDp() }, with(density) { under.toDp() })
            // How far the song's page slides down until it is the small player.
            val songWay = with(density) { h - under - (bar + MUSIC_MINI).toPx() }.coerceAtLeast(1f)
            val spots = with(density) {
                if (asks) { val at = Rect(0f, top + 48.dp.toPx(), w, h - maxOf(under, keyboard)); Spots(at, at) }
                else if (song) {
                    val side = shape.cover.toPx()
                    val at = if (state.full) Rect(0f, 0f, w, h) else Rect(Offset(shape.coverX.toPx(), shape.coverY.toPx() + side * 7 / 32), Size(side, side * 9 / 16))
                    Spots(at, at.translate(0f, songWay))
                } else {
                    val wide = if (window.beside) minOf(w * 0.64f, h * 0.68f * 16 / 9) else minOf(w, h * 0.55f * 16 / 9)
                    val at = if (state.full) Rect(0f, 0f, w, h) else if (short) Rect(0f, top, w, h - under) else Rect(Offset(if (window.beside) 0f else (w - wide) / 2, top), Size(wide, wide * 9 / 16))
                    // Above the bar, and above the keyboard while something is typed.
                    val area = Rect(8.dp.toPx(), top + 8.dp.toPx(), w - 8.dp.toPx(), h - maxOf(under + bar.toPx(), keyboard) - 16.dp.toPx())
                    val card = Size(192.dp.toPx(), 108.dp.toPx())
                    Spots(at, Rect(Offset(area.right - card.width, area.bottom - card.height), card), area)
                }
            }

            // Only a video that is seen can float.
            val floats = q != null && !song && site != null && !asks
            val shown by rememberUpdatedState(spots)
            DisposableEffect(floats, short) {
                if (floats) floating.place = { inside(shown.at(state).translate(origin.x, origin.y), if (short) 9f / 16 else 16f / 9) }
                onDispose { floating.place = null }
            }

            if (last == Site.MUSIC) MusicTheme { MusicShell(site != null, musicNav, scope, tube, deck, mine, music, if (q == null) 0.dp else if (song) MUSIC_MINI else 124.dp, { share(Site.MUSIC, it) }, { download(Site.MUSIC, it) }, watch::close, { if (song) state.progress else 1f }, { switch(Site.YOUTUBE) }, source, { SiteSettings(Site.MUSIC, s) { musicNav.back() } }) { watch.close(); onDownloads() } }
            else TubeShell(site != null, tubeNav, scope, tube, deck, mine, suggest, actions, !s.hideShorts, { scope.launch { suggest.shorts().let { if (it.isNotEmpty()) { deck.play(Site.YOUTUBE, it); state.open() } } } }, watch::close, { switch(Site.MUSIC) }, source, { SiteSettings(Site.YOUTUBE, s) { tubeNav.back() } }) { watch.close(); onDownloads() }
            // The one that came last goes first, so these come anew with every new shell.
            key(last) {
                BackHandler(large) { if (short) deck.close() else state.shrink() }
                BackHandler(state.full) { state.full = false }
            }

            if (short) {
                if (large) Box(Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) {})
                // There's always another one.
                LaunchedEffect(q?.item?.id) { deck.queue?.let { if (it.at >= it.items.size - 3) deck.extend(suggest.shorts()) } }
            } else if (q != null && !song) {
                // The page behind comes into sight as the picture goes down.
                val back = if (dark) MaterialTheme.colorScheme.background else Color.Black
                Box(Modifier.fillMaxSize().graphicsLayer { translationY = if (state.progress >= 1f) h * 2 else 0f }.drawBehind { drawRect(back, alpha = (1f - (state.progress - 0.2f) / 0.45f).coerceIn(0f, 1f)) }.pointerInput(Unit) {}) {
                    val kept by mine.everything(Site.YOUTUBE).collectAsStateWithLifecycle()
                    VideoPage(
                        deck, tube, actions,
                        Marks(
                            kept.orEmpty().any { it.list == Mine.LIKES && it.id == q.item.id }, kept.orEmpty().any { it.list == Mine.SUBSCRIPTIONS && it.id == (deck.about?.channel?.id ?: q.item.byId) },
                            { mine.toggle(Mine.LIKES, Site.YOUTUBE, q.item) }, { mine.toggle(Mine.SUBSCRIPTIONS, Site.YOUTUBE, it) }, { share(Site.YOUTUBE, q.item) }, { onDownload(q.item.link(Site.YOUTUBE)) },
                        ),
                        with(density) { under.toDp() } + 16.dp, !s.hideShorts, large && !state.full, // Stays under the picture, and is gone before it could cross the list's own text.
                        Modifier.graphicsLayer { val p = state.progress; translationY = p * spots.way; alpha = (1f - p * 4f).coerceIn(0f, 1f) },
                        with(density) { if (state.full) 0.dp else spots.large.bottom.toDp() }, if (window.beside && !state.full) with(density) { spots.large.width.toDp() } else null,
                    )
                }
            }
            if (q != null && song) MusicTheme {
                if (site != null && glass) SongGlass(source, state, with(density) { under.toDp() } + bar, songWay)
                val now by watch.playing.collectAsStateWithLifecycle()
                val kept by mine.everything(Site.MUSIC).collectAsStateWithLifecycle()
                SongPage(
                    watch, deck, tube, state, now,
                    SongMarks(
                        kept.orEmpty().any { it.list == Mine.LIKES && it.id == q.item.id }, { mine.toggle(Mine.LIKES, Site.MUSIC, q.item) }, { saving = Site.MUSIC to q.item }, { share(Site.MUSIC, q.item) }, { onDownload(q.item.link(Site.MUSIC)) },
                        { about = Site.MUSIC to q.item }, { q.item.byId?.let { music.open(Item(What.ARTIST, it, q.item.by), null) } },
                    ),
                    music, songWay, under + with(density) { bar.toPx() }, h, shape, picture, hasPicture && !shape.low, { wantsPicture = it },
                )
                if (site != null) SongMini(watch, deck, state, now, with(density) { under.toDp() } + bar, songWay)
            }
            if (q != null && state.full) Box(Modifier.fillMaxSize().background(Color.Black))
            if (asks) Row(Modifier.zIndex(1.4f).fillMaxSize().background(MaterialTheme.colorScheme.background).pointerInput(Unit) {}.statusBarsPadding(), verticalAlignment = Alignment.Top) {
                BackHandler { val page = watch.pages[site]; if (page?.web?.canGoBack() == true) page.web.goBack() else watch.close() }
                Press(Icons.Rounded.Close, "Close") { watch.close() }
                Text("Google asks", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium)
            }
            PlayerFrame(
                // Behind everything while only the sound is wanted: taken off the screen, it would stall.
                state, spots, deck::close, Modifier.zIndex(if (asks) 1.5f else if (q == null || song && !(picture && large && !state.covered)) -1f else 1f), !short, asks,
                picture = { AndroidView(watch::attach, Modifier.fillMaxSize().testTag("web"), onRelease = watch::detach) },
                controls = { val now by watch.playing.collectAsStateWithLifecycle(); if (q != null && short) {
                    val kept by mine.everything(Site.YOUTUBE).collectAsStateWithLifecycle()
                    ShortControls(watch, deck, tube, now, kept.orEmpty().any { it.list == Mine.LIKES && it.id == q.item.id }, { mine.toggle(Mine.LIKES, Site.YOUTUBE, q.item) }, actions.channel, { share(Site.YOUTUBE, q.item) }, { onDownload(q.item.link(Site.YOUTUBE)) })
                } else if (q != null && (!song || state.full)) Controls(watch, deck, state, now) { menu = true } else if (q != null && picture) DoubleTap(watch, Modifier.fillMaxSize()) },
                mini = { if (q != null && !song) Mini(watch, deck, state) },
            )
            if (large && !short && (!song || picture)) FullScreen(watch, state)
            Door(watch, onDownloads, Modifier.zIndex(2f))
            // PlayNKeep's own Home has a card for it, but whoever starts here never sees that.
            val update by App.of(context).updater.state.collectAsStateWithLifecycle()
            var told by rememberSaveable { mutableStateOf("") }
            val news = update.release?.version
            if (site != null && s.startAt != StartAt.TUBENEST && !large && !asks && !floating.on && news != null && news != told && !update.waits(s)) {
                val dialog = @Composable { UpdateDialog(update, source, Modifier.zIndex(3f)) { told = news } }
                if (site == Site.MUSIC) MusicTheme(dialog) else dialog()
            }
            val sheets = @Composable {
                about?.let { (at, i) ->
                    val page = (nav.now.where as? Where.Own)?.page?.takeIf { p -> state.small && mine.has(p.list, at, i.id) }
                    if (at == Site.MUSIC && i.playable) {
                        val playing = i.id == deck.queue?.item?.id
                        val kept by mine.everything(at).collectAsStateWithLifecycle()
                        SongMenu(
                            i, kept.orEmpty().any { it.list == Mine.LIKES && it.id == i.id }, { mine.toggle(Mine.LIKES, at, i) },
                            listOf(
                                Triple(Icons.Outlined.QueuePlayNext, "Play next") { deck.add(at, i, true) },
                                Triple(Icons.AutoMirrored.Outlined.PlaylistAdd, "Save to playlist") { saving = at to i },
                                Triple(Icons.Outlined.Share, "Share") { share(at, i) },
                            ),
                            buildList {
                                add(Triple(Icons.Outlined.Sensors, "Start mix") { deck.play(at, i); state.open() })
                                if (!playing) add(Triple(Icons.AutoMirrored.Outlined.QueueMusic, "Add to queue") { deck.add(at, i, false) })
                                add(Triple(Icons.Outlined.Download, "Download") { download(at, i) })
                                if (i.byId != null) add(Triple(Icons.Outlined.Person, "Go to artist") { music.open(Item(What.ARTIST, i.byId, i.by), null) })
                                if (page != null) add(Triple(Icons.Outlined.Delete, "Remove from ${page.name}") { mine.remove(page.list, at, i.id) })
                                if (playing) {
                                    add(Triple(Icons.Outlined.Tune, "Sleep timer and playback") { menu = true })
                                    add(Triple(Icons.Rounded.Close, "Dismiss queue") { deck.close() })
                                }
                            },
                        ) { about = null }
                        return@let
                    }
                    val extra = if (at == Site.YOUTUBE) emptyList() else buildList<Triple<ImageVector, String, () -> Unit>> {
                        add(Triple(Icons.Outlined.LibraryAdd, if (mine.has(Mine.LATER, at, i.id)) "Remove from library" else "Save to library") { mine.toggle(Mine.LATER, at, i) })
                    }
                    ItemMenu(i, at, mine, page, extra, { deck.add(at, i, true) }, { saving = at to i }, { download(at, i) }, { share(at, i) }) { about = null }
                }
                saving?.let { (at, i) -> SaveSheet(i, at, mine) { saving = null } }
                if (menu) { val now by watch.playing.collectAsStateWithLifecycle(); PlayerMenu(watch, deck, now, choices) { menu = false } }
            }
            if ((about?.first ?: saving?.first ?: q?.site) == Site.MUSIC) MusicTheme(sheets) else sheets()
        }
    } }
    // Their windows would cover the small one.
    LaunchedEffect(floating.on) { if (floating.on) { menu = false; about = null; saving = null } }
    LaunchedEffect(q == null) { if (q == null) { state.full = false; state.shrink() } }
    var seen by remember { mutableStateOf(last) }
    LaunchedEffect(last) { if (seen != null && last != seen) state.rest(); seen = last }

    // The clock and the battery stay readable: white over Music and over the video's black edge.
    val activity = LocalActivity.current
    val whiteAbove = dark || site == Site.MUSIC || large
    val whiteBelow = dark || site == Site.MUSIC || large && song
    if (activity != null) LaunchedEffect(whiteAbove, whiteBelow, site == null, dark) {
        val bars = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        bars.isAppearanceLightStatusBars = if (site == null) !dark else !whiteAbove
        bars.isAppearanceLightNavigationBars = if (site == null) !dark else !whiteBelow
    }
}

/** Its address, for sharing and downloading. */
fun Item.link(site: Site): String {
    val at = if (site == Site.MUSIC) "https://music.youtube.com" else "https://www.youtube.com"
    return when (what) {
        What.ALBUM -> if (list != null) "$at/playlist?list=$list" else "$at/browse/$id"
        What.PLAYLIST -> "$at/playlist?list=${list ?: id}"
        What.CHANNEL, What.ARTIST -> "$at/channel/$id"
        else -> "$at/watch?v=$id"
    }
}

/** The floating small player: tap to enlarge, swipe it away to close. */
@Composable
private fun Mini(watch: Watch, deck: Deck, state: FrameState) {
    val now by watch.playing.collectAsStateWithLifecycle()
    Box(Modifier.fillMaxSize().rim(RoundedCornerShape(12.dp)).testTag("miniPlayer").clickable(onClickLabel = "Open the player") { state.open() }) {
        Row(Modifier.fillMaxWidth()) {
            Small(if (now?.playing == true) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (now?.playing == true) "Pause" else "Play") { watch.toggle() }
            Box(Modifier.weight(1f))
            Small(Icons.Rounded.Close, "Close player") { deck.close() }
        }
        val at = now?.let { if (it.durationMs > 0) it.positionMs.toFloat() / it.durationMs else 0f } ?: 0f
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(at).height(2.dp).background(Red))
    }
}

@Composable
private fun Small(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) =
    Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick), Alignment.Center) { Box(Modifier.size(32.dp).background(Color(0x66000000), CircleShape), Alignment.Center) { Icon(icon, label, Modifier.size(22.dp), Color.White) } }

/** What the page behind needs from the person before it can work: a connection, a newer WebView, or Google's own questions. */
@Composable
private fun Door(watch: Watch, onDownloads: () -> Unit, modifier: Modifier) {
    val site = watch.open ?: return
    val page = watch.pages[site]
    val problem = when (watch.trouble) {
        Watch.Trouble.NO_WEBVIEW -> "This device has no Android System WebView, which YouTube needs inside apps. Install it from the Play Store, then try again."
        Watch.Trouble.OLD_WEBVIEW -> "Update Android System WebView in the Play Store, then try again. This version can't keep the ads out."
        null -> if (page?.failed == true) "${site.label} can't be reached. Check the internet connection. Your downloads still play." else null
    } ?: return
    BackHandler { watch.close() }
    Column(
        modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).pointerInput(Unit) {}.padding(32.dp), Arrangement.spacedBy(16.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
    ) {
        Text(problem, Modifier.widthIn(max = 420.dp), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        PrimaryButton("Try again", { if (page != null) watch.retry(page) else watch.show(site) }, icon = Icons.Rounded.Refresh)
        QuietButton("Go to Downloads", { watch.close(); onDownloads() })
    }
}

/** Turns the screen for a full-screen video, and makes the video full screen when the phone is turned. */
@Composable
private fun FullScreen(watch: Watch, state: FrameState) {
    val activity = LocalActivity.current ?: return
    // A window that shares the screen has its own shape, which says nothing about how the phone is held.
    val phone = LocalWindowShape.current.let { minOf(it.width, it.height) < 600.dp } && !activity.isInMultiWindowMode
    val sideways = LocalWindowShape.current.let { it.width > it.height }
    val wide by remember { watch.playing.map { it?.wide != false }.distinctUntilChanged() }.collectAsStateWithLifecycle(true)
    // Only when the person turned the phone, not when the button did.
    if (phone) LaunchedEffect(sideways) { if (activity.requestedOrientation == ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED) state.full = sideways }
    DisposableEffect(state.full) {
        val bars = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        if (state.full) {
            bars.hide(WindowInsetsCompat.Type.systemBars())
            if (phone && wide) activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else if (phone && activity.requestedOrientation != ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED || phone && sideways) activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        val turned = turned(activity, state)
        onDispose { bars.show(WindowInsetsCompat.Type.systemBars()); turned.disable(); if (!state.full) watch.fill(false) }
    }
    DisposableEffect(Unit) { onDispose { activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED } }
    // A paused video lets the screen go dark.
    val plays by remember { watch.playing.map { it?.playing == true }.distinctUntilChanged() }.collectAsStateWithLifecycle(false)
    if (plays) DisposableEffect(Unit) {
        activity.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { activity.window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
}

/** After a button turned the screen, it stays until the phone itself has been turned the same way and back, as in YouTube. */
private fun turned(activity: Activity, state: FrameState): OrientationEventListener {
    val full = state.full
    var agreed = false
    return object : OrientationEventListener(activity) {
        override fun onOrientationChanged(degrees: Int) {
            if (degrees == ORIENTATION_UNKNOWN || Settings.System.getInt(activity.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 0) return
            val upright = degrees !in 30..330 || degrees in 150..210
            val lying = degrees in 60..120 || degrees in 240..300
            if (full && lying || !full && upright) agreed = true
            if (!full && agreed) { activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED; disable() }
            if (full && agreed && upright) { state.full = false; disable() }
        }
    }.apply { enable() }
}
