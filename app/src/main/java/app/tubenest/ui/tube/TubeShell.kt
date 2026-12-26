package app.tubenest.ui.tube

import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.geometry.Offset
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.SlowMotionVideo
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tubenest.core.Site
import app.tubenest.data.Mine
import app.tubenest.tube.Chip
import app.tubenest.tube.Deck
import app.tubenest.tube.Feed
import app.tubenest.tube.Item
import app.tubenest.tube.Suggest
import app.tubenest.tube.Target
import app.tubenest.tube.Tube
import app.tubenest.tube.What
import coil3.compose.AsyncImage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import java.io.IOException

sealed interface Where {
    data class Tab(val n: Int) : Where
    data class Search(val start: String) : Where
    data class Results(val query: String) : Where
    data class Channel(val item: Item) : Where
    data class Playlist(val item: Item) : Where
    data class Own(val page: MyPage) : Where
    /** YouTube Music's albums, artists, genres and charts; [item] is null for the last two. */
    data class Page(val target: Target, val title: String, val item: Item? = null) : Where
}

/** One page in the way back, with what it had loaded and how far it was scrolled. */
class Stop(val where: Where) {
    val lists = HashMap<String, LazyListState>()
    val feeds = HashMap<String, FeedState>()
    var chip by mutableStateOf<Chip?>(null)
    fun list(key: String = "") = lists.getOrPut(key) { LazyListState() }
}

/** Where the person is in one of the two look-alikes. Every tab keeps its place. */
@Stable
class Nav {
    private val tabs = HashMap<Int, Stop>()
    private val way = mutableStateListOf<Stop>()
    var tab by mutableIntStateOf(0)
        private set
    val now: Stop get() = way.lastOrNull() ?: tabs.getOrPut(tab) { Stop(Where.Tab(tab)) }
    val deep get() = way.isNotEmpty()

    fun go(to: Where) { if (way.lastOrNull()?.where != to) way += Stop(to) }
    /** Results take the place of the search page they came from. */
    fun replace(to: Where) { way.removeLastOrNull(); way += Stop(to) }
    fun pick(n: Int) { way.clear(); tab = n }
    /** False at the very beginning. */
    fun back(): Boolean = when { way.isNotEmpty() -> { way.removeAt(way.lastIndex); true }; tab != 0 -> { tab = 0; true }; else -> false }
}

val BAR = 48.dp

