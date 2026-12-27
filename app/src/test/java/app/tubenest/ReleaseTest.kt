package app.tubenest

import app.tubenest.core.Release
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** GitHub's answer about the newest release. */
class ReleaseTest {
    private val latest = javaClass.getResource("/github/latest.json")!!.readText()

    @Test fun readsTheFileForThisKindOfPhone() {
        val r = Release.read(latest, "arm64-v8a")!!
        assertEquals("1.25.0", r.version)
        assertEquals("https://github.com/Harsh3493/PlayNKeep/releases/download/v1.25.0/PlayNKeep-1.25.0-arm64-v8a.apk", r.url)
        assertEquals(27636868L, r.size)
        assertEquals("2b2cd06bccc8c051c78d29a6cd4e38668e65c676ca1a1ad75886da40c8befa4d", r.sha256)
        assertEquals("https://github.com/Harsh3493/PlayNKeep/releases/tag/v1.25.0", r.page)
        assertTrue(Release.read(latest, "armeabi-v7a")!!.url.endsWith("-armeabi-v7a.apk"))
    }

    @Test fun anUnknownPhoneGetsTheFileForAll() = assertTrue(Release.read(latest, "riscv64")!!.url.endsWith("-universal.apk"))

    @Test fun nothingWithoutAChecksum() = assertNull(Release.read(latest.replace("sha256:", "md5:"), "arm64-v8a"))

    @Test fun nothingFromAnotherSite() = assertNull(Release.read(latest.replace("https://github.com/", "https://github.com.example.org/"), "arm64-v8a"))

    @Test fun draftsAndTrialsAreLeftOut() {
        assertNull(Release.read(latest.replace("\"prerelease\": false", "\"prerelease\": true"), "arm64-v8a"))
        assertNull(Release.read(latest.replace("\"draft\": false", "\"draft\": true"), "arm64-v8a"))
    }

    @Test fun anythingElseIsNoRelease() {
        assertNull(Release.read("", "arm64-v8a"))
        assertNull(Release.read("{\"message\": \"API rate limit exceeded\"}", "arm64-v8a"))
        assertNull(Release.read("<html>", "arm64-v8a"))
    }

    @Test fun versionsAreComparedByNumber() {
        assertTrue(Release.newer("1.26.0", "1.25.0"))
        assertTrue(Release.newer("1.100.0", "1.26.3"))
        assertTrue(Release.newer("2.0", "1.99.9"))
        assertTrue(Release.newer("1.26.1", "1.26"))
        assertFalse(Release.newer("1.26.0", "1.26"))
        assertFalse(Release.newer("1.9.0", "1.26.0"))
        assertFalse(Release.newer("next", "1.26.0"))
    }

    /** GitHub keeps pictures for a while, so a badge that asks for the latest version shows the one before after a release. */
    @Test fun theReadmeAndTheChangelogNameThisVersion() {
        val badge = Regex("badge/release-v([0-9.]+)-").find(java.io.File("../README.md").readText())?.groupValues?.get(1)
        assertEquals("the badge in README.md", BuildConfig.VERSION_NAME, badge)
        val newest = Regex("(?m)^## \\[([0-9.]+)]").find(java.io.File("../CHANGELOG.md").readText())?.groupValues?.get(1)
        assertEquals("the newest entry in CHANGELOG.md", BuildConfig.VERSION_NAME, newest)
    }
}
