package app.tubenest.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.store by preferencesDataStore("settings")

enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class ColorTheme(val label: String) {
    EMBER("Ember"), OCEAN("Ocean"), FOREST("Forest"), VIOLET("Violet"), ROSE("Rose"), GOLD("Gold"), GRAPHITE("Graphite"),

    /** Android 12 and newer. */
    WALLPAPER("Wallpaper"),
}

/** What opens first. */
enum class StartAt(val label: String) { TUBENEST("PlayNKeep"), YOUTUBE("YouTube"), MUSIC("Music") }

data class AppSettings(
    val maxParallel: Int = 3,
    val videoQuality: Int = 1080,
    val mp3Bitrate: Int = 192,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val colors: ColorTheme = ColorTheme.EMBER,
    val largeControls: Boolean = false,
    val glass: Boolean = false,
    /** Liquid Glass on YouTube's and on YouTube Music's screens. [glass] is for the app's own. */
    val glassVideo: Boolean = false,
    val glassMusic: Boolean = false,
    val introDone: Boolean = false,
    val engineCheckedAt: Long = 0,
    val warmedAt: Long = 0,
    /** The folder chosen for downloads, as Android's folder picker returns it. Null is Download/PlayNKeep. */
    val saveTo: String? = null,
    /** The button that floats beside a song; [floatingVideo] is for videos. */
    val floatingDownload: Boolean = true,
    val floatingVideo: Boolean = true,
    /** Whether YouTube's videos go on with the screen off and in other apps, and whether they then show in Android's small window. */
    val backgroundVideo: Boolean = true,
    val pipVideo: Boolean = true,
    val startAt: StartAt = StartAt.TUBENEST,
    /** Histories that are not added to, see [Mine.pauseKey]. */
    val paused: Set<String> = emptySet(),
    val hideShorts: Boolean = true,
    val rulesCheckedAt: Long = 0,
    /** When GitHub was last asked for a new version, the version a notification told about, and until when Home leaves it out. */
    val updateCheckedAt: Long = 0,
    val updateTold: String = "",
    val updateLater: Long = 0,
)

class Settings(private val context: Context) {
    val flow: Flow<AppSettings> = context.store.data.map { p ->
        AppSettings(
            maxParallel = p[MAX] ?: 3,
            videoQuality = p[QUALITY] ?: 1080,
            mp3Bitrate = p[BITRATE] ?: 192,
            theme = ThemeMode.entries.firstOrNull { it.name == p[THEME] } ?: ThemeMode.SYSTEM,
            colors = ColorTheme.entries.firstOrNull { it.name == p[COLORS] } ?: ColorTheme.EMBER,
            largeControls = p[LARGE] ?: false,
            glass = p[GLASS] ?: false,
            glassVideo = p[GLASS_VIDEO] ?: false,
            glassMusic = p[GLASS_MUSIC] ?: false,
            introDone = p[INTRO] ?: false,
            engineCheckedAt = p[ENGINE] ?: 0,
            warmedAt = p[WARMED] ?: 0,
            saveTo = p[SAVE_TO],
            floatingDownload = p[FLOATING] ?: true,
            floatingVideo = p[FLOATING_VIDEO] ?: p[FLOATING] ?: true,
            backgroundVideo = p[BACKGROUND_VIDEO] ?: true,
            pipVideo = p[PIP_VIDEO] ?: true,
            startAt = StartAt.entries.firstOrNull { it.name == p[START] } ?: StartAt.TUBENEST,
            paused = p[PAUSED] ?: emptySet(),
            hideShorts = p[NO_SHORTS] ?: true,
            rulesCheckedAt = p[RULES] ?: 0,
            updateCheckedAt = p[UPDATE_CHECKED] ?: 0,
            updateTold = p[UPDATE_TOLD] ?: "",
            updateLater = p[UPDATE_LATER] ?: 0,
        )
    }

