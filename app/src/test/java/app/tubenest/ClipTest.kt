package app.tubenest

import app.tubenest.core.Clip
import app.tubenest.core.ProgressTracker
import app.tubenest.core.parseTime
import app.tubenest.core.typedTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipTest {
    @Test fun digitsBecomeATime() {
        assertEquals("", typedTime(""))
        assertEquals("0:07", typedTime("7"))
        assertEquals("1:30", typedTime("130"))
        assertEquals("1:02:03", typedTime("10203"))
        assertEquals("0:13", typedTime("1:3")) // one digit deleted from 1:30
        assertEquals("12:34:56", typedTime("99123456"))
    }

    @Test fun timesAreRead() {
        assertNull(parseTime(""))
        assertEquals(90L, parseTime("1:30"))
        assertEquals(3723L, parseTime("1:02:03"))
        assertEquals(75L, parseTime("0:75"))
    }

    @Test fun wholeVideoIsNotAClip() {
        assertNull(Clip.of(null, null, 300))
        assertNull(Clip.of(0, 300, 300))
        assertNull(Clip.of(0, 999, 300))
        assertEquals(Clip(0, 200), Clip.of(null, 200, 300))
        assertEquals(Clip(30, null), Clip.of(30, null, 0))
        assertEquals(Clip(30, 300), Clip.of(30, 999, 300))
    }

    @Test fun impossibleTimesAreExplained() {
        assertNotNull(Clip.problem(60, 60, 300))
        assertNotNull(Clip.problem(60, 30, 0))
        assertTrue(Clip.problem(300, null, 300)!!.contains("5:00"))
        assertNull(Clip.problem(10, 20, 0))
        assertNull(Clip.problem(null, null, 300))
    }

    @Test fun lengthAndLabel() {
        assertEquals(45L, Clip(30, 75).length(300))
        assertEquals(270L, Clip(30, null).length(300))
        assertEquals("0:30 to 1:15", Clip(30, 75).label)
        assertEquals("from 0:30", Clip(30, null).label)
        assertEquals("*30-75", Clip(30, 75).section)
        assertEquals("*30-inf", Clip(30, null).section)
    }

    @Test fun progressOfAPartComesFromFfmpeg() {
        var now = 0L
        val t = ProgressTracker(expectedBytes = 10_000_000, clipSec = 30) { now }
        assertNull(t.accept("Duration: 00:05:13.78, start: 0.000000, bitrate: 4230 kb/s"))
        assertNull(t.accept("frame=1 size=N/A time=N/A bitrate=N/A"))
        t.accept("frame=  115 q=-1.0 size=     512KiB time=00:00:00.01 bitrate=327991.9kbits/s")
        now = 2000
        val p = t.accept("frame= 1194 fps=182 q=-1.0 size=    6656kB time=00:00:15.00 bitrate=3700.7kbits/s speed=2.25x")!!
        assertEquals(0.5f, p.fraction, 0.01f)
        assertEquals(6656L * 1024, p.doneBytes)
        assertTrue(p.speed in 3_000_000..3_500_000)
        assertFalse(p.finishing)
        assertNull(t.accept("TNDL|299+140|15641098|15641098|NA|1000")) // would restart the count
        assertTrue(t.accept("TNPP|Metadata")!!.finishing)
    }

    @Test fun preparingThePictureIsNotFinishing() {
        val t = ProgressTracker(expectedBytes = 1000)
        assertNull(t.accept("TNPP|ThumbnailsConvertor")) // comes before the download starts
        t.accept("TNDL|299|500|1000|NA|100")
        assertTrue(t.accept("TNPP|Merger")!!.finishing)
    }

    /** ffmpeg reports success when the internet drops halfway. */
    @Test fun aPartThatStoppedEarlyIsNoticed() {
        assertTrue(Clip.cutShort(gotSec = 12.0, wantedSec = 230))
        assertTrue(Clip.cutShort(gotSec = 0.0, wantedSec = 5))
        assertFalse(Clip.cutShort(gotSec = 229.2, wantedSec = 230))
        assertFalse(Clip.cutShort(gotSec = 4.1, wantedSec = 5)) // YouTube rounds lengths up
        assertFalse(Clip.cutShort(gotSec = 3500.0, wantedSec = 3540))
    }
}
