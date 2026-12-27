package app.tubenest.ui.music

import app.tubenest.ui.tube.LocalUnder
import app.tubenest.ui.tube.GLASS_BAR
import app.tubenest.ui.tube.FloatingBar
import app.tubenest.ui.wash
import app.tubenest.ui.rim
import app.tubenest.ui.glassSource
import app.tubenest.ui.LocalGlass
import app.tubenest.ui.GlassTab
import app.tubenest.ui.GlassSource
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.WindowInsets
import app.tubenest.ui.tube.SideTab
import app.tubenest.ui.tube.SideBar
import app.tubenest.ui.LocalWindowShape
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.platform.LocalFocusManager
import app.tubenest.ui.tube.SwitchTo
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Mood
import androidx.compose.material.icons.outlined.Podcasts
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tubenest.core.Site
import app.tubenest.data.Mine
import app.tubenest.data.MineItem
import app.tubenest.tube.Chip
import app.tubenest.tube.Deck
import app.tubenest.tube.Feed
import app.tubenest.tube.Item
import app.tubenest.tube.Target
import app.tubenest.tube.Tube
import app.tubenest.tube.What
import app.tubenest.ui.tube.Chips
import app.tubenest.ui.tube.FeedState
import app.tubenest.ui.tube.LoadMore
import app.tubenest.ui.tube.MyPage
import app.tubenest.ui.tube.Nav
import app.tubenest.ui.tube.Notice
import app.tubenest.ui.tube.Press
import app.tubenest.ui.tube.SearchPage
import app.tubenest.ui.tube.Stop
import app.tubenest.ui.tube.Where
import app.tubenest.ui.tube.mineOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay

val MUSIC_BAR = 64.dp
val MUSIC_MINI = 68.dp