    suspend fun setMaxParallel(v: Int) = set(MAX, v.coerceIn(1, 6))
    suspend fun setVideoQuality(v: Int) = set(QUALITY, v)
    suspend fun setMp3Bitrate(v: Int) = set(BITRATE, v)
    suspend fun setTheme(v: ThemeMode) = set(THEME, v.name)
    suspend fun setColors(v: ColorTheme) = set(COLORS, v.name)
    suspend fun setLargeControls(v: Boolean) = set(LARGE, v)
    suspend fun setGlass(v: Boolean) = set(GLASS, v)
    suspend fun setGlassVideo(v: Boolean) = set(GLASS_VIDEO, v)
    suspend fun setGlassMusic(v: Boolean) = set(GLASS_MUSIC, v)
    suspend fun setIntroDone(v: Boolean) = set(INTRO, v)
    suspend fun setEngineCheckedAt(v: Long) = set(ENGINE, v)
    suspend fun setWarmedAt(v: Long) = set(WARMED, v)
    suspend fun setFloatingDownload(v: Boolean) = set(FLOATING, v)
    suspend fun setFloatingVideo(v: Boolean) = set(FLOATING_VIDEO, v)
    suspend fun setBackgroundVideo(v: Boolean) = set(BACKGROUND_VIDEO, v)
    suspend fun setPipVideo(v: Boolean) = set(PIP_VIDEO, v)
    suspend fun setStartAt(v: StartAt) = set(START, v.name)
    suspend fun setPaused(key: String, on: Boolean) { context.store.edit { val now = it[PAUSED] ?: emptySet(); it[PAUSED] = if (on) now + key else now - key } }
    suspend fun setHideShorts(v: Boolean) = set(NO_SHORTS, v)
    suspend fun setRulesCheckedAt(v: Long) = set(RULES, v)
    suspend fun setUpdateCheckedAt(v: Long) = set(UPDATE_CHECKED, v)
    suspend fun setUpdateTold(v: String) = set(UPDATE_TOLD, v)
    suspend fun setUpdateLater(v: Long) = set(UPDATE_LATER, v)

    suspend fun setSaveTo(v: String?) { context.store.edit { if (v == null) it.remove(SAVE_TO) else it[SAVE_TO] = v } }

    private suspend fun <T> set(key: Preferences.Key<T>, value: T) {
        context.store.edit { it[key] = value }
    }

    private companion object {
        val MAX = intPreferencesKey("maxParallel")
        val QUALITY = intPreferencesKey("videoQuality")
        val BITRATE = intPreferencesKey("mp3Bitrate")
        val THEME = stringPreferencesKey("theme")
        val COLORS = stringPreferencesKey("colors")
        val LARGE = booleanPreferencesKey("largeControls")
        val GLASS = booleanPreferencesKey("glass")
        val GLASS_VIDEO = booleanPreferencesKey("glassVideo")
        val GLASS_MUSIC = booleanPreferencesKey("glassMusic")
        val INTRO = booleanPreferencesKey("introDone")
        val ENGINE = longPreferencesKey("engineCheckedAt")
        val WARMED = longPreferencesKey("warmedAt")
        val SAVE_TO = stringPreferencesKey("saveTo")
        val FLOATING = booleanPreferencesKey("floatingDownload")
        val FLOATING_VIDEO = booleanPreferencesKey("floatingVideo")
        val BACKGROUND_VIDEO = booleanPreferencesKey("backgroundVideo")
        val PIP_VIDEO = booleanPreferencesKey("pipVideo")
        val START = stringPreferencesKey("startAt")
        val PAUSED = stringSetPreferencesKey("paused")
        val NO_SHORTS = booleanPreferencesKey("hideShorts")
        val RULES = longPreferencesKey("rulesCheckedAt")
        val UPDATE_CHECKED = longPreferencesKey("updateCheckedAt")
        val UPDATE_TOLD = stringPreferencesKey("updateTold")
        val UPDATE_LATER = longPreferencesKey("updateLater")
    }
}
