package app.tubenest.tube

import org.json.JSONArray
import org.json.JSONObject

/** Turns YouTube's answers into lists. Whatever it doesn't know is left out, never an error: YouTube changes often. */
object TubeParser {
    fun feed(answer: JSONObject): Feed {
        // Further parts of a list also have "contents", with nothing in them.
        val parts = listOf("contents", "onResponseReceivedActions", "onResponseReceivedCommands", "onResponseReceivedEndpoints").mapNotNull { answer.at(it) }
        val out = Collector()
        parts.forEach(out::walk)
        return Feed(out.shelves(), out.next, chips(answer), header(answer))
    }

    /** Runs through an answer in its order: titled shelves stay together, everything between them becomes a plain list. */
    private class Collector {
        private val done = ArrayList<Shelf>()
        private var loose = ArrayList<Item>()
        var next: String? = null

        fun shelves(): List<Shelf> { flush(); return done }
        private fun flush() { if (loose.isNotEmpty()) done += Shelf("", loose.distinctBy { it.what to it.id }); loose = ArrayList() }

        fun walk(o: Any) {
            if (o is JSONArray) return children(o).forEach(::walk)
            if (o !is JSONObject) return
            for (key in o.keys()) {
                val v = o.opt(key) ?: continue
                when (key) {
                    "shelfRenderer", "gridShelfViewModel", "reelShelfRenderer", "richShelfRenderer" -> {
                        val inside = Collector().also { it.walk(v.at("content") ?: v.at("contents") ?: v.at("items") ?: continue) }
                        val items = inside.shelves().flatMap { it.items }
                        if (items.isEmpty()) continue
                        flush()
                        val title = v.text("title").ifEmpty { v.text("header", "gridShelfHeaderViewModel", "title") }.ifEmpty { if (items.all { it.what == What.SHORT }) "Shorts" else "" }
                        done += Shelf(title, items, if (items.all { it.what == What.SHORT }) Layout.ROW else Layout.LIST, v.at("endpoint").page() ?: v.at("title", "runs", 0, "navigationEndpoint").page())
                    }
                    "continuationItemRenderer", "continuationItemViewModel" -> next = v.find("continuationCommand").str("token") ?: v.find("token") as? String ?: next
                    // Not lists of videos: the channel's introduction, comments, ads.
                    "header", "engagementPanelSectionListRenderer", "universalWatchCardRenderer", "adSlotRenderer", "horizontalCardListRenderer", "searchSubMenuRenderer" -> {}
                    // Tabs that aren't open only hold an address.
                    "tabRenderer" -> if (v.at("selected") == true) walk(v)
                    else -> item(key, v)?.let { loose += it } ?: walk(v)
                }
            }
        }
    }

    fun item(key: String, r: Any): Item? = when (key) {
        "videoWithContextRenderer", "compactVideoRenderer", "videoRenderer", "gridVideoRenderer", "playlistVideoRenderer", "channelFeaturedVideoRenderer", "playlistPanelVideoRenderer" -> video(r)
        "compactPlaylistRenderer", "playlistRenderer", "gridPlaylistRenderer", "compactRadioRenderer", "radioRenderer" -> playlist(r)
        "compactChannelRenderer", "channelRenderer" -> r.str("channelId")?.let { id ->
            // The two texts are swapped: the handle comes as the number of subscribers.
            Item(What.CHANNEL, id, r.text("title").ifEmpty { r.text("displayName") }, r.text("subscriberCountText"), id, r.picture("thumbnail"), info = r.text("videoCountText"))
        }
        "lockupViewModel" -> lockup(r)
        "shortsLockupViewModel" -> r.find("reelWatchEndpoint").let { w ->
            val id = w.str("videoId") ?: return null
            Item(What.SHORT, id, r.text("overlayMetadata", "primaryText"), image = w.picture("thumbnail") ?: "https://i.ytimg.com/vi/$id/frame0.jpg", info = r.text("overlayMetadata", "secondaryText"))
        }
        "reelItemRenderer" -> r.str("videoId")?.let { Item(What.SHORT, it, r.text("headline"), image = r.picture("thumbnail"), info = r.text("viewCountText")) }
        else -> null
    }

