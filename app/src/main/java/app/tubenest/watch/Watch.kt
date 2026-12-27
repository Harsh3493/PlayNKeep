package app.tubenest.watch

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.MutableContextWrapper
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.webkit.ScriptHandler
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import app.tubenest.BuildConfig
import app.tubenest.core.Playing
import app.tubenest.core.Site
import app.tubenest.core.WatchLinks
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException

/**
 * YouTube's and YouTube Music's own sites as an engine: they answer questions ([ask]) and play ([load]), but only their
 * picture is ever seen. It lives as long as the app does, so what plays goes on while other pages, or other apps, are in front.
 * Main thread only.
 */
class Watch(private val app: Context, private val rules: RuleStore) {
    /** One site's browser, and what the screen around it has to know. */
    class Page(val site: Site, val web: WebView) {
        var failed by mutableStateOf(false)
        /** It wants something from the person first, like Google's sign-in or consent, so it has to be shown as it is. */
        var atDoor by mutableStateOf(false)
        /** Its scripts run. Until then, what it is told waits in [waiting]. */
        internal var ready = false
        internal val waiting = ArrayList<String>()
        /** What plays, as asked for by [load]. */
        internal var loaded: String? = null
        internal var loadedAt = 0L
        /** Stopped halfway, by the person or by another app's sound. */
        internal var paused = false
        internal val scripts = ArrayList<ScriptHandler>()
        /** The ad rules it was given, and whether there are newer ones by now. */
        internal var rules = ""
        internal var stale = false
        internal var playing: Playing? = null
        /** Kept going until then. Between two videos nothing plays for a moment, and a page that is put to sleep never starts the next. */
        internal var awakeUntil = 0L
        /** Not 0 while it says that nothing plays, but may only be between two videos. */
        internal var gone = 0
        internal val awake get() = playing?.playing == true || SystemClock.elapsedRealtime() < awakeUntil
    }

    enum class Trouble { NO_WEBVIEW, OLD_WEBVIEW }

    /** The site in front, or null while the app's own pages are. */
    var open by mutableStateOf<Site?>(null)
        private set
    var pages by mutableStateOf(emptyMap<Site, Page>())
        private set
    var trouble by mutableStateOf<Trouble?>(null)
        private set

    /** Moves by so many places in the list of what plays. Set by whoever has that list. */
    var skip: (Int) -> Unit = {}
    /** A video or song played to its end. */
    var onEnded: (Playing) -> Unit = {}
    /** A page ended because the phone ran out of memory. */
    var onGone: (Site) -> Unit = {}
    /** Something can't be played. */
    var onError: (Playing) -> Unit = {}
    /** What played on a site was stopped, from wherever; null for both sites. */
    var onStop: (Site?) -> Unit = {}
    /** A site is opened, or goes on from a notification, so what it played last counts now. */
    var onTurn: (Site) -> Unit = {}
    /** What was paused in pages that have ended since. */
    private val parked = HashMap<Site, Playing>()

    private class Question(val page: Page, val call: String, val answer: CompletableDeferred<JSONObject>)
    private val asked = HashMap<Int, Question>()
    private var questions = 0

    private val now = MutableStateFlow<Playing?>(null)
    val playing: StateFlow<Playing?> = now

    /** Whether a page has to be kept going although it may not be seen. */
    val awake get() = pages.values.any { it.awake }

    private var box: WatchBox? = null
    private var gaps = 0
    private val later = Handler(Looper.getMainLooper())

    /** Starts a site's page before it is needed, because that takes a few seconds. */
    fun warm(site: Site) { if (site !in pages && trouble == null) create(site) }

    fun show(site: Site) {
        if (site !in pages) create(site)
        onTurn(site)
        open = site
        arrange()
    }

    /** Back to the app's own pages. What plays goes on. */
    fun close() {
        open = null
        arrange()
    }

    fun retry(page: Page) { page.failed = false; page.atDoor = false; page.ready = false; page.web.loadUrl(page.site.engine) }

    /** Sends a question to YouTube the way its own page does. Throws an [IOException] when there's no answer. */
    suspend fun ask(site: Site, endpoint: String, body: JSONObject): JSONObject = withContext(Dispatchers.Main.immediate) {
        val page = pages[site] ?: create(site) ?: throw IOException("no page")
        if (page.failed) retry(page)
        val id = ++questions
        val answer = CompletableDeferred<JSONObject>()
        val call = "ask($id, ${JSONObject.quote(endpoint)}, $body)"
        asked[id] = Question(page, call, answer)
        try {
            page.run(call)
            withTimeoutOrNull(ANSWER_MS) { answer.await() } ?: throw IOException("no answer to $endpoint")
        } finally { asked.remove(id); page.waiting.remove(call) }
    }