/** [scope] has to live as long as [nav], whose pages load in it. */
@Composable
fun TubeShell(nav: Nav, scope: CoroutineScope, tube: Tube, deck: Deck, mine: Mine, suggest: Suggest, actions: Actions, shorts: Boolean, onShorts: () -> Unit, onLeave: () -> Unit, onDownloads: () -> Unit) {
    val c = MaterialTheme.colorScheme
    BackHandler { if (!nav.back()) onLeave() }
    Column(Modifier.fillMaxSize().background(c.background).statusBarsPadding()) {
        val stop = nav.now
        Box(Modifier.weight(1f)) {
            when (val w = stop.where) {
                is Where.Tab -> when (w.n) {
                    0 -> TubeHome(stop, tube, scope, actions, shorts, suggest::home, { nav.pick(1) }) { nav.go(Where.Search("")) }
                    1 -> Column { TubeTop("Subs", { nav.pick(0); nav.now.chip = it }, {}) { nav.go(Where.Search("")) }; SubsPage(stop, mine, suggest, scope, actions, shorts) }
                    else -> YouPage(mine, { nav.go(Where.Own(it)) }, actions, onDownloads)
                }
                is Where.Search -> SearchPage(Site.YOUTUBE, w.start, tube, mine, { nav.back() }) { nav.replace(Where.Results(it)) }
                is Where.Own -> MyListPage(w.page, stop, mine, deck, actions) { nav.back() }
                is Where.Results -> Results(stop, w.query, tube, scope, actions, shorts, { nav.back() }) { nav.go(Where.Search(w.query)) }
                is Where.Channel -> ChannelPage(stop, w.item, tube, mine, scope, actions, shorts) { nav.back() }
                is Where.Playlist -> PlaylistPage(stop, w.item, tube, deck, scope, actions) { nav.back() }
                is Where.Page -> {}
            }
        }
        if (stop.where !is Where.Search) Row(Modifier.fillMaxWidth().background(c.background).navigationBarsPadding().height(BAR), verticalAlignment = Alignment.CenterVertically) {
            Tab(Icons.Outlined.Home, Icons.Rounded.Home, "Home", nav.tab != 2) { nav.pick(0) }
            if (shorts) Tab(Icons.Outlined.SlowMotionVideo, Icons.Outlined.SlowMotionVideo, "Shorts", false, onShorts)
            Tab(Icons.Outlined.AccountCircle, Icons.Rounded.AccountCircle, "You", nav.tab == 2) { nav.pick(2) }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Tab(icon: ImageVector, on: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) = Column(
    Modifier.weight(1f).height(BAR).clickable(role = Role.Tab, onClick = onClick).semantics(mergeDescendants = true) { this.selected = selected }, Arrangement.Center, Alignment.CenterHorizontally,
) {
    Icon(if (selected) on else icon, label, Modifier.size(26.dp))
}

@Composable
fun Press(icon: ImageVector, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) = Box(modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick), Alignment.Center) { Icon(icon, label, Modifier.size(24.dp)) }

private val TOPICS = listOf("Music" to "music videos", "Live" to "live", "Podcasts" to "podcast", "News" to "news today", "Movies" to "movie trailers", "Comedy" to "comedy", "Cooking" to "cooking recipes", "Sport" to "sports highlights", "Travel" to "travel vlog", "Learning" to "documentary")

private val HOME = listOf(Chip("Home", null)) + TOPICS.map { Chip(it.first, it.second) }
private val TOP = 96.dp

/** The name and Search, and below them the topics as plain words. */
@Composable
private fun TubeTop(selected: String, onPick: (Chip) -> Unit, onSubs: () -> Unit, modifier: Modifier = Modifier, onSearch: () -> Unit) = Column(modifier.height(TOP).background(MaterialTheme.colorScheme.background)) {
    Row(Modifier.fillMaxWidth().height(48.dp).padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(30.dp, 21.dp).background(Red, RoundedCornerShape(6.dp)), Alignment.Center) { app.tubenest.ui.BrandMark(Modifier.size(15.dp)) }
        Text("TubeNest", Modifier.weight(1f).padding(start = 6.dp), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Press(Icons.Rounded.Search, "Search", onClick = onSearch)
    }
    Row(Modifier.fillMaxWidth().height(48.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        @Composable fun word(label: String, act: () -> Unit) = Box(
            Modifier.height(36.dp).clip(CircleShape).background(if (label == selected) Red.copy(alpha = 0.22f) else androidx.compose.ui.graphics.Color.Transparent).clickable(role = Role.Tab, onClick = act).semantics { this.selected = label == selected }.padding(horizontal = 10.dp), Alignment.Center,
        ) { Text(label, style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp), maxLines = 1) }
        HOME.forEachIndexed { n, chip -> word(chip.label) { onPick(chip) }; if (n == 0) word("Subs", onSubs) }
    }
}

@Composable
private fun TubeHome(stop: Stop, tube: Tube, scope: CoroutineScope, actions: Actions, shorts: Boolean, home: suspend () -> Feed, onSubs: () -> Unit, onSearch: () -> Unit) {
    val chip = stop.chip ?: HOME.first()
    val feed = stop.feeds.getOrPut(chip.label) { FeedState(scope, { chip.params?.let { tube.search(Site.YOUTUBE, it) } ?: home() }, { tube.more(Site.YOUTUBE, "search", it) }) }
    // The top goes up with the list, and comes back as soon as the list is pulled down a little.
    val high = with(LocalDensity.current) { TOP.toPx() }
    var up by remember(chip.label) { mutableFloatStateOf(0f) }
    val follow = remember(chip.label, high) {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset { up = (up + consumed.y).coerceIn(-high, 0f); return Offset.Zero }
        }
    }
    Box(Modifier.fillMaxSize().clipToBounds().nestedScroll(follow)) {
        FeedList(feed, stop.list(chip.label), actions, true, shorts, top = TOP, cards = true)
        TubeTop(chip.label, { stop.chip = it }, onSubs, Modifier.graphicsLayer { translationY = up }, onSearch)
    }
}

/** A feed with everything around it: loading, nothing, no connection, pulling to load again. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedList(feed: FeedState, list: LazyListState, actions: Actions, wide: Boolean, shorts: Boolean, modifier: Modifier = Modifier, top: Dp = 0.dp, cards: Boolean = false, head: (@Composable (Feed) -> Unit)? = null) {
    var pulled by remember { mutableStateOf(false) }
    LaunchedEffect(feed.feed, feed.failed, pulled) { if (pulled) { delay(600); pulled = false } }
    LoadMore(list, feed)
    val pull = rememberPullToRefreshState()
    PullToRefreshBox(pulled, { pulled = true; feed.load(true) }, modifier.fillMaxSize(), pull, indicator = { PullToRefreshDefaults.Indicator(pull, pulled, Modifier.align(Alignment.TopCenter).padding(top = top)) }) {
        val now = feed.feed
        LazyColumn(Modifier.fillMaxSize().testTag("feed"), list, PaddingValues(top = top, bottom = 24.dp)) {
            when {
                now != null -> {
                    if (head != null) item("head") { head(now) }
                    if (now.items.isEmpty()) item("none") { Notice("Nothing here", "") } else shelves(now, actions, wide, shorts, cards)
                }
                feed.failed -> item("failed") { Notice("No connection", "Check the internet connection. Your downloads still play.", "Try again") { feed.load() } }
                else -> item("wait") { Skeleton(wide) }
            }
        }
    }
}

@Composable
private fun Results(stop: Stop, query: String, tube: Tube, scope: CoroutineScope, actions: Actions, shorts: Boolean, onBack: () -> Unit, onEdit: () -> Unit) = Column {
    val chip = stop.chip
    val feed = stop.feeds.getOrPut(chip?.label.orEmpty()) { FeedState(scope, { tube.search(Site.YOUTUBE, query, chip?.params) }, { tube.more(Site.YOUTUBE, "search", it) }) }
    Row(Modifier.fillMaxWidth().height(48.dp).padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Press(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onClick = onBack)
        Box(Modifier.weight(1f).height(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant).clickable(onClick = onEdit).padding(horizontal = 14.dp), Alignment.CenterStart) { Text(query, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
    val chips = (stop.feeds[""]?.feed?.chips.orEmpty()).filter { it.label != "Shorts" || shorts }
    if (chips.isNotEmpty()) Chips(chips, chip?.label ?: chips.first().label) { stop.chip = it.takeIf { c -> c.label != chips.first().label } }
    FeedList(feed, stop.list(chip?.label.orEmpty()), actions, true, shorts)
}

@Composable
private fun ChannelPage(stop: Stop, item: Item, tube: Tube, mine: Mine, scope: CoroutineScope, actions: Actions, shorts: Boolean, onBack: () -> Unit) = Column {
    val chip = stop.chip
    val feed = stop.feeds.getOrPut(chip?.label.orEmpty()) { FeedState(scope, { tube.page(Site.YOUTUBE, item.id, chip?.params) }, { tube.more(Site.YOUTUBE, "browse", it) }) }
    val header = stop.feeds[""]?.feed?.header
    Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
        Press(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onClick = onBack)
        Text(header?.title ?: item.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    FeedList(feed, stop.list(chip?.label.orEmpty()), actions, false, shorts) { now ->
        Column {
            val h = header ?: now.header
            if (h?.banner != null) AsyncImage(h.banner, null, Modifier.fillMaxWidth().padding(horizontal = 12.dp).aspectRatio(6.05f).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
            Row(Modifier.padding(12.dp, 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(h?.image ?: item.image, item.title, 72.dp)
                Column(Modifier.padding(start = 14.dp)) {
                    Text(h?.title ?: item.title, style = MaterialTheme.typography.titleLarge)
                    Text(h?.by.orEmpty(), style = MaterialTheme.typography.bodySmall)
                    Text(h?.info.orEmpty(), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
            }
            if (!h?.about.isNullOrEmpty()) Text(h!!.about, Modifier.padding(horizontal = 12.dp), MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
            val subscribed = mineOf(mine, Mine.SUBSCRIPTIONS, Site.YOUTUBE).any { it.id == item.id }
            Pill(if (subscribed) "Subscribed" else "Subscribe", Modifier.fillMaxWidth().padding(12.dp, 12.dp, 12.dp, 4.dp), !subscribed) {
                mine.toggle(Mine.SUBSCRIPTIONS, Site.YOUTUBE, item.copy(what = What.CHANNEL, title = h?.title ?: item.title, by = h?.by.orEmpty(), image = h?.image ?: item.image))
            }
            val chips = stop.feeds[""]?.feed?.chips.orEmpty().filter { it.label != "Shorts" || shorts }
            if (chips.isNotEmpty()) Chips(chips, chip?.label ?: chips.first().label, Modifier.padding(top = 8.dp)) { stop.chip = it.takeIf { c -> c.label != chips.first().label } }
        }
    }
}

@Composable
private fun PlaylistPage(stop: Stop, item: Item, tube: Tube, deck: Deck, scope: CoroutineScope, actions: Actions, onBack: () -> Unit) = Column {
    val feed = stop.feeds.getOrPut("") { FeedState(scope, { tube.playlist(Site.YOUTUBE, item.id) }, { tube.more(Site.YOUTUBE, "browse", it) }) }
    Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) { Press(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onClick = onBack) }
    fun play(at: Item?, shuffle: Boolean = false) {
        val items = feed.feed?.items.orEmpty()
        val list = if (shuffle) items.shuffled() else items
        deck.play(Site.YOUTUBE, list, at?.let { list.indexOf(it) } ?: 0, item.id, feed.feed?.header?.title ?: item.title, feed.feed?.next, shuffle)
    }
    FeedList(feed, stop.list(), Actions({ play(it); actions.open(it) }, actions.channel, actions.menu), false, true) { now ->
        Column(Modifier.padding(16.dp, 4.dp, 16.dp, 12.dp), Arrangement.spacedBy(10.dp)) {
            Still(now.items.firstOrNull()?.copy(length = "") ?: item, Modifier.fillMaxWidth(), 12.dp)
            Text(now.header?.title ?: item.title, style = MaterialTheme.typography.titleLarge)
            Text(listOf(now.header?.by, now.header?.info).filter { !it.isNullOrEmpty() }.joinToString(" · "), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("Play all", Modifier.weight(1f), true, Icons.Rounded.PlayArrow) { now.items.firstOrNull()?.let { play(it); actions.open(it) } }
                Pill("Shuffle", Modifier.weight(1f), icon = Icons.Rounded.Shuffle) { play(null, true); deck.queue?.item?.let(actions.open) }
            }
        }
    }
}

/** Typing or speaking, with earlier searches and suggestions. */
@Composable
fun SearchPage(site: Site, start: String, tube: Tube, mine: Mine, onBack: () -> Unit, onSearch: (String) -> Unit) = Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
    var text by remember { mutableStateOf(TextFieldValue(start, TextRange(start.length))) }
    var found by remember { mutableStateOf(emptyList<String>()) }
    val focus = remember { FocusRequester() }
    val recent = mineOf(mine, Mine.SEARCHES, site).map { it.title }
    val context = LocalContext.current
    val c = MaterialTheme.colorScheme
    LaunchedEffect(Unit) { focus.requestFocus() }
    LaunchedEffect(text.text) {
        val t = text.text.trim()
        if (t.isEmpty()) { found = emptyList(); return@LaunchedEffect }
        delay(120) // not for every letter while typing fast
        try { found = tube.suggest(site, t).first } catch (e: IOException) { /* typing goes on without */ }
    }
    fun go(what: String) { if (what.isNotBlank()) { mine.searched(site, what.trim()); onSearch(what.trim()) } }
    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r -> r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let(::go) }
    Row(Modifier.fillMaxWidth().height(52.dp).padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Press(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onClick = onBack)
        Row(Modifier.weight(1f).height(38.dp).background(c.surfaceVariant, CircleShape).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f), Alignment.CenterStart) {
                if (text.text.isEmpty()) Text("Search ${if (site == Site.MUSIC) "songs, artists" else "YouTube"}", color = c.onSurfaceVariant, maxLines = 1)
                BasicTextField(
                    text, { text = it }, Modifier.fillMaxWidth().focusRequester(focus).testTag("search"), textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.onSurface), singleLine = true, cursorBrush = SolidColor(c.onSurface),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions { go(text.text) },
                )
            }
            if (text.text.isNotEmpty()) Press(Icons.Rounded.Close, "Clear") { text = TextFieldValue("") }
        }
        Press(Icons.Rounded.Mic, "Speak") {
            try { voice.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)) }
            catch (e: ActivityNotFoundException) { Toast.makeText(context, "This phone has no app for speaking a search.", Toast.LENGTH_SHORT).show() }
        }
    }
    val old = text.text.isBlank()
    LazyColumn(Modifier.fillMaxSize()) {
        items(if (old) recent else (recent.filter { it.startsWith(text.text.trim(), true) }.take(3) + found).distinct()) { s ->
            Row(Modifier.fillMaxWidth().clickable { go(s) }.heightIn(min = 48.dp).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(if (old || s in recent) Icons.Rounded.History else Icons.Rounded.Search, null, Modifier.size(22.dp))
                Text(s, Modifier.weight(1f).padding(horizontal = 18.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
                if (old) Press(Icons.Rounded.Close, "Remove $s") { mine.remove(Mine.SEARCHES, site, s) } else Press(Icons.Rounded.NorthWest, "Edit $s") { text = TextFieldValue(s, TextRange(s.length)) }
            }
        }
    }
}