    private fun video(r: Any): Item? {
        val id = r.str("videoId") ?: return null
        val title = r.text("headline").ifEmpty { r.text("title") }.ifEmpty { return null }
        val by = listOf("shortBylineText", "longBylineText", "ownerText").firstNotNullOfOrNull { k -> r.obj(k)?.takeIf { it.text().isNotEmpty() } }
        val views = r.text("shortViewCountText").ifEmpty { r.text("viewCountText") }
        val time = r.list("thumbnailOverlays").firstNotNullOfOrNull { it.obj("thumbnailOverlayTimeStatusRenderer") }
        val live = time.str("style") == "LIVE"
        val watch = r.obj("navigationEndpoint", "watchEndpoint")
        return Item(
            What.VIDEO, id, title, by?.text().orEmpty(), by.at("runs", 0, "navigationEndpoint").page()?.page, still(id), r.picture("channelThumbnail", "channelThumbnailWithLinkRenderer", "thumbnail") ?: r.picture("channelThumbnail"),
            listOf(views, r.text("publishedTimeText")).filter { it.isNotEmpty() }.joinToString(" · "), if (live) "" else r.text("lengthText").ifEmpty { time.text("text") }, live, watch.str("playlistId"),
        )
    }

    private fun playlist(r: Any): Item? {
        val id = r.str("playlistId") ?: return null
        val by = r.obj("shortBylineText") ?: r.obj("longBylineText")
        return Item(
            What.PLAYLIST, id, r.text("title"), by.text().removeSuffix(" · Playlist"), by.at("runs", 0, "navigationEndpoint").page()?.page, r.picture("thumbnail"), info = r.text("videoCountText"),
            // A mix has no page of its own, it only plays.
            list = id.takeIf { it.startsWith("RD") }, params = r.obj("navigationEndpoint", "watchEndpoint").str("videoId"),
        )
    }

    /** YouTube's newest form, for videos, playlists and mixes alike. */
    private fun lockup(r: Any): Item? {
        val meta = r.obj("metadata", "lockupMetadataViewModel")
        val rows = meta.list("metadata", "contentMetadataViewModel", "metadataRows").map { row -> row.list("metadataParts").map { it.text("text") }.filter { it.isNotEmpty() } }.filter { it.isNotEmpty() }
        val watch = r.at("rendererContext").find("watchEndpoint") ?: r.find("watchEndpoint")
        val badge = r.at("contentImage").find("thumbnailBadgeViewModel")
        val image = r.at("contentImage").find("image").picture()
        val id = r.str("contentId") ?: watch.str("videoId") ?: image?.let { Regex("/vi/([\\w-]{11})/").find(it)?.groupValues?.get(1) } ?: return null
        val channel = (meta.at("image").find("browseEndpoint")).str("browseId")
        val title = meta.text("title").ifEmpty { return null }
        return if (r.str("contentType")?.let { "VIDEO" !in it } == true || id.length != 11) Item(What.PLAYLIST, id, title, rows.firstOrNull()?.firstOrNull().orEmpty(), channel, image, info = badge.text("text"), list = id.takeIf { it.startsWith("RD") }, params = watch.str("videoId"))
        else Item(
            What.VIDEO, id, title, rows.firstOrNull()?.firstOrNull().orEmpty(), channel, still(id), meta.at("image").find("avatarViewModel").picture("image"),
            rows.drop(1).flatten().joinToString(" · "), badge.text("text").takeIf { ':' in it }.orEmpty(), badge.str("badgeStyle")?.endsWith("LIVE") == true, watch.str("playlistId"),
        )
    }

    /** One size for all, always there, and cached under one address. */
    fun still(id: String) = "https://i.ytimg.com/vi/$id/hqdefault.jpg"

    private fun chips(answer: JSONObject): List<Chip> {
        val filters = answer.find("searchFilterGroupRenderer").list("filters").mapNotNull { f ->
            f.obj("searchFilterRenderer")?.let { Chip(it.text("label"), it.str("navigationEndpoint", "searchEndpoint", "params"), it.str("status") == "FILTER_STATUS_SELECTED") }
        }
        if (filters.isNotEmpty()) return filters
        // A channel's tabs. Its search has a page of its own elsewhere.
        return answer.list("contents", "singleColumnBrowseResultsRenderer", "tabs").mapNotNull { it.obj("tabRenderer") }.filter { it.str("title") != null && it.str("title") != "Search" }
            .map { Chip(it.text("title"), it.at("endpoint").page()?.params, it.at("selected") == true) }.takeIf { it.size > 1 }.orEmpty()
    }

