package app.tubenest

import app.tubenest.data.DownloadItem
import app.tubenest.data.Kind
import app.tubenest.data.Status
import app.tubenest.data.existing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CopiesTest {
    private fun item(id: Long, video: String = "a", kind: Kind = Kind.VIDEO, quality: Int = 1080, sound: Boolean = true, status: Status = Status.DONE, start: Long? = null, end: Long? = null, missing: Boolean = false) =
        DownloadItem(id, video, "t", "", null, 60, kind, quality, sound, "", 1, status, startSec = start, endSec = end, missing = missing)

    private val new = item(0)

    @Test fun findsTheSameFile() = assertEquals(1L, listOf(item(1)).existing(new)?.id)

    @Test fun anotherVideoQualityKindOrPartIsNotTheSame() =
        assertNull(listOf(item(1, video = "b"), item(2, quality = 720), item(3, kind = Kind.AUDIO), item(4, sound = false), item(5, start = 10, end = 20)).existing(new))

    @Test fun samePartIsFound() = assertEquals(5L, listOf(item(4), item(5, start = 10, end = 20)).existing(item(0, start = 10, end = 20))?.id)

    @Test fun removedFilesDoNotCount() = assertNull(listOf(item(1, missing = true)).existing(new))

    /** While YouTube's real list isn't here yet, the quality is only a wish. */
    @Test fun anyQualityCountsWhenAsked() = assertEquals(2L, listOf(item(2, quality = 720)).existing(new, anyQuality = true)?.id)

    @Test fun aFinishedOneIsPreferredToOneStillComing() = assertEquals(2L, listOf(item(1, status = Status.RUNNING), item(2)).existing(new)?.id)

    @Test fun oneStillComingCountsToo() = assertEquals(1L, listOf(item(1, status = Status.QUEUED)).existing(new)?.id)
}
