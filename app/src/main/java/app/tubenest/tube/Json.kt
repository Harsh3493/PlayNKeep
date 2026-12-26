package app.tubenest.tube

import org.json.JSONArray
import org.json.JSONObject

/** Steps into an answer by keys and positions; null as soon as something isn't there. A negative position counts from the end. */
internal fun Any?.at(vararg path: Any): Any? {
    var o = this
    for (p in path) o = when (p) {
        is String -> (o as? JSONObject)?.opt(p)
        is Int -> (o as? JSONArray)?.let { it.opt(if (p < 0) it.length() + p else p) }
        else -> null
    }
    return o?.takeIf { it != JSONObject.NULL }
}

internal fun Any?.obj(vararg path: Any) = at(*path) as? JSONObject
internal fun Any?.list(vararg path: Any): List<Any> = (at(*path) as? JSONArray)?.let { a -> (0 until a.length()).mapNotNull { a.opt(it) } }.orEmpty()
internal fun Any?.str(vararg path: Any): String? = (at(*path) as? String)?.takeIf { it.isNotEmpty() }

/** YouTube writes text in four ways. */
internal fun Any?.text(vararg path: Any): String = when (val o = at(*path)) {
    is String -> o
    is JSONObject -> o.str("content") ?: o.str("simpleText") ?: o.list("runs").joinToString("") { it.str("text").orEmpty() }
    else -> ""
}

/** The largest picture. */
internal fun Any?.picture(vararg path: Any): String? {
    val o = at(*path)
    val all = o.list("thumbnails").ifEmpty { o.list("sources") }.ifEmpty { o.list("thumbnail", "thumbnails") }.ifEmpty { o.list("image", "sources") }
    return all.maxByOrNull { (it.at("width") as? Number)?.toInt() ?: 0 }.str("url")?.let { if (it.startsWith("//")) "https:$it" else it }
}

/** The first [key] anywhere inside, nearest the top. */
internal fun Any?.find(key: String): Any? {
    var level = listOfNotNull(this)
    while (level.isNotEmpty()) {
        level.forEach { o -> o.at(key)?.let { return it } }
        level = level.flatMap(::children)
    }
    return null
}

internal fun children(o: Any): List<Any> = when (o) {
    is JSONObject -> o.keys().asSequence().toList().mapNotNull { o.opt(it) }
    is JSONArray -> (0 until o.length()).mapNotNull { o.opt(it) }
    else -> emptyList()
}

internal fun Any?.page(): Target? = obj("browseEndpoint")?.let { b -> b.str("browseId")?.let { Target(it, b.str("params")) } }
