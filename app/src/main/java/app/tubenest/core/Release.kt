package app.tubenest.core

import org.json.JSONException
import org.json.JSONObject

/** The newest PlayNKeep on GitHub, with the APK for this phone. */
data class Release(val version: String, val url: String, val size: Long, val sha256: String, val page: String) {
    companion object {
        private const val GITHUB = "https://github.com/"

        /** Null when there is nothing in it that can be checked and installed. */
        fun read(json: String, abi: String): Release? = try {
            val o = JSONObject(json)
            val files = o.getJSONArray("assets").let { a -> List(a.length()) { a.getJSONObject(it) } }
            val file = listOf(abi, "universal").firstNotNullOfOrNull { kind -> files.firstOrNull { it.getString("name").endsWith("-$kind.apk") } }
            val sum = file?.optString("digest")?.takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:")
            if (file == null || sum == null || o.getBoolean("draft") || o.getBoolean("prerelease")) null
            else Release(o.getString("tag_name").removePrefix("v"), file.getString("browser_download_url"), file.getLong("size"), sum, o.getString("html_url"))
                .takeIf { it.url.startsWith(GITHUB) && it.page.startsWith(GITHUB) }
        } catch (_: JSONException) { null }

        fun newer(version: String, than: String): Boolean {
            val a = numbers(version) ?: return false
            val b = numbers(than) ?: return false
            return (0 until maxOf(a.size, b.size)).map { (a.getOrElse(it) { 0 }).compareTo(b.getOrElse(it) { 0 }) }.firstOrNull { it != 0 } == 1
        }

        private fun numbers(version: String): List<Int>? = version.split('.').map { it.toIntOrNull() ?: return null }
    }
}
