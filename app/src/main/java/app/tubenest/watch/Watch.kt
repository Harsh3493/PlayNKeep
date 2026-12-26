package app.tubenest.watch

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.MutableContextWrapper
import android.graphics.Bitmap
import android.net.Uri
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.webkit.ScriptHandler
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import app.tubenest.core.Playing
import app.tubenest.core.Site
import app.tubenest.core.WatchLinks
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * YouTube's and YouTube Music's own sites, shown inside the app. It lives as long as the app does, so what plays goes on
 * while other pages, or other apps, are in front. Main thread only.
 */
class Watch(private val app: Context, private val rules: RuleStore) {
    /** One site's browser, and what the screen around it has to know. */
    class Page(val site: Site, val web: WebView) {
        var progress by mutableIntStateOf(0)
        var failed by mutableStateOf(false)
        var canGoBack by mutableStateOf(false)
        internal val scripts = ArrayList<ScriptHandler>()
        internal var playing: Playing? = null
    }

    enum class Trouble { NO_WEBVIEW, OLD_WEBVIEW }

    /** The site in front, or null while the app's own pages are. */
    var open by mutableStateOf<Site?>(null)
        private set
    var pages by mutableStateOf(emptyMap<Site, Page>())
        private set
    var trouble by mutableStateOf<Trouble?>(null)
        private set
    /** A video that asked for the whole screen. */
    var fullScreen by mutableStateOf<View?>(null)
        private set
    private var leaveFullScreen: WebChromeClient.CustomViewCallback? = null

    private val now = MutableStateFlow<Playing?>(null)
    val playing: StateFlow<Playing?> = now

    private var box: WatchBox? = null

    var hideShorts = true
        set(value) {
            if (field == value) return
            field = value
            pages.values.forEach { script(it); it.run("shorts($value)") }
        }

    fun show(site: Site) {
        if (site !in pages) create(site)
        open = site
        arrange()
    }

    /** Back to the app's own pages. What plays goes on. */
    fun close() {
        endFullScreen()
        open = null
        arrange()
    }

    /** False when there was nothing to go back to inside the site. */
    fun back(): Boolean {
        if (fullScreen != null) { endFullScreen(); return true }
        val page = pages[open] ?: return false
        if (!page.web.canGoBack()) return false
        page.web.goBack()
        return true
    }

    fun retry(page: Page) { page.failed = false; page.web.loadUrl(page.web.url ?: page.site.home) }

    fun play() { now.value?.let { box?.wake(); it.page?.run("play()") } }
    fun pause() { now.value?.page?.run("pause()") }
    fun toggle() { if (now.value?.playing == true) pause() else play() }
    fun next() { now.value?.page?.run("next()") }
    fun previous() { now.value?.page?.run("previous()") }
    fun seek(ms: Long) { now.value?.page?.run("seek(${ms / 1000.0})") }
    fun stop() {
        pages.values.forEach { it.run("stop()"); it.playing = null }
        settle()
    }

    /** New ad rules count from the next page that loads. */
    fun rulesChanged() = pages.values.forEach(::script)

    /** Forgets the account and everything else YouTube has stored here. */
    fun clear() {
        endFullScreen()
        open = null
        pages.values.forEach(::destroy)
        pages = emptyMap()
        settle()
        CookieManager.getInstance().run { removeAllCookies(null); flush() }
        WebStorage.getInstance().deleteAllData()
    }

    private val Playing.page get() = pages[site]
    private fun Page.run(call: String) = web.evaluateJavascript("window.__tubenest && __tubenest.$call", null)