/** YouTube Music's Home, Search and Library, and the pages that open from them. [room] is what the small player covers. */
@Composable
fun MusicShell(open: Boolean, nav: Nav, scope: CoroutineScope, tube: Tube, deck: Deck, mine: Mine, actions: MusicActions, room: Dp, onShare: (Item) -> Unit, onDownload: (Item) -> Unit, onLeave: () -> Unit, shrunk: () -> Float, onSwitch: () -> Unit, source: GlassSource, settings: @Composable () -> Unit, onDownloads: () -> Unit) {
    val focus = LocalFocusManager.current
    val now = deck.queue?.item?.id
    // Stays composed under the app's own pages, where Back isn't for it.
    BackHandler(open) { if (!nav.back()) onLeave() }
    val glass = LocalGlass.current
    val stop = nav.now
    val rail = LocalWindowShape.current.rail
    val bar = !rail && stop.where !is Where.Search
    val edge = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // The same boxes with and without glass, so switching it doesn't throw away where the person is.
    Box(Modifier.fillMaxSize()) { CompositionLocalProvider(LocalUnder provides if (glass && bar) GLASS_BAR + edge else 0.dp) { Box(if (glass) Modifier.fillMaxSize().glassSource(source).wash() else Modifier.fillMaxSize().background(Color.Black)) {
        if ((stop.where as? Where.Tab)?.n == 0) Box(Modifier.fillMaxWidth().height(320.dp).background(Brush.verticalGradient(if (glass) listOf(Color(0xFF4A1230), Color(0x0024101C)) else listOf(Color(0xFF4A1230), Color(0xFF240C1C), Color.Black))))
        Row(Modifier.fillMaxSize().statusBarsPadding()) {
            if (rail && stop.where !is Where.Search) SideBar(Color.Transparent) {
                SideTab(if (nav.tab == 0) Icons.Rounded.Home else Icons.Outlined.Home, "Home", nav.tab == 0) { nav.pick(0) }
                SideTab(Icons.Rounded.Search, "Search", nav.tab == 1) { if (nav.tab == 1 && !nav.deep) nav.go(Where.Search("")) else nav.pick(1) }
                SideTab(if (nav.tab == 2) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkBorder, "Library", nav.tab == 2) { nav.pick(2) }
            }
            Column(Modifier.weight(1f)) { Box(Modifier.weight(1f)) {
                val end = PaddingValues(bottom = room + 24.dp + LocalUnder.current)
                when (val w = stop.where) {
                    is Where.Tab -> when (w.n) {
                        0 -> MusicHome(stop, tube, mine, scope, now, actions, end, onSwitch) { nav.go(Where.Settings) }
                        1 -> Explore(mine, actions, end) { nav.go(Where.Search("")) }
                        else -> Library(mine, actions, end, { nav.go(Where.Own(it)) }, { nav.go(Where.Settings) }, onDownloads)
                    }
                    is Where.Search -> SearchPage(Site.MUSIC, w.start, tube, mine, { nav.back() }, { fits ->
                        items(fits, { "fit${it.id}" }) { i -> SongRow(i, i.id == now, tight = true, onMenu = { focus.clearFocus(); actions.menu(i) }) { focus.clearFocus(); actions.open(i, null) } }
                    }) { nav.replace(Where.Results(it)) }
                    is Where.Results -> MusicResults(stop, w.query, tube, scope, now, actions, end, { nav.back() }) { nav.go(Where.Search(w.query)) }
                    is Where.Own -> OwnPage(w.page, stop, mine, deck, now, actions, end) { nav.back() }
                    is Where.Page -> MusicPage(stop, w, tube, mine, deck, scope, now, actions, end, onShare, onDownload) { nav.back() }
                    is Where.Settings -> settings()
                    is Where.Channel, is Where.Playlist -> {}
                }
            }
            // Comes up from below as the large player goes down.
            if (bar && !glass) Row(Modifier.fillMaxWidth().graphicsLayer { translationY = (1f - shrunk()) * size.height }.background(MINI_BACK).navigationBarsPadding().height(MUSIC_BAR), verticalAlignment = Alignment.CenterVertically) {
                Tab(Icons.Outlined.Home, Icons.Rounded.Home, "Home", nav.tab == 0) { nav.pick(0) }
                Tab(Icons.Rounded.Search, Icons.Rounded.Search, "Search", nav.tab == 1) { if (nav.tab == 1 && !nav.deep) nav.go(Where.Search("")) else nav.pick(1) }
                Tab(Icons.Outlined.BookmarkBorder, Icons.Rounded.Bookmark, "Library", nav.tab == 2) { nav.pick(2) }
            } }
        }
    } }
        if (bar && glass) FloatingBar(TABS, nav.tab, source, Modifier.align(Alignment.BottomCenter).graphicsLayer { translationY = (1f - shrunk()) * size.height }) { if (it == 1 && nav.tab == 1 && !nav.deep) nav.go(Where.Search("")) else nav.pick(it) }
    }
}

private val TABS = listOf(GlassTab("Home", Icons.Outlined.Home, Icons.Rounded.Home), GlassTab("Search", Icons.Rounded.Search), GlassTab("Library", Icons.Outlined.BookmarkBorder, Icons.Rounded.Bookmark))

