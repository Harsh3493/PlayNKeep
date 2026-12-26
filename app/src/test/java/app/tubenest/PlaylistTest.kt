package app.tubenest

import app.tubenest.core.*
import app.tubenest.data.Kind
import org.junit.Assert.*
import org.junit.Test

class PlaylistTest {
    private val v = "dQw4w9WgXcQ"
    private val pl = "PLFgquLnL59alCl_2TQvOiD5Vgm1hCaGSI"

    @Test fun readsPlaylistLinksFromYouTubeAndYouTubeMusic() {
        assertEquals(Shared(null, pl, music = false), Links.shared("https://www.youtube.com/playlist?list=$pl&si=x"))
        assertEquals(Shared(null, "OLAK5uy_abc", music = true), Links.shared("Listen: https://music.youtube.com/playlist?list=OLAK5uy_abc&si=x"))
        assertEquals(Shared(v, pl, music = false), Links.shared("https://youtu.be/$v?list=$pl"))
        assertEquals(Shared(v, null, music = true), Links.shared("https://music.youtube.com/watch?v=$v&si=x"))
        assertNull(Links.shared("https://example.com/playlist?list=$pl"))
        assertNull(Links.shared(null))
    }

    @Test fun leavesOutEndlessMixesAndPersonalLists() {
        listOf("RD$v", "RDAMVM$v", "WL", "LL", "LM").forEach { assertEquals(it, Shared(v, null, false), Links.shared("https://www.youtube.com/watch?v=$v&list=$it")) }
        assertNull(Links.shared("https://www.youtube.com/playlist?list=WL"))
        assertEquals("RDCLAK5uy_x", Links.shared("https://music.youtube.com/playlist?list=RDCLAK5uy_x")!!.playlistId)
    }

    @Test fun keepsOnlyPlayableEntriesInOrder() {
        val p = Playlists.parse("""{"id":"PL1","title":"Road trip","channel":"Me","entries":[
          {"id":"aaaaaaaaaaa","title":"One","channel":"A - Topic","duration":60},
          {"id":"bbbbbbbbbbb","title":"[Private video]","duration":null},
          {"id":"ccccccccccc","title":"[Deleted video]"},
          null,
          {"id":"aaaaaaaaaaa","title":"One","duration":60},
          {"id":"ddddddddddd","title":"Two","uploader":"B","duration":90.0}]}""")
        assertEquals("Road trip", p.title)
        assertEquals(listOf("One", "Two"), p.entries.map { it.title })
        assertEquals(listOf("A", "B"), p.entries.map { it.author })
        assertEquals(150, p.entries.sumOf { it.durationSec })
    }

    @Test fun playlistFoldersAndNumbersAreSafe() {
        assertEquals("AC DC Best", FileNames.folder("AC/DC: Best."))
        assertEquals("Playlist", FileNames.folder("???"))
        assertTrue(FileNames.folder("नमस्ते".repeat(60)).toByteArray().size <= 120)
        assertEquals("007", FileNames.track(7, 182))
        assertEquals("07", FileNames.track(7, 9))
        assertEquals("07 Song [192kbps].mp3", FileNames.build("Song", "192kbps", "mp3", track = "07"))
    }

    private val details = VideoDetails(
        "abc", "T", "C", 100, null, false,
        listOf(VideoOption("22", 720, 30, 7000, false), VideoOption("33", 360, 30, 3000, false)), "140", 1000, "251", 1100,
    )

    @Test fun choiceUsesTheWantedQualityOrTheNextLower() {
        assertEquals(Choice(720, true, "22+140/bv*+ba/b", 8000), details.choose(Kind.VIDEO, 1080, sound = true))
        assertEquals(Choice(360, false, "33/bv", 3000), details.choose(Kind.VIDEO, 480, sound = false))
        assertEquals(Choice(360, true, "33+140/bv*+ba/b", 4000), details.choose(Kind.VIDEO, 144, sound = true))
        assertEquals(Choice(192, true, "251/ba/b", 1100), details.choose(Kind.AUDIO, 192, sound = true))
        assertNull(details.copy(videos = emptyList()).choose(Kind.VIDEO, 720, sound = true))
    }

    @Test fun combinedStreamsAlwaysKeepTheirSound() {
        val muxed = details.copy(videos = listOf(VideoOption("18", 360, 30, 500, true)))
        assertEquals(Choice(360, true, "18/b", 500), muxed.choose(Kind.VIDEO, 1080, sound = false))
    }

    @Test fun estimatesGrowWithQualityAndLength() {
        val sizes = VIDEO_QUALITIES.map { roughBytes(Kind.VIDEO, it, 600, sound = true) }
        assertEquals(sizes.sortedDescending(), sizes)
        assertEquals(192_000L / 8 * 600, roughBytes(Kind.AUDIO, 192, 600, sound = true))
        assertTrue(roughBytes(Kind.VIDEO, 720, 600, sound = false) < roughBytes(Kind.VIDEO, 720, 600, sound = true))
    }
}