    /** Plays a video or song, in place of what the page played before. */
    fun load(site: Site, id: String, atMs: Long = 0) {
        val page = pages[site] ?: create(site) ?: return
        if (page.failed) retry(page) else if (page.stale) renew(page)
        parked.remove(site)
        pages.values.forEach { if (it !== page && it.loaded != null) { it.run("hold()") } }
        page.loaded = id
        page.loadedAt = SystemClock.elapsedRealtime()
        page.waiting.removeAll { it.startsWith("load(") }
        front = site
        page.wakeAnd("load(${JSONObject.quote(id)}, ${atMs / 1000.0})")
    }

    /** One of [Playing.levels], or "auto". */
    fun quality(level: String) = tell("quality(${JSONObject.quote(level)})")
    fun rate(rate: Float) = tell("rate($rate)")
    /** The language of one of [Playing.captions], or null for none. */
    fun captions(language: String?) = tell("captions(${language?.let(JSONObject::quote)})")
    fun fill(on: Boolean) = tell("fill($on)")
    private fun tell(call: String) { pages[front]?.run(call) }

    /** Whose picture is on top. */
    private var front: Site? = null

    fun play() {
        now.value?.let { if (it.site != front) onTurn(it.site) }
        if (!revive()) (now.value?.page ?: pages[front]).wakeAnd("play()")
    }
    /** To what [site] played last, which waits for Play. The other one stops, also when it is still loading. */
    fun turn(site: Site) {
        pages.values.forEach { if (it.site != site && it.loaded != null) it.run("hold()") }
        front = site
        settle()
        arrange()
    }
    /** Goes on with what was lost with its page, if anything was. */
    fun revive(): Boolean { val p = parked[front] ?: return false; load(p.site, p.id, p.positionMs); return true }
    fun pause() { now.value?.page?.run("pause()") }
    /** Pauses, and keeps what is still loading from starting, until [release] or until something is asked for again. */
    fun hold() = tell("hold()")
    fun release() = tell("release()")
    fun toggle() { if (now.value?.playing == true) pause() else play() }
    fun next() = skip(1)
    fun previous() = skip(-1)
    fun seek(ms: Long) { parked[front]?.let { parked[it.site] = it.copy(positionMs = ms); settle() }; now.value?.page?.run("seek(${ms / 1000.0})") }
    /** What plays now. What the other site played last stays. */
    fun stop() = stop(now.value?.site ?: front)
    /** Null for both sites. */
    fun stop(site: Site?) {
        pages.values.forEach { if (site == null || it.site == site) { it.run("stop()"); it.playing = null; it.awakeUntil = 0; it.loaded = null } }
        if (site == null) parked.clear() else parked.remove(site)
        settle()
        arrange()
        onStop(site)
    }

    /** New ad rules only count for a page that loads anew: now, or before the next video when something plays. */
    fun rulesChanged() {
        val new = rules.json()
        pages.values.filter { it.rules != new }.forEach { script(it); if (it.loaded == null && !it.atDoor) renew(it) else it.stale = true }
    }

    private fun renew(page: Page) {
        page.stale = false
        page.ready = false
        page.waiting += asked.values.filter { it.page === page && it.call !in page.waiting }.map { it.call }
        page.web.loadUrl(page.site.engine)
    }

    /** Forgets the account and everything else YouTube has stored here. */
    fun clear() {
        open = null
        front = null
        parked.clear()
        onStop(null)
        pages.values.forEach(::destroy)
        pages = emptyMap()
        settle()
        CookieManager.getInstance().run { removeAllCookies(null); flush() }
        WebStorage.getInstance().deleteAllData()
    }

    private fun Page?.wakeAnd(call: String) {
        if (this == null) return
        paused = false
        awakeUntil = SystemClock.elapsedRealtime() + BETWEEN_MS
        arrange()
        later.postDelayed(::arrange, BETWEEN_MS + 100)
        run(call)
    }

    private val Playing.page get() = pages[site]
    private fun Page.run(call: String) { if (ready) web.evaluateJavascript("window.__tubenest && __tubenest.$call", null) else waiting += call }

