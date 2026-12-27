package app.tubenest.tube

import org.json.JSONArray
import org.json.JSONObject

/** The same for YouTube Music, whose answers are built differently. */
object MusicParser {
    fun feed(answer: JSONObject): Feed {
        val shelves = ArrayList<Shelf>()
        var loose = ArrayList<Item>()
        var next: String? = null
        fun flush() { if (loose.isNotEmpty()) shelves += Shelf("", loose.distinctBy { it.what to it.id }); loose = ArrayList() }
        fun walk(o: Any) {
            if (o is JSONArray) return children(o).forEach(::walk)
            if (o !is JSONObject) return
            for (key in o.keys()) {
                val v = o.opt(key) ?: continue
                when (key) {
                    "musicCarouselShelfRenderer", "musicShelfRenderer", "musicPlaylistShelfRenderer", "gridRenderer", "musicCardShelfRenderer" -> {
                        next = v.find("nextContinuationData").str("continuation") ?: v.find("continuationCommand").str("token") ?: next
                        val items = (v.list("contents") + v.list("items")).mapNotNull(::entry)
                        val head = v.at("header").let { h -> h.obj("musicCarouselShelfBasicHeaderRenderer") ?: h.obj("gridHeaderRenderer") ?: h.obj("musicCardShelfHeaderBasicRenderer") }
                        if (key == "musicCardShelfRenderer") {
                            flush()
                            shelves += Shelf(head.text("title").ifEmpty { "Top result" }, listOfNotNull(card(v)) + items)
                            continue
                        }
                        if (items.isEmpty()) continue
                        flush()
                        val title = head.text("title").ifEmpty { v.text("title") }
                        val layout = when {
                            key == "gridRenderer" -> Layout.GRID
                            key == "musicCarouselShelfRenderer" && v.list("contents").firstOrNull().obj("musicResponsiveListItemRenderer") != null -> Layout.PAGES
                            key == "musicCarouselShelfRenderer" -> Layout.ROW
                            else -> Layout.LIST
                        }
                        val more = head.at("title", "runs", 0, "navigationEndpoint").page() ?: head.at("moreContentButton").find("browseEndpoint")?.let { JSONObject().put("browseEndpoint", it).page() } ?: v.at("title", "runs", 0, "navigationEndpoint").page()
                        shelves += Shelf(title, items, layout, more)
                    }
                    "header", "background", "chipCloudRenderer" -> {}
                    "continuations" -> next = v.find("nextContinuationData").str("continuation") ?: next
                    "continuationItemRenderer" -> next = v.find("continuationCommand").str("token") ?: next
                    "musicResponsiveListItemRenderer", "musicTwoRowItemRenderer" -> entry(o)?.let { loose += it }
                    else -> walk(v)
                }
            }
        }
        listOf("contents", "continuationContents", "onResponseReceivedActions").forEach { k -> answer.at(k)?.let(::walk) }
        flush()
        return Feed(shelves, next, chips(answer), header(answer))
    }

    private fun chips(answer: JSONObject) = answer.find("chipCloudRenderer").list("chips").mapNotNull { it.obj("chipCloudChipRenderer") }.filter { it.text("text").isNotEmpty() }.map {
        Chip(it.text("text"), it.str("navigationEndpoint", "browseEndpoint", "params") ?: it.str("navigationEndpoint", "searchEndpoint", "params"), it.at("isSelected") == true)
    }

    private fun entry(o: Any): Item? = o.obj("musicResponsiveListItemRenderer")?.let(::row) ?: o.obj("musicTwoRowItemRenderer")?.let(::tile) ?: o.obj("musicNavigationButtonRenderer")?.let { b ->
        val to = b.at("clickCommand").page() ?: return null
        Item(What.GENRE, to.page, b.text("buttonText"), params = to.params, color = (b.at("solid", "leftStripeColor") as? Number)?.toLong())
    }

