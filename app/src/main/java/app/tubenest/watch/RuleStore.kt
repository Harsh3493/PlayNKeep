package app.tubenest.watch

import android.content.Context
import android.util.Log
import app.tubenest.core.AdRules
import app.tubenest.data.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Ad rules, refreshed from uBlock Origin's public lists once a day, because YouTube keeps changing. */
class RuleStore(context: Context, private val settings: Settings) {
    private val file = File(context.noBackupFilesDir, "ad-rules.json")
    private val lock = Mutex()

    fun json(): String = AdRules.write((runCatching { file.readText() }.getOrNull()?.let(AdRules::read).orEmpty() + AdRules.BUILT_IN).distinct())

    /** Null when it's too early for another look, otherwise whether it worked. */
    suspend fun refresh(force: Boolean = false): Boolean? = lock.withLock {
        if (!force && System.currentTimeMillis() - settings.flow.first().rulesCheckedAt < DAY_MS) return null
        withContext(Dispatchers.IO) {
            try {
                val rules = AdRules.update(LISTS.map(::fetch)) ?: throw IOException("the lists don't look right")
                val fresh = File(file.parentFile, "ad-rules.new").apply { writeText(AdRules.write(rules)) }
                if (!fresh.renameTo(file)) throw IOException("could not save the rules")
                settings.setRulesCheckedAt(System.currentTimeMillis())
                true
            } catch (e: IOException) {
                Log.w("RuleStore", "rules not refreshed", e)
                false
            }
        }
    }

    private fun fetch(name: String): String = (URL("https://ublockorigin.github.io/uAssets/filters/$name.min.txt").openConnection() as HttpURLConnection).run {
        connectTimeout = 10_000; readTimeout = 15_000
        try {
            if (responseCode != 200) throw IOException("$name: $responseCode")
            inputStream.bufferedReader().use { r -> r.lineSequence().filter { "youtube" in it || it.startsWith("!#") }.joinToString("\n") }
        } finally { disconnect() }
    }

    private companion object {
        val LISTS = listOf("filters", "quick-fixes")
        const val DAY_MS = 24 * 3600_000L
    }
}