    private fun header(answer: JSONObject): Header? {
        val h = answer.at("header").find("pageHeaderViewModel") ?: return null
        val rows = h.list("metadata", "contentMetadataViewModel", "metadataRows").map { it.list("metadataParts") }
        val owner = rows.flatten().firstNotNullOfOrNull { it.obj("avatarStack", "avatarStackViewModel") }
        return Header(
            h.text("title", "dynamicTextViewModel", "text"), h.at("image").find("avatarViewModel").picture("image") ?: h.at("heroImage").find("image").picture(), h.at("banner").find("image").picture(),
            owner.text("text").ifEmpty { rows.firstOrNull()?.firstOrNull().text("text") }, owner.find("browseEndpoint").str("browseId"),
            rows.drop(1).flatten().map { it.text("text") }.filter { it.isNotEmpty() }.joinToString(" · "), h.text("description", "descriptionPreviewViewModel", "description"),
            h.at("actions").find("watchEndpoint").str("playlistId"),
        )
    }

    fun about(answer: JSONObject): About {
        val meta = answer.find("videoMetadataViewModel")
        val sub = meta.find("videoSubtitleViewModel")
        val panels = answer.list("engagementPanels").mapNotNull { it.obj("engagementPanelSectionListRenderer") }
        val head = panels.firstNotNullOfOrNull { it.find("videoDescriptionHeaderRenderer") }
        val bar = answer.find("compactChannelBarViewModel")
        val who = bar.find("channelBarHeaderViewModel")
        val channel = bar.find("browseEndpoint").str("browseId") ?: head.at("channelNavigationEndpoint").page()?.page
        val name = head.text("channel").ifEmpty { sub.text("subtitle").removePrefix("@") }
        val likes = head.at("factoid").find("factoidIfLiked").find("factoidRenderer") ?: head.at("factoid").find("factoidRenderer")
        val teaser = answer.at("contents").find("commentsEntryPointTeaserViewModel")
        val commentPanel = panels.firstOrNull { it.str("panelIdentifier")?.contains("comments") == true }
        return About(
            meta.text("title").ifEmpty { head.text("title") }, sub.text("viewCount").ifEmpty { head.text("views") }, sub.text("date"), head.text("publishDate"), likes.text("value"),
            panels.firstNotNullOfOrNull { it.find("expandableVideoDescriptionBodyRenderer") }.text("attributedDescriptionBodyText"),
            channel?.let { Item(What.CHANNEL, it, name, by = sub.text("subtitle"), byId = it, image = who.find("avatarViewModel").picture("image") ?: bar.find("avatarViewModel").picture("image"), info = who.text("subtitle")) },
            commentPanel.at("header").find("contextualInfo").text().ifEmpty { answer.at("contents").find("carouselTitleViewModel").text("subtitle") },
            teaser?.let { Comment("", it.text("author", "displayName"), it.at("avatar").find("image").picture(), it.text("teaserText"), "", "") },
            commentPanel.at("content").find("continuationCommand").str("token"),
            feed(JSONObject().put("contents", answer.at("contents") ?: JSONObject())),
        )
    }

    /** The list beside a video that is played from one. */
    fun mix(answer: JSONObject): List<Item> = answer.list("contents", "singleColumnWatchNextResults", "playlist", "playlist", "contents").mapNotNull { v -> v.obj("playlistPanelVideoRenderer")?.let(::video) }

    fun comments(answer: JSONObject): Comments {
        val out = ArrayList<Comment>()
        var next: String? = null
        fun walk(o: Any) {
            if (o is JSONArray) return children(o).forEach(::walk)
            if (o !is JSONObject) return
            val thread = o.obj("commentThreadRenderer")
            val single = thread.obj("comment", "commentRenderer") ?: o.obj("commentRenderer")
            if (single != null) {
                out += Comment(
                    single.str("commentId").orEmpty(), single.text("authorText"), single.picture("authorThumbnail"), single.text("contentText"), single.text("publishedTimeText"), single.text("voteCount"),
                    single.text("repliesCount"), thread.at("replies").find("continuationCommand").str("token"),
                )
                return
            }
            val more = o.obj("continuationItemRenderer")
            if (more != null) next = more.find("continuationCommand").str("token") ?: next else children(o).forEach(::walk)
        }
        answer.list("onResponseReceivedEndpoints").forEach(::walk)
        return Comments(out, next)
    }
}
