package app.tubenest.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import app.tubenest.BuildConfig
import app.tubenest.core.Release
import app.tubenest.data.Settings
import app.tubenest.download.Notices
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

enum class Step { IDLE, CHECKING, LOADING, READY }

/** [release] is set when there is one newer than this app. [problem] is what to tell somebody who asked. */
data class Update(val release: Release? = null, val step: Step = Step.IDLE, val done: Float = 0f, val problem: String? = null)

/**
 * Finds new versions of PlayNKeep on GitHub and downloads them when asked. Installing is Android's part: it asks the person
 * and compares the signature again. The file waits in [home], a cache folder, until the new version has started.
 */
class Updater(
    private val context: Context, private val settings: Settings, private val notices: Notices, private val scope: CoroutineScope,
    private val home: File = File(context.cacheDir, "update"), private val open: (String) -> InputStream = ::web,
) {
    val state = MutableStateFlow(Update())
    /** A checked file that Android should install as soon as the app is on the screen. */
    val toInstall = MutableStateFlow<File?>(null)
    private val answer = File(home, "release.json")
    private val lock = Mutex()
    private var loading: Job? = null

    /** Asks GitHub once a day, or right away with [force]. In between, what it said last still counts. */
    suspend fun check(force: Boolean = false) = lock.withLock {
        if (state.value.step != Step.IDLE) return@withLock
        withContext(Dispatchers.IO) {
            val ask = force || System.currentTimeMillis() - settings.flow.first().updateCheckedAt !in 0 until DAY_MS
            if (force) state.update { it.copy(step = Step.CHECKING, problem = null) }
            var problem: String? = null
            if (ask) try {
                val json = open(LATEST).use { it.bufferedReader().readText() }
                if (Release.read(json, abi) == null) throw IOException("not a release")
                home.mkdirs()
                answer.writeText(json)
                settings.setUpdateCheckedAt(System.currentTimeMillis())
            } catch (e: IOException) {
                Log.w(TAG, "could not check for a new version", e)
                if (force) problem = "Couldn't check. Look at your internet connection and try again."
            }
            val release = runCatching { answer.readText() }.getOrNull()?.let { Release.read(it, abi) }?.takeIf { Release.newer(it.version, BuildConfig.VERSION_NAME) }
            if (release == null) { apks().forEach { it.delete() }; notices.updated() }
            state.update { if (it.step == Step.LOADING || it.step == Step.READY) it else Update(release, problem = problem) }
            if (release != null && !force && settings.flow.first().updateTold != release.version) {
                notices.update(release)
                settings.setUpdateTold(release.version)
            }
        }
    }

    /** Downloads the new version, or takes the file that is already here, and passes it on to [toInstall]. */
    fun download(): Job = loading?.takeIf { it.isActive } ?: scope.launch(Dispatchers.IO) {
        val release = state.value.release ?: return@launch
        state.update { it.copy(step = Step.LOADING, done = 0f, problem = null) }
        var problem: String? = null
        val file = File(home, "PlayNKeep-${release.version}.apk")
        try {
            if (!file.exists() || sum(file) != release.sha256) fetch(release, file)
            problem = refusal(release, file)
            if (problem != null) file.delete()
        } catch (e: IOException) {
            Log.w(TAG, "could not download the new version", e)
            problem = "Couldn't download it. Look at your internet connection and free space, then try again."
        } finally {
            val ok = problem == null && currentCoroutineContext().isActive
            state.update { it.copy(step = if (ok) Step.READY else Step.IDLE, problem = problem) }
            if (ok) toInstall.value = file
        }
    }.also { loading = it }

    fun cancel() { loading?.cancel() }

    /** Android's own window. It also leads to the setting that allows PlayNKeep to install apps. */
    fun installer(file: File): Intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(FileProvider.getUriForFile(context, "${context.packageName}.files", file), "application/vnd.android.package-archive")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

    fun noInstaller() = state.update { it.copy(problem = "This device has no window for installing apps.") }

    private suspend fun fetch(release: Release, file: File) {
        home.mkdirs()
        apks().forEach { it.delete() }
        val part = File(home, "new.part")
        try {
            open(release.url).use { input ->
                part.outputStream().use { out ->
                    val buffer = ByteArray(64 * 1024)
                    var got = 0L
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        got += n
                        if (got > release.size) throw IOException("larger than announced")
                        val done = (got * 100 / release.size) / 100f
                        if (done != state.value.done) state.update { it.copy(done = done) }
                    }
                }
            }
            if (!part.renameTo(file)) throw IOException("could not save the file")
        } finally { part.delete() }
    }

    /** Why this file must not be installed, or null. */
    private fun refusal(release: Release, file: File): String? {
        if (sum(file) != release.sha256) return "The download was damaged. Try again."
        val pm = context.packageManager
        @Suppress("DEPRECATION") val kind = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val here = pm.getPackageInfo(context.packageName, kind)
        val new = pm.getPackageArchiveInfo(file.path, kind)
        val keys = new?.keys()
        return when {
            new?.packageName != here.packageName -> "The downloaded file isn't PlayNKeep, so it was removed."
            PackageInfoCompat.getLongVersionCode(new) <= PackageInfoCompat.getLongVersionCode(here) -> "The downloaded file isn't newer than this PlayNKeep, so it was removed."
            // Some Android versions can't read the key of a file. They still compare it themselves before installing.
            keys != null && keys != here.keys() -> "The new version is signed with another key than the PlayNKeep on this device, so Android won't install it here."
            else -> null
        }
    }

    @Suppress("DEPRECATION")
    private fun PackageInfo.keys() = (if (Build.VERSION.SDK_INT >= 28) signingInfo?.apkContentsSigners else signatures)?.toSet()

    private fun apks() = home.listFiles { f -> f.extension == "apk" || f.extension == "part" }.orEmpty()

    private fun sum(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input -> val b = ByteArray(64 * 1024); while (true) { val n = input.read(b); if (n < 0) break; md.update(b, 0, n) } }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /** The kind of APK that is installed, so an update never changes it. */
    private val abi = when (File(context.applicationInfo.nativeLibraryDir).name) { "arm64" -> "arm64-v8a"; "arm" -> "armeabi-v7a"; else -> "x86_64" }

    private companion object {
        const val TAG = "Updater"
        const val LATEST = "https://api.github.com/repos/Harsh3493/PlayNKeep/releases/latest"
        const val DAY_MS = 24 * 3600_000L

        fun web(url: String): InputStream = (URL(url).openConnection() as HttpURLConnection).run {
            connectTimeout = 10_000; readTimeout = 20_000
            setRequestProperty("User-Agent", "PlayNKeep") // Android's own names the phone
            if (responseCode != 200) { disconnect(); throw IOException("$url: $responseCode") }
            inputStream
        }
    }
}