    private fun kind(type: String?) = when {
        type == null -> null
        "ALBUM" in type -> What.ALBUM
        "ARTIST" in type || "USER_CHANNEL" in type -> What.ARTIST
        "PLAYLIST" in type || "PODCAST_SHOW" in type -> What.PLAYLIST
        else -> null
    }

    private val Any?.type get() = str("browseEndpoint", "browseEndpointContextSupportedConfigs", "browseEndpointContextMusicConfig", "pageType")

    private fun row(r: Any): Item? {
        val columns = r.list("flexColumns").map { it.at("musicResponsiveListItemFlexColumnRenderer", "text") }
        val title = columns.firstOrNull().text().ifEmpty { return null }
        val image = r.picture("thumbnail", "musicThumbnailRenderer", "thumbnail")
        val runs = columns.drop(1).flatMap { it.list("runs") }
        val watch = r.obj("navigationEndpoint", "watchEndpoint") ?: columns.firstOrNull().obj("runs", 0, "navigationEndpoint", "watchEndpoint") ?: r.at("overlay").find("watchEndpoint")
        val video = r.str("playlistItemData", "videoId") ?: watch.str("videoId")
        val to = r.at("navigationEndpoint")
        val rest = columns.drop(1).map { it.text() }.filter { it.isNotEmpty() }
        if (video == null) {
            val page = to.page() ?: return null
            return Item(kind(to.type) ?: return null, page.page.removePrefix("VL"), title, info = rest.joinToString(" • "), image = image, params = page.params)
        }
        val parts = rest.flatMap { it.split(" • ") }
        val length = r.list("fixedColumns").firstOrNull().text("musicResponsiveListItemFixedColumnRenderer", "text").ifEmpty { parts.firstOrNull(TIME::matches).orEmpty() }
        val artist = runs.firstOrNull { it.at("navigationEndpoint").type?.contains("ARTIST") == true }
        val shown = parts.filter { !TIME.matches(it) && it != "Song" && it != "Video" }
        return Item(What.SONG, video, title, shown.firstOrNull().orEmpty(), artist.at("navigationEndpoint").page()?.page, image, info = shown.drop(1).joinToString(" • "), length = length, list = watch.str("playlistId"))
    }

    private fun tile(r: Any): Item? {
        val title = r.text("title").ifEmpty { return null }
        val image = r.picture("thumbnailRenderer", "musicThumbnailRenderer", "thumbnail")
        val sub = r.text("subtitle")
        val to = r.at("navigationEndpoint")
        to.obj("watchEndpoint")?.let { w -> return Item(What.SONG, w.str("videoId") ?: return null, title, sub, image = image, list = w.str("playlistId")) }
        val page = to.page() ?: return null
        val play = r.at("thumbnailOverlay").let { it.find("watchPlaylistEndpoint").str("playlistId") ?: it.find("watchEndpoint").str("playlistId") }
        return Item(kind(to.type) ?: return null, page.page.removePrefix("VL"), title, sub, image = image, list = play, params = page.params)
    }

    /** The big first result of a search. */
    private fun card(v: Any): Item? {
        val title = v.text("title").ifEmpty { return null }
        val image = v.picture("thumbnail", "musicThumbnailRenderer", "thumbnail")
        val to = v.at("title", "runs", 0, "navigationEndpoint")
        val sub = v.text("subtitle").split(" • ")
        val id = to.str("watchEndpoint", "videoId")
        if (id != null) return Item(What.SONG, id, title, sub.getOrElse(1) { "" }, image = image, length = sub.lastOrNull(TIME::matches).orEmpty())
        return Item(kind(to.type) ?: return null, to.page()!!.page.removePrefix("VL"), title, image = image, info = sub.joinToString(" • "), params = to.page()!!.params)
    }

