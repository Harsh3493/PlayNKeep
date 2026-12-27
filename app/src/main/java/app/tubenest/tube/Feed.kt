package app.tubenest.tube

enum class What { VIDEO, SHORT, CHANNEL, PLAYLIST, SONG, ALBUM, ARTIST, GENRE }

/** Anything that can be in a list on YouTube or YouTube Music. [id] is a video's, a playlist's (without "VL") or a page's. */
data class Item(
    val what: What, val id: String, val title: String, val by: String = "", val byId: String? = null, val image: String? = null, val avatar: String? = null,
    /** Views and age, number of videos, subscribers. */
    val info: String = "",
    val length: String = "", val live: Boolean = false,
    /** The playlist or mix it is played from. */
    val list: String? = null, val params: String? = null, val color: Long? = null,
) {
    val playable get() = what == What.VIDEO || what == What.SHORT || what == What.SONG
}

/** A page of YouTube's: what its lists are asked for with. */
data class Target(val page: String, val params: String? = null)

/** PAGES are songs in columns of four, to swipe through sideways. */
enum class Layout { LIST, ROW, GRID, PAGES }

data class Shelf(val title: String, val items: List<Item>, val layout: Layout = Layout.LIST, val more: Target? = null)

data class Chip(val label: String, val params: String?, val selected: Boolean = false)

data class Header(
    val title: String, val image: String? = null, val banner: String? = null, val by: String = "", val byId: String? = null, val info: String = "", val about: String = "",
    /** What "Play all" plays. */
    val list: String? = null,
)

/** One answer. [next] gets the entries after these. */
data class Feed(val shelves: List<Shelf>, val next: String? = null, val chips: List<Chip> = emptyList(), val header: Header? = null) {
    val items get() = shelves.flatMap { it.items }
}

/** What is around a video that plays. */
data class About(
    val title: String, val views: String, val age: String, val date: String, val likes: String, val description: String,
    val channel: Item?, val commentCount: String, val firstComment: Comment?, val comments: String?, val related: Feed,
)

data class Comment(val id: String, val by: String, val avatar: String?, val text: String, val age: String, val likes: String, val replies: String = "", val more: String? = null)

data class Comments(val items: List<Comment>, val next: String?)

/** A song's queue, and where its lyrics and related songs are. */
data class SongAbout(val queue: List<Item>, val lyrics: String?, val related: String?, val next: String?, val tunes: List<Tune> = emptyList())

/** Another flavour of the same mix, such as "Popular" or a language. */
data class Tune(val label: String, val list: String, val params: String?)
