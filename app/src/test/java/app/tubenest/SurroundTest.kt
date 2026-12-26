package app.tubenest

import app.tubenest.core.Formats
import app.tubenest.data.DownloadItem
import app.tubenest.data.Kind
import app.tubenest.data.Status
import app.tubenest.data.existing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SurroundTest {
    private fun video(vararg audio: String) = Formats.parse(
        """{"id":"a","title":"T","duration":100,"formats":[
          {"format_id":"137","vcodec":"avc1","acodec":"none","height":1080,"width":1920,"format_note":"1080p","filesize":9000},
          {"format_id":"140","vcodec":"none","acodec":"mp4a.40.2","abr":129,"audio_channels":2,"filesize":1000,"language_preference":10},
          ${audio.joinToString(",")}]}""",
    )
    private val ac3 = """{"format_id":"380","vcodec":"none","acodec":"ac-3","abr":384,"audio_channels":6,"filesize":3000,"language_preference":10}"""
    private val eac3 = """{"format_id":"328","vcodec":"none","acodec":"ec-3","abr":384,"audio_channels":6,"filesize":3100,"language_preference":10}"""
    private val quad = """{"format_id":"338","vcodec":"none","acodec":"opus","abr":480,"audio_channels":4,"filesize":4000}"""

    @Test fun offeredOnlyWhenThereAreSixChannels() {
        assertNull(video("""{"format_id":"251","vcodec":"none","acodec":"opus","audio_channels":2,"filesize":1}""").surround)
        assertNull(video(quad).surround)
        assertNotNull(video(eac3).surround)
    }

    /** Older TVs and receivers know Dolby Digital, not all know Plus. */
    @Test fun prefersPlainDolbyDigital() = assertEquals("380", video(eac3, ac3).surround?.formatId)

    @Test fun theOriginalLanguageComesFirst() =
        assertEquals("328", video(ac3.replace("\"language_preference\":10", "\"language_preference\":-1"), eac3).surround?.formatId)

    @Test fun normalSoundUnlessAskedFor() {
        val v = video(ac3, eac3)
        val normal = v.choose(Kind.VIDEO, 1080, true)!!
        assertEquals("137+140/bv*+ba/b", normal.format)
        assertEquals(10_000, normal.bytes)
        val surround = v.choose(Kind.VIDEO, 1080, true, surround = true)!!
        assertEquals("137+380", surround.format) // nothing else, or a stereo file would be called 5.1
        assertEquals(12_000, surround.bytes)
    }

    @Test fun doesNothingWithoutSoundOrForMusic() {
        val v = video(ac3)
        assertEquals("137/bv", v.choose(Kind.VIDEO, 1080, false, surround = true)!!.format)
        assertEquals("140/ba/b", v.choose(Kind.AUDIO, 192, true, surround = true)!!.format)
        assertEquals("137+140/bv*+ba/b", video(quad).choose(Kind.VIDEO, 1080, true, surround = true)!!.format)
    }

    @Test fun isAFileOfItsOwn() {
        fun item(surround: Boolean) = DownloadItem(1, "a", "t", "", null, 60, Kind.VIDEO, 1080, true, "f", 1, Status.DONE, surround = surround)
        assertEquals("1080p, 5.1", item(true).tag)
        assertEquals("1080p", item(false).tag)
        assertNull(listOf(item(false)).existing(item(true)))
        assertNotNull(listOf(item(true)).existing(item(true)))
    }
}