    @SuppressLint("SetJavaScriptEnabled")
    private fun create(site: Site) {
        val web = try { WebView(MutableContextWrapper(box?.context ?: app)) } catch (e: RuntimeException) {
            Log.w(TAG, "no WebView", e)
            trouble = Trouble.NO_WEBVIEW
            return
        }
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT) || !WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            web.destroy()
            trouble = Trouble.OLD_WEBVIEW
            return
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
        val page = Page(site, web)
        web.webViewClient = Client(page)
        web.webChromeClient = Chrome(page)
        WebViewCompat.addWebMessageListener(web, "tubenest", WatchLinks.ORIGINS) { _, message, _, mainFrame, _ -> if (mainFrame) heard(page, message.data) }
        script(page)
        pages = pages + (site to page)
        box?.addView(web)
        web.loadUrl(site.home)
    }

    private fun script(page: Page) {
        page.scripts.forEach { it.remove() }
        page.scripts.clear()
        fun asset(name: String) = app.assets.open("watch/$name").bufferedReader().readText()
        // Each part in a function of its own, so that they can't disturb the page or each other.
        val clean = "(() => { const RULES = ${rules.json()}; const HIDE_SHORTS = $hideShorts;\n${asset("clean.js")}\n})();"
        val bridge = "if (window === top) (() => {\n${asset("bridge.js")}\n})();"
        listOf(clean, bridge).forEach { page.scripts += WebViewCompat.addDocumentStartJavaScript(page.web, it, WatchLinks.ORIGINS) }
    }

    private fun heard(page: Page, json: String?) {
        if (pages[page.site] !== page) return
        val p = Playing.parse(page.site, json)
        // One at a time.
        if (p?.playing == true && page.playing?.playing != true) pages.values.forEach { if (it !== page && it.playing?.playing == true) it.run("pause()") }
        page.playing = p
        settle()
    }

    /** What plays comes first, then what was playing last. */
    private fun settle() {
        val all = pages.values.mapNotNull { it.playing }
        val p = all.firstOrNull { it.playing } ?: all.firstOrNull { it.site == now.value?.site } ?: all.firstOrNull()
        val changed = p?.site != now.value?.site || p?.playing != now.value?.playing
        now.value = p
        if (changed) {
            arrange()
            if (p?.playing == true) runCatching { app.startService(Intent(app, WatchService::class.java)) }.onFailure { Log.w(TAG, "no controls", it) }
        }
    }

    /**
     * The page in front is on top. One that only plays stays "visible" under it: moved off the screen or hidden, YouTube's player
     * notices, throws away what it has loaded and stalls for 15-20 seconds.
     */
    private fun arrange() {
        pages.values.forEach { p -> p.web.visibility = if (p.site == open || p.playing?.playing == true) View.VISIBLE else View.GONE }
        pages[open]?.web?.bringToFront()
        box?.importantForAccessibility = if (open == null) View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS else View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        box?.descendantFocusability = if (open == null) ViewGroup.FOCUS_BLOCK_DESCENDANTS else ViewGroup.FOCUS_AFTER_DESCENDANTS
        if (open == null) pages.values.forEach { it.web.clearFocus() }
    }

    /** The view that holds the pages on this activity's screen. */
    fun attach(context: Context): WatchBox {
        val new = WatchBox(context) { now.value?.playing == true }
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
        endFullScreen()
        old.removeAllViews()
        pages.values.forEach { (it.web.context as MutableContextWrapper).baseContext = app }
        box = null
    }

    private fun endFullScreen() {
        fullScreen = null
        leaveFullScreen?.onCustomViewHidden()
        leaveFullScreen = null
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

        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) { page.failed = false }

        override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) { page.canGoBack = view.canGoBack() }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (request.isForMainFrame) page.failed = true
        }

        /** Without this, a page that runs out of memory would take the app and its downloads with it. */
        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            Log.w(TAG, "${page.site} ended, crashed=${detail.didCrash()}")
            if (pages[page.site] !== page) return true
            endFullScreen()
            pages = pages - page.site
            destroy(page)
            settle()
            if (open == page.site) show(page.site)
            return true
        }
    }

    private inner class Chrome(private val page: Page) : WebChromeClient() {
        override fun onProgressChanged(view: WebView, newProgress: Int) { page.progress = newProgress }

        /** Without this, videos show a grey play button before they start. */
        override fun getDefaultVideoPoster(): Bitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)

        override fun onShowCustomView(view: View, callback: CustomViewCallback) {
            endFullScreen()
            leaveFullScreen = callback
            fullScreen = view
        }

        override fun onHideCustomView() { fullScreen = null; leaveFullScreen = null }
    }

    private companion object {
        const val TAG = "Watch"
        val AD_SERVERS = listOf("doubleclick.net", "googlesyndication.com", "googleadservices.com")
    }
}

/** A video stops as soon as its window is hidden, by the lock screen or another app. While something [plays], the pages aren't told. */
@SuppressLint("ViewConstructor")
class WatchBox(context: Context, private val plays: () -> Boolean) : FrameLayout(context) {
    private var told = VISIBLE

    override fun dispatchWindowVisibilityChanged(visibility: Int) {
        told = if (plays()) VISIBLE else visibility
        super.dispatchWindowVisibilityChanged(told)
    }

    /** Before playing on from the lock screen, after a pause there. */
    fun wake() {
        if (told != VISIBLE) { told = VISIBLE; super.dispatchWindowVisibilityChanged(VISIBLE) }
    }
}