    @SuppressLint("SetJavaScriptEnabled")
    private fun create(site: Site): Page? {
        val web = try { WebView(MutableContextWrapper(box?.context ?: app)) } catch (e: RuntimeException) {
            Log.w(TAG, "no WebView", e)
            trouble = Trouble.NO_WEBVIEW
            return null
        }
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT) || !WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            web.destroy()
            trouble = Trouble.OLD_WEBVIEW
            return null
        }
        trouble = null
        web.layoutParams = FrameLayout.LayoutParams(-1, -1)
        web.isVerticalScrollBarEnabled = false
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            allowFileAccess = false
            allowContentAccess = false
        }
        if (BuildConfig.BUILD_TYPE == "trial") WebView.setWebContentsDebuggingEnabled(true)
        val page = Page(site, web)
        web.webViewClient = Client(page)
        web.webChromeClient = Chrome()
        WebViewCompat.addWebMessageListener(web, "tubenest", WatchLinks.ORIGINS) { _, message, _, mainFrame, _ -> if (mainFrame) heard(page, message.data) }
        script(page)
        pages = pages + (site to page)
        box?.addView(web)
        web.loadUrl(site.engine)
        return page
    }

    private fun script(page: Page) {
        page.scripts.forEach { it.remove() }
        page.scripts.clear()
        page.rules = rules.json()
        fun asset(name: String) = app.assets.open("watch/$name").bufferedReader().readText()
        // Each part in a function of its own, so that they can't disturb the page or each other.
        val clean = "(() => { const RULES = ${page.rules};\n${asset("clean.js")}\n})();"
        val bridge = "if (window === top) (() => {\n${asset("bridge.js")}\n})();"
        listOf(clean, bridge).forEach { page.scripts += WebViewCompat.addDocumentStartJavaScript(page.web, it, WatchLinks.ORIGINS) }
    }

    private fun heard(page: Page, json: String?) {
        if (pages[page.site] !== page) return
        val o = try { JSONObject(json ?: return) } catch (e: JSONException) { return }
        when {
            o.has("ready") -> {
                page.ready = true
                // A page that started anew has to be told again.
                if (page.waiting.none { it.startsWith("load(") }) page.loaded?.let { page.run("load(${JSONObject.quote(it)}, ${(page.playing?.positionMs ?: 0) / 1000.0})") }
                page.waiting.toList().also { page.waiting.clear() }.forEach { page.run(it) }
                return
            }
            o.has("ask") -> {
                val to = asked[o.optInt("ask")]?.answer ?: return
                o.optJSONObject("answer")?.let(to::complete) ?: to.completeExceptionally(IOException(o.optString("error")))
                return
            }
        }
        val p = Playing.parse(page.site, o)
        // One at a time.
        if (p?.playing == true && page.playing?.playing != true) pages.values.forEach { if (it !== page && it.playing?.playing == true) it.run("pause()") }
        val before = page.playing
        if (before?.playing == true && p?.playing != true) {
            page.awakeUntil = SystemClock.elapsedRealtime() + BETWEEN_MS
            later.postDelayed(::arrange, BETWEEN_MS + 100)
        }
        page.playing = p
        if (p != null) page.paused = !p.playing && !p.ended && !p.waiting
        if (page.loadedAt > 0 && p?.playing == true && !p.waiting) { Log.i(TAG, "${page.site} plays after ${SystemClock.elapsedRealtime() - page.loadedAt} ms"); page.loadedAt = 0 }
        if (p != null && p.ended && before?.ended != true && p.id == page.loaded) onEnded(p)
        if (p != null && p.error.isNotEmpty() && p.id == page.loaded && (before?.id != p.id || before.error.isEmpty())) onError(p)
        if (p == null && before != null && page.awake) {
            // Most likely the next video is loading. The controls stay meanwhile, and with them Android's permission to go on in the background.
            page.playing = before.copy(playing = false)
            page.gone = ++gaps
            val gap = gaps
            later.postDelayed({ if (page.gone == gap) { page.gone = 0; page.playing = null; page.awakeUntil = 0; settle(); arrange() } }, if (open == page.site) 3_000 else BETWEEN_MS)
        } else if (p != null) page.gone = 0
        settle()
    }

    /** The site that was used last comes first, then what plays, then what was playing last. */
    private fun settle() {
        val all = pages.values.mapNotNull { it.playing }
        val p = pages[front]?.playing ?: parked[front] ?: all.firstOrNull { it.playing } ?: all.firstOrNull { it.site == now.value?.site } ?: all.firstOrNull()
        val changed = p?.site != now.value?.site || p?.playing != now.value?.playing
        now.value = p
        if (changed) {
            arrange()
            if (p?.playing == true) runCatching { WatchService.start(app) }.onFailure { Log.w(TAG, "no controls", it) }
        }
    }

    /**
     * The one that plays is on top. One that only plays stays "visible" under it: moved off the screen or hidden, YouTube's player
     * notices, throws away what it has loaded and stalls for 15-20 seconds.
     */
    private fun arrange() {
        pages.values.forEach { p ->
            p.web.visibility = if (p.site == open || p.awake) View.VISIBLE else View.GONE
            // Screen readers and the keyboard only reach what is really shown.
            p.web.importantForAccessibility = if (p.site == open && p.atDoor) View.IMPORTANT_FOR_ACCESSIBILITY_AUTO else View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            if (p.site != open || !p.atDoor) p.web.clearFocus()
        }
        val door = pages[open]?.takeIf { it.atDoor }
        (door ?: pages[front])?.web?.bringToFront()
        box?.sync()
        box?.descendantFocusability = if (door == null) ViewGroup.FOCUS_BLOCK_DESCENDANTS else ViewGroup.FOCUS_AFTER_DESCENDANTS
    }

    /** The view that holds the pages on this activity's screen. */
    fun attach(context: Context): WatchBox {
        val new = WatchBox(context) { awake }
        pages.values.forEach { p ->
            (p.web.parent as? ViewGroup)?.removeView(p.web)
            (p.web.context as MutableContextWrapper).baseContext = context
            new.addView(p.web)
        }
        box = new
        arrange()
        return new
    }

    fun detach(old: WatchBox) {
        if (box !== old) return
        old.removeAllViews()
        pages.values.forEach { (it.web.context as MutableContextWrapper).baseContext = app }
        box = null
    }

    private fun destroy(page: Page) {
        (page.web.parent as? ViewGroup)?.removeView(page.web)
        page.web.destroy()
    }

    private inner class Client(private val page: Page) : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            if (!request.isForMainFrame) return false
            return when (WatchLinks.where(request.url.toString())) {
                WatchLinks.Where.INSIDE -> false
                WatchLinks.Where.OUTSIDE -> { if (request.hasGesture()) outside(request.url); true }
                WatchLinks.Where.IGNORE -> true
            }
        }

        private fun outside(url: Uri) {
            runCatching { app.startActivity(Intent(Intent.ACTION_VIEW, url).addCategory(Intent.CATEGORY_BROWSABLE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }

        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
            val host = request.url.host ?: return null
            val ad = !request.isForMainFrame && (AD_SERVERS.any { host == it || host.endsWith(".$it") } || host.endsWith("youtube.com") && request.url.path?.startsWith("/pagead/") == true)
            return if (ad) WebResourceResponse("text/plain", "utf-8", 204, "No Content", emptyMap(), ByteArray(0).inputStream()) else null
        }

        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
            page.failed = false
            page.atDoor = url != null && WatchLinks.ORIGINS.none { url.startsWith("$it/") }
            if (page.atDoor) page.ready = false
            arrange()
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (request.isForMainFrame) page.failed = true
        }

        /** Without this, a page that runs out of memory would take the app and its downloads with it. */
        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            Log.w(TAG, "${page.site} ended, crashed=${detail.didCrash()}")
            if (pages[page.site] !== page) return true
            pages = pages - page.site
            destroy(page)
            val played = page.loaded != null && !page.paused
            if (page.loaded != null) page.playing?.let { parked[page.site] = it.copy(playing = false, waiting = false) }
            settle()
            if (open == page.site) show(page.site)
            // What was paused waits for the person.
            if (played) onGone(page.site)
            return true
        }
    }

    private class Chrome : WebChromeClient() {
        /** Without this, videos show a grey play button before they start. */
        override fun getDefaultVideoPoster(): Bitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
    }

    private companion object {
        const val TAG = "Watch"
        const val BETWEEN_MS = 25_000L
        const val ANSWER_MS = 15_000L
        val AD_SERVERS = listOf("doubleclick.net", "googlesyndication.com", "googleadservices.com")
    }
}

/** A video stops as soon as its window is hidden, by the lock screen or another app. While something [plays], the pages aren't told. */
@SuppressLint("ViewConstructor")
class WatchBox(context: Context, private val plays: () -> Boolean) : FrameLayout(context) {
    private var real = VISIBLE
    private var told = VISIBLE

    override fun dispatchWindowVisibilityChanged(visibility: Int) {
        real = visibility
        told = if (plays()) VISIBLE else visibility
        super.dispatchWindowVisibilityChanged(told)
    }

    /** After something started or stopped while the window was hidden. */
    fun sync() {
        val tell = if (plays()) VISIBLE else real
        if (tell != told) { told = tell; super.dispatchWindowVisibilityChanged(tell) }
    }
}
