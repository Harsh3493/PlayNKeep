package app.tubenest

import android.content.ComponentName
import android.media.AudioManager
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.tubenest.core.AdRules
import app.tubenest.core.Site
import app.tubenest.data.AppSettings
import app.tubenest.data.Mine
import app.tubenest.playback.rememberPlayerState
import app.tubenest.tube.Item
import app.tubenest.tube.Repeat
import app.tubenest.tube.What
import app.tubenest.ui.Adaptive
import app.tubenest.ui.Main
import app.tubenest.ui.TubeNestTheme
import app.tubenest.watch.WatchService
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.TimeUnit

/** Uses the real sites, signed out. */
@RunWith(AndroidJUnit4::class)
class WatchTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val test = InstrumentationRegistry.getInstrumentation()
    private val app = App.of(test.targetContext)
    private var settings by mutableStateOf(AppSettings())
    private var link by mutableStateOf<String?>(null)

    @Before fun open() = rule.setContent { TubeNestTheme(settings) { Adaptive { Main(app.watch, settings, rememberPlayerState()) { link = it } } } }

    @After fun close() = test.runOnMainSync { app.deck.close(); app.watch.clear() }

    private fun until(what: String, seconds: Long = 40, check: () -> Boolean) = try { rule.waitUntil(seconds * 1000, check) } catch (e: Throwable) { throw AssertionError("$what, but plays ${app.watch.playing.value}", e) }
    private fun visit(site: Site, id: String) = test.runOnMainSync { app.watch.show(site); app.deck.play(site, Item(if (site == Site.MUSIC) What.SONG else What.VIDEO, id, "Test")) }
    private fun back() { test.runOnMainSync { rule.activity.onBackPressedDispatcher.onBackPressed() }; rule.waitForIdle() }
    private fun shows(label: String) = rule.onAllNodesWithContentDescription(label).fetchSemanticsNodes().isNotEmpty()
    private fun wide() = rule.activity.resources.configuration.let { it.screenWidthDp > it.screenHeightDp }
    private fun tagged(tag: String) = rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    /** Plays the long video in the large player. */
    private fun watchLong() {
        visit(Site.YOUTUBE, LONG)
        until("video plays") { plays(LONG) }
        rule.onNodeWithTag("miniPlayer").performClick()
        until("large") { tagged("picture") && !tagged("miniPlayer") }
    }
    /** True once [tag] is where it was the last time this was asked. */
    private fun rests(tag: String): Boolean = rule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot.let { now -> (now == seen).also { seen = now } }
    private var seen: androidx.compose.ui.geometry.Rect? = null
    private fun buttons() = rule.onAllNodesWithTag("downloadPlaying").fetchSemanticsNodes().size
    private fun plays(id: String) = app.watch.playing.value.let { it?.id == id && it.playing && it.positionMs > 500 }

    @Test fun tilesOpenTheSitesAndBackReturns() {
        rule.onNodeWithText("YouTube").performClick()
        until("suggestions") { rule.onAllNodesWithContentDescription("More").fetchSemanticsNodes().size > 1 }
        assertEquals(0, buttons())
        rule.onNodeWithContentDescription("Search").performClick()
        until("search") { tagged("search") }
        back()
        until("home") { !tagged("search") }
        back()
        until("closes") { app.watch.open == null }
        rule.onNodeWithText("Paste link").assertIsDisplayed()
    }

    @Test fun swipeDownKeepsPlayingWhileSearching() {
        watchLong()
        rule.onNodeWithTag("picture").performTouchInput { swipeDown(centerY, centerY + 1200f, 200) }
        until("small") { tagged("miniPlayer") }
        rule.onNodeWithContentDescription("Search").performClick()
        rule.onNodeWithTag("search").performTextInput("despacito")
        rule.onNodeWithTag("search").performImeAction()
        until("results") { rule.onAllNodesWithContentDescription("More").fetchSemanticsNodes().isNotEmpty() }
        assertTrue("still plays", plays(LONG))
        rule.onNodeWithTag("miniPlayer").performTouchInput { swipeRight(startX = centerX, durationMillis = 100) }
        until("closed") { app.deck.queue == null && app.watch.playing.value == null }
    }

    @Test fun doubleTapSkipsAndTheMenuSetsQualityAndSpeed() {
        watchLong()
        val from = app.watch.playing.value!!.positionMs
        rule.onNodeWithTag("picture").performTouchInput { doubleClick(Offset(width * 0.9f, height / 2f)) }
        until("skips 10 s", 4) { (app.watch.playing.value?.positionMs ?: 0) > from + 9_000 }
        fun menu() { rule.onNodeWithTag("picture").performTouchInput { click(Offset(width / 2f, height * 0.3f)) }; until("controls") { shows("Settings") }; rule.onNodeWithContentDescription("Settings").performClick() }
        menu()
        rule.onNodeWithText("Quality").performClick()
        rule.onNodeWithText("Advanced").performClick()
        rule.onNodeWithText("480p").performClick()
        until("480p") { app.watch.playing.value?.level == "large" }
        menu()
        rule.onNodeWithText("Playback speed").performClick()
        rule.onNodeWithText("1.5x").performClick()
        until("faster") { app.watch.playing.value?.rate == 1.5f }
    }

    @Test fun swipeUpIsFullScreenAndBackGoesStepByStep() {
        watchLong()
        rule.onNodeWithTag("picture").performTouchInput { swipeUp(centerY, centerY - 400f, 150) }
        until("turns") { wide() }
        back()
        until("upright") { !wide() }
        assertTrue("still large", tagged("picture") && !tagged("miniPlayer"))
        back()
        until("small") { tagged("miniPlayer") }
        assertTrue("plays on", app.watch.playing.value?.playing == true)
        back()
        until("leaves YouTube") { app.watch.open == null }
    }

    @Test fun theNextVideoFollowsAfterAMomentToSayNo() {
        watchLong()
        until("what's next") { app.deck.upNext != null }
        test.runOnMainSync { app.watch.seek(app.watch.playing.value!!.durationMs - 1_500) }
        until("asks") { app.deck.countdown != null }
        rule.onNodeWithText("Play now").performClick()
        until("next one plays") { app.watch.playing.value.let { it != null && it.id != LONG && it.playing && it.positionMs > 500 } }
    }

    @Test fun theButtonDownloadsWhatPlaysAndCanBeTurnedOff() {
        visit(Site.YOUTUBE, LONG)
        until("video plays with sound") { plays(LONG) }
        rule.waitForIdle()
        assertEquals("the small video has none", 0, buttons())
        rule.onNodeWithTag("miniPlayer").performClick()
        until("large, with its own Download") { shows("Download") && !tagged("miniPlayer") }
        rule.waitForIdle()
        assertEquals("not two of them", 0, buttons())
        // For the video when the app's own pages are in front.
        back()
        back()
        until("own pages") { app.watch.open == null }
        until("button") { buttons() == 1 }
        rule.onNodeWithTag("downloadPlaying").performClick()
        until("its link") { link == "https://www.youtube.com/watch?v=$LONG" }
        settings = settings.copy(floatingVideo = false)
        until("button goes") { buttons() == 0 }
        settings = settings.copy(floatingVideo = true)
        until("button returns") { buttons() == 1 }
        rule.onNodeWithContentDescription("Stop").performClick()
        until("button goes with the video") { buttons() == 0 && rule.onAllNodesWithContentDescription("Stop").fetchSemanticsNodes().isEmpty() }
        assertNull(app.watch.playing.value)
    }

    @Test fun oneAtATimeAndTheControlsReachThePage() {
        visit(Site.YOUTUBE, LONG)
        until("video plays") { plays(LONG) }
        visit(Site.MUSIC, SONG)
        until("song takes over") { plays(SONG) }
        var paused = ""
        test.runOnMainSync { app.watch.pages[Site.YOUTUBE]!!.web.evaluateJavascript("document.querySelector('video').paused") { paused = it } }
        until("video paused") { paused == "true" }

        val controller = MediaController.Builder(test.targetContext, SessionToken(test.targetContext, ComponentName(test.targetContext, WatchService::class.java))).buildAsync().get(10, TimeUnit.SECONDS)
        try {
            test.runOnMainSync { controller.pause() }
            until("pause") { app.watch.playing.value?.playing == false }
            test.runOnMainSync { controller.play() }
            until("play") { app.watch.playing.value?.playing == true }
            test.runOnMainSync { controller.seekTo(60_000) }
            until("seek") { (app.watch.playing.value?.positionMs ?: 0) >= 60_000 }
            test.runOnMainSync { controller.seekToNext() }
            until("next song") { app.watch.playing.value.let { it != null && it.id != SONG && it.playing } }
        } finally { test.runOnMainSync { controller.release() } }
    }

    private fun top(tag: String) = rule.onNodeWithTag(tag).fetchSemanticsNode().positionInRoot.y

    @Test fun eachSiteKeepsItsOwnSmallPlayer() {
        fun paused(site: Site): Boolean { var p = ""; test.runOnMainSync { app.watch.pages[site]!!.web.evaluateJavascript("document.querySelector('video').paused") { p = it } }; until("answers") { p.isNotEmpty() }; return p == "true" }
        fun show(site: Site) { test.runOnMainSync { app.watch.show(site) }; rule.waitForIdle() }
        visit(Site.YOUTUBE, LONG)
        until("video plays") { plays(LONG) }
        show(Site.MUSIC)
        until("the video stops") { paused(Site.YOUTUBE) }
        assertFalse("and isn't shown in Music", tagged("miniPlayer"))
        assertNull(app.deck.queue)
        visit(Site.MUSIC, SONG)
        until("song plays") { plays(SONG) }
        show(Site.YOUTUBE)
        until("the song stops") { paused(Site.MUSIC) }
        assertEquals("YouTube's last is there again", LONG, app.deck.queue?.item?.id)
        until("small and paused") { tagged("miniPlayer") && app.watch.playing.value.let { it?.id == LONG && !it.playing } }
        Thread.sleep(1_500)
        assertEquals("it doesn't start by itself", false, app.watch.playing.value?.playing)
        rule.onNodeWithContentDescription("Play").performClick()
        until("goes on") { plays(LONG) }
        show(Site.MUSIC)
        assertEquals("Music's last too", SONG, app.deck.queue?.item?.id)
        test.runOnMainSync { app.deck.close() }
        assertNull(app.deck.queue)
        show(Site.YOUTUBE)
        assertEquals("closing the song leaves the video", LONG, app.deck.queue?.item?.id)
    }

    @Test fun swipingTheSmallVideoDownClosesIt() {
        watchLong()
        back()
        until("small") { tagged("miniPlayer") && rests("miniPlayer") }
        rule.onNodeWithTag("miniPlayer").performTouchInput { swipeDown(centerY, centerY + 40f, 400) }
        until("a small move isn't enough") { rests("miniPlayer") }
        assertEquals(LONG, app.deck.queue?.item?.id)
        rule.onNodeWithTag("miniPlayer").performTouchInput { swipeDown(centerY, centerY + 300f, 120) }
        until("closed and stopped", 5) { app.deck.queue == null && app.watch.playing.value == null && !tagged("miniPlayer") }
    }

    @Test fun theSmallVideoGoesToAnyCorner() {
        watchLong()
        back()
        until("small, at the lower right") { tagged("miniPlayer") && rests("miniPlayer") }
        val root = rule.onRoot().fetchSemanticsNode().boundsInRoot
        fun place() = rule.onNodeWithTag("miniPlayer").fetchSemanticsNode().boundsInRoot
        assertTrue("starts at the lower right", place().center.x > root.center.x && place().center.y > root.center.y)
        val from = place().center
        rule.onRoot().performTouchInput { down(from); repeat(30) { moveBy(Offset((root.width * 0.2f - from.x) / 30, (root.height * 0.2f - from.y) / 30), 16) }; repeat(6) { moveBy(Offset.Zero, 30) }; up() }
        until("rests at the upper left") { place().let { it.left < 60f && it.center.y < root.height / 3 } && rests("miniPlayer") }
        rule.onNodeWithTag("miniPlayer").performClick()
        until("large") { tagged("picture") && !tagged("miniPlayer") }
        back()
        until("small at the lower right again") { tagged("miniPlayer") && rests("miniPlayer") && place().center.x > root.center.x && place().center.y > root.center.y }
    }

    @Test fun eachSiteHasItsOwnSettingsAndAWayToTheOther() {
        test.runOnMainSync { app.watch.show(Site.YOUTUBE) }
        rule.onNodeWithTag("switch").performClick()
        until("Music") { app.watch.open == Site.MUSIC }
        rule.onNodeWithContentDescription("YouTube Music settings").performClick()
        until("its settings") { tagged("siteSettings") }
        val key = app.mine.pauseKey(Mine.SEARCHES, Site.MUSIC)
        rule.onNodeWithText("Pause search history").performClick()
        until("paused") { key in app.mine.paused }
        app.mine.searched(Site.MUSIC, "not to be kept")
        Thread.sleep(500)
        assertTrue("a paused history isn't added to", app.mine.everything(Site.MUSIC).value.orEmpty().none { it.title == "not to be kept" })
        rule.onNodeWithText("Pause search history").performClick()
        until("goes on") { key !in app.mine.paused }
        back()
        // Suggestions come with songs that can be played at once.
        rule.onNodeWithText("Search").performClick()
        rule.onNodeWithText("Type to search").performClick()
        rule.onNodeWithTag("search").performTextInput("tum hi ho")
        until("suggestions and songs") { shows("Edit tum hi ho") && tagged("song") }
        back(); back()
        back()
        until("Back leads to PlayNKeep, not to YouTube") { app.watch.open == null }
    }

    @Test fun twoTapsOnTheCoverSkip() {
        visit(Site.MUSIC, SONG)
        until("song plays") { plays(SONG) }
        rule.onNodeWithTag("songMini").performClick()
        until("large") { top("songPage") == 0f }
        val from = app.watch.playing.value!!.positionMs
        rule.mainClock.autoAdvance = false // or the sign is gone before it can be looked at
        rule.onNodeWithTag("doubleTap").performTouchInput { doubleClick(Offset(width * 0.8f, height / 2f)) }
        rule.mainClock.advanceTimeBy(150)
        rule.onNodeWithText("10 seconds").assertExists()
        rule.mainClock.autoAdvance = true
        until("skips", 4) { (app.watch.playing.value?.positionMs ?: 0) > from + 9_000 }
    }

    @Test fun aSkipShowsItsSecondsOnTheBar() {
        watchLong()
        rule.onNodeWithTag("picture").performTouchInput { doubleClick(Offset(width * 0.85f, height / 2f)) }
        until("the seconds") { rule.onAllNodesWithText("+10").fetchSemanticsNodes().isNotEmpty() }
        until("and gone again") { rule.onAllNodesWithText("+10").fetchSemanticsNodes().isEmpty() }
    }

    @Test fun theDescriptionOpensUnderTheVideo() {
        watchLong()
        until("the page knows more") { rule.onAllNodesWithText("more").fetchSemanticsNodes().isNotEmpty() }
        rule.onAllNodesWithText("more")[0].performClick()
        until("description") { tagged("description") }
        rule.waitForIdle()
        assertTrue("the video stays in sight", top("under") >= rule.onNodeWithTag("picture").fetchSemanticsNode().boundsInRoot.bottom - 2)
        back()
        until("only the description closes") { !tagged("description") }
        assertTrue("still large", tagged("picture") && !tagged("miniPlayer"))
        rule.onAllNodesWithText("more")[0].performClick()
        until("open again") { tagged("description") }
        rule.waitForIdle()
        rule.onNodeWithTag("description").performTouchInput { swipeDown(height * 0.1f, height * 0.9f, 150) }
        until("pulled away") { !tagged("description") }
    }

    @Test fun thePlayersStayUnderTheFinger() {
        watchLong()
        back()
        until("small") { tagged("miniPlayer") && rests("miniPlayer") && top("miniPlayer") > 1200 }
        val from = rule.onNodeWithTag("miniPlayer").fetchSemanticsNode().boundsInRoot.center
        val video = top("miniPlayer")
        rule.onRoot().performTouchInput { down(from); repeat(20) { moveBy(Offset(0f, -30f)) } }
        rule.waitForIdle()
        assertEquals("the video goes up with it", video - 600, top("miniPlayer"), 90f)
        rule.onRoot().performTouchInput { up() }
        until("and is back in a corner") { rests("miniPlayer") }
        // Down as far as it goes, and the finger still on it.
        rule.onNodeWithTag("miniPlayer").performClick()
        until("large") { tagged("picture") && !tagged("miniPlayer") }
        rule.onRoot().performTouchInput { down(Offset(width / 2f, height * 0.15f)); repeat(20) { moveBy(Offset(0f, height * 0.04f)) } }
        rule.waitForIdle()
        assertEquals("never a button over the video", 0, buttons())
        rule.onRoot().performTouchInput { up() }
        until("small again") { tagged("miniPlayer") && rests("miniPlayer") }

        visit(Site.MUSIC, SONG)
        until("song plays") { plays(SONG) }
        until("the small song has the button") { buttons() == 1 }
        rule.onNodeWithTag("songMini").performClick()
        until("large") { top("songPage") == 0f }
        until("the large one has its own Download") { buttons() == 0 && rule.onAllNodesWithText("Download").fetchSemanticsNodes().size == 1 }
        rule.onRoot().performTouchInput { down(Offset(width / 2f, height * 0.3f)); repeat(20) { moveBy(Offset(0f, 30f)) } }
        rule.waitForIdle()
        assertEquals("the song goes down with it", 600f, top("songPage"), 90f)
        assertEquals("out of the way", 0, buttons())
        rule.onRoot().performTouchInput { up() }
        until("back again") { buttons() == 1 }
    }

    @Test fun theButtonMovesOnlyWhenHeld() {
        visit(Site.MUSIC, SONG)
        until("button") { buttons() == 1 }
        val button = rule.onNodeWithTag("downloadPlaying")
        fun top() = button.fetchSemanticsNode().positionInRoot.y
        val at = top()
        button.performTouchInput { down(center); repeat(10) { moveBy(Offset(0f, -40f)) }; up() }
        rule.waitForIdle()
        assertEquals("a swipe leaves it", at, top(), 2f)
        button.performTouchInput { down(center); advanceEventTime(800); repeat(10) { moveBy(Offset(0f, -40f)) }; up() }
        rule.waitForIdle()
        assertTrue("held, it moves from $at to ${top()}", at - top() > 250)
        assertNull("moving isn't tapping", link)
        button.performTouchInput { down(center); advanceEventTime(800); up() }
        rule.waitForIdle()
        assertNull("holding isn't tapping", link)
        button.performClick()
        until("tap still downloads") { link != null }
    }

    @Test fun aSongKeepsPlayingSmallInMusicButNotOverYouTube() {
        visit(Site.MUSIC, SONG)
        until("song plays") { plays(SONG) }
        rule.onNodeWithTag("songMini").performClick()
        until("who sings, and more songs") { (app.deck.queue?.items?.size ?: 0) > 5 && app.deck.queue!!.item.by.isNotEmpty() }
        // Half way up, the queue scrolls by itself, and the player stays usable above it.
        rule.onNodeWithContentDescription("Your queue").performClick()
        until("queue, half way up") { tagged("queue") && top("songSheet") > 700 && rests("songSheet") }
        val half = top("songSheet")
        fun low() = rule.onNodeWithContentDescription("Playing").fetchSemanticsNode().boundsInRoot.top
        val row = low()
        rule.onNodeWithTag("queue").performTouchInput { swipe(Offset(width / 2f, height * 0.3f), Offset(width / 2f, height * 0.2f), 400) }
        until("the list goes up") { rule.onAllNodesWithContentDescription("Playing").fetchSemanticsNodes().isEmpty() || low() < row - 40 }
        assertEquals("and the sheet stays", half, top("songSheet"), 2f)
        rule.onNodeWithTag("queue").performTouchInput { swipe(Offset(width / 2f, height * 0.1f), Offset(width / 2f, height * 0.4f), 200) }
        rule.waitForIdle()
        assertEquals("also when the list is at its top", half, top("songSheet"), 2f)
        // Another flavour of the mix.
        until("flavours") { app.deck.tunes.size > 1 }
        val after = app.deck.queue!!.items.drop(1).map { it.id }
        rule.onNodeWithText(app.deck.tunes[1].label).performClick()
        until("other songs follow") { app.deck.queue!!.items.drop(1).map { it.id } != after && app.deck.queue!!.item.id == SONG }
        // Further up, the player folds into a bar at the top; pulled down, it is half way again.
        rule.onNodeWithTag("songSheet").performTouchInput { swipe(Offset(width / 2f, 20f), Offset(width / 2f, 20f - half * 0.6f), 300) }
        until("the whole queue") { top("songSheet") < 700 && rests("songSheet") }
        rule.onNodeWithTag("songSheet").performTouchInput { swipe(Offset(width / 2f, 20f), Offset(width / 2f, half * 0.6f), 900) }
        until("half way again") { rests("songSheet") && kotlin.math.abs(top("songSheet") - half) < 2f }
        back()
        until("queue closes, and the song stays large") { !tagged("queue") && top("songPage") == 0f }
        rule.onNodeWithTag("songPage").performTouchInput { swipeUp(height * 0.8f, height * 0.3f, 200) }
        until("a long swipe opens all of it") { tagged("queue") && top("songSheet") < 700 && rests("songSheet") }
        rule.onNodeWithTag("queue").performTouchInput { swipeDown(height * 0.1f, height * 0.8f, 200) }
        until("and one down brings it lower, as the list is at its top") { top("songSheet") > 700 }
        if (tagged("queue")) back()
        until("closed") { !tagged("queue") }
        until("the song has lyrics") { rule.onAllNodesWithText("Lyrics").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Lyrics").performClick()
        until("lyrics, half way up") { tagged("lyrics") && top("songSheet") > 700 }
        back()
        until("the queue's name is back") { !tagged("lyrics") && rule.onAllNodesWithText(" mix", substring = true).fetchSemanticsNodes().isNotEmpty() }
        val first = app.deck.queue!!.item.id
        rule.onNodeWithTag("covers").performTouchInput { swipeLeft(width * 0.8f, width * 0.15f, 250) }
        until("the next song") { app.deck.queue!!.item.id != first }
        rule.onNodeWithTag("covers").performTouchInput { swipeRight(width * 0.15f, width * 0.8f, 250) }
        until("the first again") { app.deck.queue!!.item.id == first }
        until("it plays") { plays(SONG) }
        rule.onNodeWithTag("songPage").performTouchInput { swipeDown(height * 0.6f, height * 0.95f, 150) }
        rule.waitForIdle()
        rule.onNodeWithTag("songMini").assertIsDisplayed()
        assertTrue("still plays", app.watch.playing.value.let { it?.id == SONG && it.playing })
        // YouTube has a player of its own.
        test.runOnMainSync { app.watch.show(Site.YOUTUBE) }
        until("suggestions") { rule.onAllNodesWithText("Subs").fetchSemanticsNodes().isNotEmpty() }
        assertFalse(tagged("songMini"))
        until("the song stops") { app.watch.playing.value?.playing != true }
    }

    @Test fun backMakesASongSmallAlsoAfterChangingSites() {
        rule.onNodeWithText("YouTube").performClick()
        until("suggestions") { rule.onAllNodesWithContentDescription("More").fetchSemanticsNodes().size > 1 }
        visit(Site.MUSIC, SONG)
        until("song plays") { plays(SONG) }
        rule.onNodeWithTag("songMini").performClick()
        rule.waitForIdle()
        back()
        assertEquals("still in Music", Site.MUSIC, app.watch.open)
        back()
        until("only then leaves") { app.watch.open == null }
        // Lists that were open before still load.
        test.runOnMainSync { app.tube.forget(); app.watch.show(Site.YOUTUBE) }
        rule.waitForIdle()
        rule.onNodeWithTag("feed").performTouchInput { swipeDown(height * 0.2f, height * 0.9f, 400) }
        until("asks again", 20) { app.tube.size > 0 }
    }

    /** Android ends pages that aren't in use when memory runs short. */
    @Test fun aPausedVideoStaysPausedWhenItsPageIsLost() {
        visit(Site.YOUTUBE, LONG)
        until("video plays") { plays(LONG) }
        test.runOnMainSync { app.watch.seek(60_000) }
        until("further on") { (app.watch.playing.value?.positionMs ?: 0) > 60_000 && plays(LONG) }
        test.runOnMainSync { app.watch.pause() }
        until("paused") { app.watch.playing.value?.playing == false }
        val lost = app.watch.pages[Site.YOUTUBE]!!.web
        test.runOnMainSync { lost.webViewRenderProcess!!.terminate() }
        until("a new page") { app.watch.pages[Site.YOUTUBE].let { it != null && it.web !== lost } }
        Thread.sleep(5_000)
        assertEquals("still paused", false, app.watch.playing.value?.playing)
        test.runOnMainSync { app.watch.play() }
        until("goes on where it was") { plays(LONG) && app.watch.playing.value!!.positionMs > 58_000 }
    }

    @Test fun newAdRulesReachAPageThatIsOpen() {
        val file = java.io.File(app.noBackupFilesDir, "ad-rules.json")
        val before = if (file.exists()) file.readText() else null
        try {
            test.runOnMainSync { app.watch.show(Site.YOUTUBE) }
            until("ready") { runBlocking(kotlinx.coroutines.Dispatchers.Main) { runCatching { app.tube.search(Site.YOUTUBE, "music") }.isSuccess } }
            var mark = ""
            fun marked() = test.runOnMainSync { app.watch.pages[Site.YOUTUBE]!!.web.evaluateJavascript("String(window.oldPage)") { mark = it } }
            test.runOnMainSync { app.watch.pages[Site.YOUTUBE]!!.web.evaluateJavascript("window.oldPage = 1", null) }
            test.runOnMainSync { app.watch.rulesChanged() }
            marked(); until("same rules, same page", 5) { mark == "\"1\"" }
            file.delete()
            file.writeText(AdRules.write(AdRules.BUILT_IN + AdRules.Rule("set", listOf("nestTest", "undefined"))))
            test.runOnMainSync { app.watch.rulesChanged() }
            until("loads anew", 20) { marked(); mark == "\"undefined\"" }
        } finally { if (before != null) file.writeText(before) else file.delete() }
    }

    @Test fun aLongListIsPlayedWholeAndWhatCannotPlayIsPassed() {
        val feed = runBlocking(kotlinx.coroutines.Dispatchers.Main) { app.tube.playlist(Site.YOUTUBE, "PLFgquLnL59alCl_2TQvOiD5Vgm1hCaGSI") }
        assertTrue("comes in parts", feed.next != null)
        test.runOnMainSync {
            app.watch.show(Site.YOUTUBE)
            app.deck.play(Site.YOUTUBE, listOf(Item(What.VIDEO, "aaaaaaaaaaa", "Not there")) + feed.items, next = feed.next)
        }
        until("the rest comes") { app.deck.queue!!.items.size > feed.items.size + 30 }
        until("goes past the one that isn't there") { app.deck.queue!!.at > 0 && app.watch.playing.value?.playing == true }
    }

    @Test fun stoppingFromOutsideClosesThePlayer() {
        visit(Site.YOUTUBE, LONG)
        until("video plays") { plays(LONG) }
        test.runOnMainSync { app.watch.stop() }
        until("closed") { app.deck.queue == null && !tagged("miniPlayer") }
    }

    /** A notification that is ready only after the stop brings the service back. It must show itself before it goes, or Android ends the app. */
    @Test fun aServiceThatComesBackTooLateDoesNotEndTheApp() {
        repeat(5) {
            test.runOnMainSync {
                val late = android.content.Intent(test.targetContext, WatchService::class.java).putExtra("androidx.media3.session.intent.uid", "from the one before")
                androidx.core.content.ContextCompat.startForegroundService(test.targetContext, late)
            }
            Thread.sleep(1_000)
        }
        @Suppress("DEPRECATION")
        val left = test.targetContext.getSystemService(android.app.ActivityManager::class.java).getRunningServices(50).filter { it.service.className.endsWith("WatchService") }
        assertTrue("and it doesn't stay", left.isEmpty())
    }

    @Test fun aMixPlaysAndRepeatAllKeepsTheListAsItIs() {
        var opened: Boolean? = null
        test.runOnMainSync { app.watch.show(Site.YOUTUBE); app.deck.playList(Site.YOUTUBE, "RD$LONG", LONG) { opened = it } }
        until("mix opens") { opened == true && app.deck.queue!!.items.size > 5 }
        until("mix plays") { app.watch.playing.value?.playing == true }
        test.runOnMainSync {
            app.deck.repeat = Repeat.ALL
            app.watch.show(Site.MUSIC)
            app.deck.play(Site.MUSIC, listOf(Item(What.SONG, SONG, "Test"), Item(What.SONG, LONG, "Test 2")))
        }
        try {
            until("song's facts") { app.deck.song != null }
            rule.waitForIdle()
            assertEquals(2, app.deck.queue!!.items.size)
            test.runOnMainSync { app.deck.skip(1); app.deck.skip(1) }
            assertEquals("back at the first", 0, app.deck.queue!!.at)
        } finally { test.runOnMainSync { app.deck.repeat = Repeat.OFF } }
    }

    /** Before Android 12, Back would end the screen, and with it the page's window and the sound. */
    @Test fun playsOnAfterBackLeavesTheApp() {
        visit(Site.YOUTUBE, LONG)
        until("video plays") { plays(LONG) }
        test.runOnMainSync { app.watch.close() }
        rule.waitForIdle()
        test.runOnMainSync { rule.activity.onBackPressedDispatcher.onBackPressed() }
        Thread.sleep(3_000)
        val from = app.watch.playing.value?.positionMs ?: 0
        Thread.sleep(8_000)
        val now = app.watch.playing.value
        assertTrue("went from $from to $now", now != null && now.playing && now.positionMs - from > 5_000)
    }

    /** Android may hand them to the session for downloads, because both belong to this app. */
    @Test fun headsetButtonsReachThePage() {
        visit(Site.MUSIC, SONG)
        until("song plays") { plays(SONG) }
        press(KeyEvent.KEYCODE_MEDIA_PAUSE)
        until("pause", 8) { app.watch.playing.value?.playing == false }
        press(KeyEvent.KEYCODE_MEDIA_PLAY)
        until("play", 8) { app.watch.playing.value?.playing == true }
        press(KeyEvent.KEYCODE_MEDIA_NEXT)
        until("next song", 15) { app.watch.playing.value.let { it != null && it.id != SONG && it.playing } }
    }

    private fun press(key: Int) {
        val audio = test.targetContext.getSystemService(AudioManager::class.java)
        for (action in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) audio.dispatchMediaKeyEvent(KeyEvent(action, key))
    }

    @Test fun rulesRefreshFromTheRealLists() = runBlocking {
        assertEquals(true, app.rules.refresh(force = true))
        assertEquals("not again the same day", null, app.rules.refresh())
        assertTrue(AdRules.read(app.rules.json())!!.size >= AdRules.BUILT_IN.size)
    }

    private companion object {
        const val LONG = "kJQP7kiw5Fk"
        const val SONG = "7BRb4x9SWKk"
    }
}
