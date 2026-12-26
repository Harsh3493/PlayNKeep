package app.tubenest

import app.tubenest.core.*
import org.junit.Assert.*
import org.junit.Test

class CoreTest {
    @Test fun findsVideoIdInEveryLinkShape() {
        val id = "dQw4w9WgXcQ"
        listOf(
            "https://youtu.be/$id?si=abc", "https://www.youtube.com/watch?v=$id", "https://m.youtube.com/watch?app=desktop&v=$id&t=3s",
            "Watch this! https://youtube.com/shorts/$id?feature=share", "https://music.youtube.com/watch?v=$id&list=RD",
            "https://www.youtube.com/live/$id", "youtube.com/watch?v=$id",
        ).forEach { assertEquals(it, id, Links.videoId(it)) }
        listOf(null, "", "hello", "https://vimeo.com/1", "https://notyoutube.com/watch?v=$id", "https://youtu.be/short").forEach { assertNull(it, Links.videoId(it)) }
        assertTrue(Links.isPlaylist("https://www.youtube.com/playlist?list=PL1"))
        assertFalse(Links.isPlaylist("https://www.youtube.com/watch?v=$id&list=PL1"))
    }

    @Test fun fileNamesAreSafe() {
        assertEquals("AC DC What [1080p].mp4", FileNames.build("AC/DC: What?", "1080p", "mp4"))
        assertEquals("YouTube [192kbps].mp3", FileNames.build("???", "192kbps", "mp3"))
        assertEquals("hidden [720p].mp4", FileNames.build("..hidden..", "720p", "mp4"))
        val hindi = FileNames.build("नमस्ते".repeat(60), "1080p, no sound", "mp4")
        assertTrue(hindi.toByteArray().size <= 210)
        assertTrue(hindi.endsWith(" [1080p, no sound].mp4"))
        val emoji = FileNames.build("😀".repeat(100), "144p", "mp4")
        assertFalse(emoji.contains('\uFFFD'))
        assertEquals(emoji, String(emoji.toByteArray()))
    }

    private val json = """{"id":"abc","title":"T","channel":"C","duration":100,"thumbnail":"x","is_live":false,"formats":[
      {"format_id":"sb0","format_note":"storyboard","vcodec":"none","acodec":"none"},
      {"format_id":"18","vcodec":"avc1.42","acodec":"mp4a.40.2","height":360,"width":640,"format_note":"360p","filesize":5000},
      {"format_id":"140-1","vcodec":"none","acodec":"mp4a.40.2","abr":129,"filesize":900,"language_preference":-1},
      {"format_id":"140-drc","vcodec":"none","acodec":"mp4a.40.2","abr":130,"filesize":1000,"language_preference":10},
      {"format_id":"140","vcodec":"none","acodec":"mp4a.40.2","abr":129,"filesize":1000,"language_preference":10},
      {"format_id":"251","vcodec":"none","acodec":"opus","abr":140,"filesize":1100,"language_preference":10},
      {"format_id":"380","vcodec":"none","acodec":"ac-3","abr":384,"audio_channels":6,"filesize":3000,"language_preference":10},
      {"format_id":"299","vcodec":"avc1.64","acodec":"none","height":1920,"width":1080,"fps":60,"format_note":"1080p60","filesize":9000,"tbr":4000},
      {"format_id":"303","vcodec":"vp9","acodec":"none","height":1920,"width":1080,"fps":60,"format_note":"1080p60","filesize":8000,"tbr":3000},
      {"format_id":"701","vcodec":"av01","acodec":"none","height":3840,"width":2160,"fps":60,"format_note":"2160p60 HDR","dynamic_range":"HDR10","filesize":50000},
      {"format_id":"315","vcodec":"vp9","acodec":"none","height":3840,"width":2160,"fps":60,"format_note":"2160p60","filesize":null,"filesize_approx":40000},
      {"format_id":"160","vcodec":"avc1.4d","acodec":"none","height":256,"width":144,"fps":30,"format_note":null,"tbr":8}
    ]}"""

    @Test fun picksOneCompatibleFormatPerQuality() {
        val d = Formats.parse(json)
        assertEquals(listOf(2160, 1080, 144), d.videos.map { it.quality })
        assertEquals(listOf("315", "299", "160"), d.videos.map { it.formatId })
        assertEquals("140", d.videoAudioId)
        assertEquals("251", d.mp3SourceId)
        assertEquals(41000, d.videoBytes(d.videos[0], withSound = true))
        assertEquals(40000, d.videoBytes(d.videos[0], withSound = false))
        assertEquals(100_000, d.videos[2].bytes)
        assertEquals(4_000_000, d.mp3Bytes(320))
    }

    @Test fun fallsBackToCombinedStreams() {
        val d = Formats.parse("""{"id":"a","title":null,"duration":10,"formats":[{"format_id":"18","vcodec":"avc1","acodec":"mp4a","height":360,"width":640,"filesize":500}]}""")
        assertTrue(d.videos.single().muxed)
        assertEquals(500, d.videoBytes(d.videos[0], true))
        assertEquals("YouTube video", d.title)
    }

    @Test fun progressCoversBothStreams() {
        val t = ProgressTracker(1000)
        assertNull(t.accept("[youtube] something"))
        assertEquals(0.4f, t.accept("TNDL|137|400|800|NA|100.5")!!.fraction, 0.001f)
        t.accept("TNDL|137|800|800|NA|NA")
        val p = t.accept("TNDL|140|100|200|NA|50")!!
        assertEquals(900, p.doneBytes)
        assertEquals(2, p.etaSec)
        assertTrue(t.accept("TNPP|Merger")!!.finishing)
    }

    @Test fun errorsAreReadable() {
        assertTrue(friendlyError("ERROR: Sign in to confirm you’re not a bot").contains("sign-in check"))
        assertTrue(friendlyError("HTTP Error 403: Forbidden").contains("Update the download engine"))
        assertTrue(friendlyError("Failed to resolve 'www.youtube.com'").contains("No internet"))
        assertTrue(friendlyError(null).isNotBlank())
    }
}