@Composable
private fun RowScope.Tab(icon: ImageVector, on: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) = Column(
    Modifier.weight(1f).height(MUSIC_BAR).clickable(role = Role.Tab, onClick = onClick).semantics(mergeDescendants = true) { this.selected = selected }, Arrangement.spacedBy(3.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
) {
    Icon(if (selected) on else icon, null, Modifier.size(24.dp))
    Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
}

/** A feed with loading, nothing, no connection and pulling to load again. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MusicFeed(feed: FeedState, list: LazyListState, end: PaddingValues, now: String?, actions: MusicActions, numbered: Boolean = false, head: LazyListScope.(Feed?) -> Unit = {}) {
    var pulled by remember { mutableStateOf(false) }
    LaunchedEffect(pulled) { if (pulled) { delay(700); pulled = false } }
    LoadMore(list, feed)
    PullToRefreshBox(pulled, { pulled = true; feed.load(true) }, Modifier.fillMaxSize()) {
        val got = feed.feed
        val shape = LocalWindowShape.current
        LazyColumn(Modifier.fillMaxSize().testTag("feed"), list, end) {
            head(got)
            when {
                got != null -> if (got.items.isEmpty()) item("none") { Notice("Nothing here", "") } else musicShelves(got, now, actions, numbered, shape)
                feed.failed -> item("failed") { Notice("No connection", "Check the internet connection. Your downloads still play.", "Try again") { feed.load() } }
                else -> item("wait") { MusicSkeleton() }
            }
        }
    }
}

@Composable
private fun MusicHome(stop: Stop, tube: Tube, mine: Mine, scope: CoroutineScope, now: String?, actions: MusicActions, end: PaddingValues, onSwitch: () -> Unit, onSettings: () -> Unit) = Column {
    val first = stop.feeds.getOrPut("") { FeedState(scope, { tube.page(Site.MUSIC, HOME) }, { tube.more(Site.MUSIC, "browse", it) }) }
    val chip = stop.chip
    val feed = if (chip == null) first else stop.feeds.getOrPut(chip.label) { FeedState(scope, { tube.page(Site.MUSIC, HOME, chip.params) }, { tube.more(Site.MUSIC, "browse", it) }) }
    Row(Modifier.fillMaxWidth().height(48.dp).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(28.dp).background(app.tubenest.ui.tube.Red, CircleShape).semantics { contentDescription = "PlayNKeep Music" }, Alignment.Center) { app.tubenest.ui.BrandMark(Modifier.size(17.dp)) }
        Spacer(Modifier.weight(1f))
        SwitchTo(Site.YOUTUBE, onSwitch)
        Press(Icons.Outlined.Settings, "YouTube Music settings", onClick = onSettings)
    }
    val chips = first.feed?.chips.orEmpty()
    if (chips.isNotEmpty()) Chips(chips, chip?.label, Modifier.heightIn(min = 56.dp).padding(horizontal = 4.dp, vertical = 4.dp)) { stop.chip = if (it.label == chip?.label) null else it }
    val heard = mineOf(mine, Mine.HISTORY, Site.MUSIC)
    MusicFeed(feed, stop.list(chip?.label.orEmpty()), end, now, actions) { if (chip == null && heard.size >= 3) item("again") { ListenAgain(heard.take(27), actions) } }
}

/** Only full pages, because all pages are as high as the first: a few covers left over would stand alone in the room of nine. */
fun <T> coverPages(all: List<T>, across: Int, rows: Int): List<List<T>> =
    all.take(when { all.size >= across * rows -> all.size - all.size % (across * rows); all.size >= across -> all.size - all.size % across; else -> all.size }).chunked(across * rows)

/** Three by three covers of what was heard last, with more pages at the side. */
@Composable
private fun ListenAgain(heard: List<MineItem>, actions: MusicActions) = Column {
    Spacer(Modifier.height(16.dp))
    // Three by three on a phone; one or two long rows where the window is wide.
    val across = LocalWindowShape.current.columns(150.dp, 8, 3)
    val pages = coverPages(heard, across, if (across == 3) 3 else if (LocalWindowShape.current.short) 1 else 2)
    val at = rememberPagerState { pages.size }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val side = (maxWidth - 32.dp - 8.dp * (across - 1)) / across
        val rows = (pages.first().size + across - 1) / across
        HorizontalPager(at, Modifier.height((side + 8.dp) * rows)) { p ->
            Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
                pages[p].chunked(across).forEach { three ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        three.forEach { h ->
                            Box(Modifier.size(side).clip(RoundedCornerShape(6.dp)).clickable { actions.open(h.item, null) }) {
                                Cover(large(h.image, 360), Modifier.fillMaxSize(), RoundedCornerShape(6.dp))
                                Text(
                                    h.title, Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xD9000000)))).padding(8.dp, 18.dp, 8.dp, 6.dp),
                                    Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    if (pages.size > 1) Row(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) { repeat(pages.size) { Box(Modifier.size(6.dp).background(if (it == at.currentPage) Color.White else Color(0xFF555555), CircleShape)) } }
}

/** What Search shows before anything is typed. */
@Composable
private fun Explore(mine: Mine, actions: MusicActions, end: PaddingValues, onSearch: () -> Unit) = LazyColumn(Modifier.fillMaxSize(), contentPadding = end) {
    item {
        Row(Modifier.padding(16.dp, 8.dp).fillMaxWidth().height(48.dp).clip(CircleShape).background(panel()).rim(CircleShape).clickable(role = Role.Button, onClick = onSearch).padding(horizontal = 16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Icon(Icons.Rounded.Search, null)
            Text("Type to search", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
        }
    }
    item {
        val heard = mineOf(mine, Mine.HISTORY, Site.MUSIC).take(10)
        if (heard.isNotEmpty()) {
            Text("Recent", Modifier.padding(16.dp, 20.dp, 16.dp, 12.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(heard, { it.id }) { h ->
                    Column(Modifier.width(72.dp).clickable { actions.open(h.item, null) }, Arrangement.spacedBy(6.dp)) {
                        Cover(h.image, Modifier.size(72.dp), RoundedCornerShape(6.dp))
                        Text(h.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
    item {
        Column(Modifier.padding(16.dp, 20.dp), Arrangement.spacedBy(12.dp)) {
            listOf(
                Triple("New releases", Icons.Outlined.Album, "FEmusic_new_releases"), Triple("Charts", Icons.Rounded.TrendingUp, "FEmusic_charts"),
                Triple("Moods and genres", Icons.Outlined.Mood, "FEmusic_moods_and_genres"), Triple("Podcasts", Icons.Outlined.Podcasts, "FEmusic_non_music_audio"),
            ).chunked(if (LocalWindowShape.current.width >= 600.dp) 4 else 2).forEach { some ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    some.forEach { (name, icon, page) ->
                        Column(Modifier.weight(1f).height(102.dp).clip(RoundedCornerShape(12.dp)).background(panel()).rim(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { actions.page(Target(page), name) }.padding(14.dp), Arrangement.SpaceBetween) {
                            Icon(icon, null, Modifier.size(26.dp))
                            Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MusicResults(stop: Stop, query: String, tube: Tube, scope: CoroutineScope, now: String?, actions: MusicActions, end: PaddingValues, onBack: () -> Unit, onEdit: () -> Unit) = Column {
    val first = stop.feeds.getOrPut("") { FeedState(scope, { tube.search(Site.MUSIC, query) }, { tube.more(Site.MUSIC, "search", it) }) }
    val chip = stop.chip
    val feed = if (chip == null) first else stop.feeds.getOrPut(chip.label) { FeedState(scope, { tube.search(Site.MUSIC, query, chip.params) }, { tube.more(Site.MUSIC, "search", it) }) }
    Row(Modifier.fillMaxWidth().height(56.dp).padding(end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Press(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onClick = onBack)
        Box(Modifier.weight(1f).height(40.dp).clip(CircleShape).background(panel()).rim(CircleShape).clickable(onClick = onEdit).padding(horizontal = 16.dp), Alignment.CenterStart) { Text(query, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge) }
    }
    val chips = first.feed?.chips.orEmpty().filter { it.params != null }
    if (chips.isNotEmpty()) Chips(chips, chip?.label, Modifier.padding(horizontal = 4.dp)) { stop.chip = if (it.label == chip?.label) null else it }
    MusicFeed(feed, stop.list(chip?.label.orEmpty()), end, now, actions)
}

/** An album, a playlist, an artist, a genre or a chart. */
@Composable
private fun MusicPage(stop: Stop, where: Where.Page, tube: Tube, mine: Mine, deck: Deck, scope: CoroutineScope, now: String?, actions: MusicActions, end: PaddingValues, onShare: (Item) -> Unit, onDownload: (Item) -> Unit, onBack: () -> Unit) {
    val item = where.item
    val feed = stop.feeds.getOrPut("") {
        val list = item?.what == What.PLAYLIST && !item.id.startsWith("MPSP")
        FeedState(scope, { if (list) tube.playlist(Site.MUSIC, item!!.id) else tube.page(Site.MUSIC, where.target.page, where.target.params) }, { tube.more(Site.MUSIC, "browse", it) })
    }
    val h = feed.feed?.header
    // An artist's or a genre's page goes on with other things than songs.
    val rest = feed.feed?.next.takeIf { item?.what == What.PLAYLIST || item?.what == What.ALBUM }
    val inList = MusicActions({ i, l -> if (l != null && i.playable && deck.queue?.item?.id != i.id) deck.play(Site.MUSIC, l, l.indexOf(i).coerceAtLeast(0), h?.list, h?.title.orEmpty(), rest); actions.open(i, l) }, actions.page, actions.menu, actions.playAll)
    val kept = mineOf(mine, Mine.LATER, Site.MUSIC)
    Column {
        Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
            Press(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onClick = onBack)
            Text(if (item == null) where.title else "", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        MusicFeed(feed, stop.list(), end, now, inList, item?.what == What.ALBUM) { got ->
            if (item != null) item("head") {
                val songs = got?.items.orEmpty().filter { it.playable }
                val title = h?.title?.ifEmpty { null } ?: item.title
                val saved = kept.any { it.id == item.id }
                fun play(shuffle: Boolean) {
                    val list = if (shuffle) songs.shuffled() else songs
                    if (list.isNotEmpty()) { deck.play(Site.MUSIC, list, 0, h?.list, title, rest, shuffle); actions.open(list.first(), null) }
                }
                Column(Modifier.fillMaxWidth().padding(16.dp, 4.dp, 16.dp, 12.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
                    val artist = item.what == What.ARTIST
                    Cover(large(h?.image ?: item.image), Modifier.size(232.dp), if (artist) CircleShape else RoundedCornerShape(8.dp))
                    Text(title, Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleLarge.copy(fontSize = androidx.compose.ui.unit.TextUnit(24f, androidx.compose.ui.unit.TextUnitType.Sp), lineHeight = androidx.compose.ui.unit.TextUnit(30f, androidx.compose.ui.unit.TextUnitType.Sp)), textAlign = TextAlign.Center)
                    if (!h?.by.isNullOrEmpty()) Text(h!!.by, Modifier.clickable(h.byId != null) { actions.open(Item(What.ARTIST, h.byId!!, h.by), null) }.padding(4.dp), style = MaterialTheme.typography.titleSmall)
                    Text(h?.info ?: item.under(), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                    Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                        Ring(if (saved) Icons.Rounded.BookmarkAdded else Icons.Rounded.BookmarkBorder, if (saved) "Remove from library" else "Save to library") { mine.toggle(Mine.LATER, Site.MUSIC, item.copy(title = title, image = h?.image ?: item.image, by = h?.by?.ifEmpty { null } ?: item.by)) }
                        if (!artist) Ring(Icons.Outlined.Download, "Download") { onDownload(item.copy(list = h?.list ?: item.list)) }
                        Box(Modifier.size(64.dp).clip(CircleShape).background(Color.White).clickable(songs.isNotEmpty(), role = Role.Button) { play(false) }, Alignment.Center) { Icon(Icons.Rounded.PlayArrow, "Play all", Modifier.size(38.dp), Color.Black) }
                        Ring(Icons.Rounded.Shuffle, "Shuffle") { play(true) }
                        if (!artist) Ring(Icons.Outlined.Share, "Share") { onShare(item.copy(list = h?.list ?: item.list)) }
                    }
                    if (!h?.about.isNullOrEmpty()) {
                        var all by remember { mutableStateOf(false) }
                        Text(h!!.about, Modifier.clickable { all = !all }.padding(top = 10.dp), MaterialTheme.colorScheme.onSurfaceVariant, maxLines = if (all) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun Ring(icon: ImageVector, label: String, onClick: () -> Unit) = Box(Modifier.size(48.dp).clip(CircleShape).background(panel()).rim(CircleShape).clickable(role = Role.Button, onClick = onClick), Alignment.Center) { Icon(icon, label, Modifier.size(24.dp)) }

@Composable
private fun Library(mine: Mine, actions: MusicActions, end: PaddingValues, onOpen: (MyPage) -> Unit, onSettings: () -> Unit, onDownloads: () -> Unit) {
    val lists by mine.lists(Site.MUSIC).collectAsStateWithLifecycle()
    val saved = mineOf(mine, Mine.LATER, Site.MUSIC)
    var chip by remember { mutableStateOf<Chip?>(null) }
    var naming by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    val chips = remember { listOf("Playlists", "Albums", "Artists").map { Chip(it, null) } }
    Column {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Library", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            Press(Icons.Rounded.Add, "New playlist") { name = ""; naming = true }
            Press(Icons.Outlined.Settings, "YouTube Music settings", onClick = onSettings)
        }
        Chips(chips, chip?.label, Modifier.padding(horizontal = 4.dp)) { chip = if (it == chip) null else it }
        LazyColumn(Modifier.fillMaxSize().testTag("library"), contentPadding = end) {
            val part = chip?.label
            if (part == null || part == "Playlists") {
                item { Own(Icons.Outlined.ThumbUp, "Liked music", "On this phone") { onOpen(MyPage(Mine.LIKES, "Liked music")) } }
                item { Own(Icons.Outlined.Download, "Downloads", "Also play without internet", onDownloads) }
                item { Own(Icons.Outlined.History, "History", if (mine.isPaused(Mine.HISTORY, Site.MUSIC)) "Paused" else "What you heard last") { onOpen(MyPage(Mine.HISTORY, "History")) } }
                items(lists, { it.id }) { l -> Own(Icons.AutoMirrored.Outlined.PlaylistPlay, l.name, "Playlist") { onOpen(MyPage(l.id, l.name)) } }
            }
            items(saved.filter { s -> when (part) { null -> true; "Playlists" -> s.what == What.PLAYLIST; "Albums" -> s.what == What.ALBUM; else -> s.what == What.ARTIST } }, { "s${it.id}" }) { s -> SongRow(s.item, false, onMenu = { actions.menu(s.item) }) { actions.open(s.item, null) } }
            if (part != null && part != "Playlists" && saved.none { it.what == if (part == "Albums") What.ALBUM else What.ARTIST }) item { Notice("Nothing here yet", "Open one and tap the bookmark. It then shows here, without an account.") }
        }
    }
    if (naming) AlertDialog(
        { naming = false }, title = { Text("New playlist") }, text = { OutlinedTextField(name, { name = it.take(60) }, label = { Text("Name") }, singleLine = true) },
        confirmButton = { TextButton({ mine.newList(Site.MUSIC, name.trim(), null); naming = false }, enabled = name.isNotBlank()) { Text("Create") } }, dismissButton = { TextButton({ naming = false }) { Text("Cancel") } },
    )
}

@Composable
private fun Own(icon: ImageVector, name: String, more: String, onClick: () -> Unit) = Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 72.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(56.dp).background(panel(), RoundedCornerShape(4.dp)), Alignment.Center) { Icon(icon, null, Modifier.size(26.dp)) }
    Column(Modifier.padding(start = 16.dp)) {
        Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(more, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
}

/** Liked music, the history or a playlist made on this phone. */
@Composable
private fun OwnPage(page: MyPage, stop: Stop, mine: Mine, deck: Deck, now: String?, actions: MusicActions, end: PaddingValues, onBack: () -> Unit) = Column {
    val kept = mineOf(mine, page.list, Site.MUSIC)
    val lists by mine.lists(Site.MUSIC).collectAsStateWithLifecycle()
    val own = lists.firstOrNull { it.id == page.list }
    val songs = kept.map { it.item }
    var sure by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
        Press(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onClick = onBack)
        Text(page.name, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (own != null || page.list == Mine.HISTORY && kept.isNotEmpty()) Press(Icons.Outlined.Delete, if (own != null) "Delete playlist" else "Clear history") { sure = true }
    }
    if (kept.isEmpty()) Notice("Nothing here yet", when { page.list == Mine.LIKES -> "Tap the thumb while a song plays."; own != null -> "Tap ⋮ next to a song, then Save to playlist."; else -> "" })
    else LazyColumn(Modifier.fillMaxSize(), stop.list(), end) {
        item {
            Row(Modifier.padding(16.dp, 8.dp), Arrangement.spacedBy(10.dp)) {
                Outlined("▶  Play all") { actions.playAll(songs) }
                Outlined("Shuffle") { actions.playAll(songs.shuffled()) }
            }
        }
        items(songs, { it.id }) { s -> SongRow(s, s.id == now, onMenu = { actions.menu(s) }) { actions.open(s, songs) } }
    }
    if (sure) AlertDialog(
        { sure = false }, title = { Text(if (own != null) "Delete “${own.name}”?" else "Clear the history?") }, text = { Text(if (own != null) "The songs themselves aren't touched." else "“Listen again” on Home is then empty.") },
        confirmButton = { TextButton({ sure = false; if (own != null) { mine.deleteList(own); onBack() } else mine.clear(Mine.HISTORY, Site.MUSIC) }) { Text(if (own != null) "Delete" else "Clear") } }, dismissButton = { TextButton({ sure = false }) { Text("Cancel") } },
    )
}

private const val HOME = "FEmusic_home"