    private fun header(answer: JSONObject): Header? {
        val big = answer.obj("header", "musicImmersiveHeaderRenderer") ?: answer.obj("header", "musicVisualHeaderRenderer")
        if (big != null) return Header(
            big.text("title"), big.picture("thumbnail", "musicThumbnailRenderer", "thumbnail") ?: big.picture("foregroundThumbnail", "musicThumbnailRenderer", "thumbnail"), byId = big.at("subscriptionButton").find("channelId") as? String,
            info = big.text("monthlyListenerCount").ifEmpty { big.at("subscriptionButton").text("subscribeButtonRenderer", "longSubscriberCountText") }, about = big.text("description"), list = big.at("startRadioButton").find("watchEndpoint").str("playlistId"),
        )
        val h = answer.find("musicResponsiveHeaderRenderer") ?: answer.obj("header", "musicHeaderRenderer") ?: answer.find("musicDetailHeaderRenderer") ?: return null
        val play = h.at("buttons").find("musicPlayButtonRenderer")
        return Header(
            h.text("title"), h.picture("thumbnail", "musicThumbnailRenderer", "thumbnail"), by = h.text("straplineTextOne"), byId = h.at("straplineTextOne", "runs", 0, "navigationEndpoint").page()?.page,
            info = listOf(h.text("subtitle"), h.text("secondSubtitle")).filter { it.isNotEmpty() }.joinToString("\n"), about = h.text("description", "musicDescriptionShelfRenderer", "description"),
            list = play.find("watchPlaylistEndpoint").str("playlistId") ?: play.find("watchEndpoint").str("playlistId"),
        )
    }

    /** What plays after a song. */
    fun song(answer: JSONObject): SongAbout {
        val panel = answer.find("playlistPanelRenderer") ?: answer.find("playlistPanelContinuation")
        val queue = panel.list("contents").mapNotNull { it.obj("playlistPanelVideoRenderer") ?: it.at("playlistPanelVideoWrapperRenderer", "primaryRenderer").obj("playlistPanelVideoRenderer") }.mapNotNull { v ->
            Item(What.SONG, v.str("videoId") ?: return@mapNotNull null, v.text("title"), v.text("shortBylineText"), v.at("longBylineText", "runs", 0, "navigationEndpoint").page()?.page, v.picture("thumbnail"), length = v.text("lengthText"), list = v.str("navigationEndpoint", "watchEndpoint", "playlistId"))
        }
        val tabs = answer.find("watchNextTabbedResultsRenderer").list("tabs").mapNotNull { it.obj("tabRenderer") }
        fun tab(name: String) = tabs.firstOrNull { it.at("unselectable") != true && it.at("endpoint").type?.contains(name) == true }.at("endpoint").page()?.page
        val tunes = answer.find("subHeaderChipCloud").let { it.obj("chipCloudRenderer") ?: it }.list("chips").mapNotNull { it.obj("chipCloudChipRenderer") }.mapNotNull { c ->
            val to = c.at("navigationEndpoint").find("watchEndpoint")
            Tune(c.text("text").ifEmpty { return@mapNotNull null }, to.str("playlistId") ?: return@mapNotNull null, to.str("params"))
        }
        return SongAbout(queue, tab("LYRICS"), tab("RELATED"), panel.find("nextRadioContinuationData").str("continuation") ?: panel.find("nextContinuationData").str("continuation"), tunes)
    }

    /** The text and where it comes from; null when a song has none. */
    fun lyrics(answer: JSONObject): Pair<String, String>? = answer.find("musicDescriptionShelfRenderer")?.let { it.text("description") to it.text("footer") }?.takeIf { it.first.isNotEmpty() }

    /** Suggested searches first, then songs and artists that fit. */
    fun suggestions(answer: JSONObject): Pair<List<String>, List<Item>> {
        val all = answer.list("contents").flatMap { it.list("searchSuggestionsSectionRenderer", "contents") }
        return all.mapNotNull { it.obj("searchSuggestionRenderer")?.text("suggestion") } to all.mapNotNull(::entry)
    }

    private val TIME = Regex("""(\d+:)?\d{1,2}:\d{2}""")
}
