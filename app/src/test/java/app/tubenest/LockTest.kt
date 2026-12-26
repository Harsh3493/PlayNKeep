package app.tubenest

import app.tubenest.core.Lock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LockTest {
    private fun page(status: String) = "<script>var ytInitialPlayerResponse = {\"playabilityStatus\":{$status},\"videoDetails\":{}};"

    @Test fun privateVideo() = assertEquals(Lock.PRIVATE, Lock.inPage(page(""""status":"LOGIN_REQUIRED","reason":"Private video","messages":["This is a private video."]""")))

    @Test fun membersOnly() = assertEquals(
        Lock.MEMBERS,
        Lock.inPage(page(""""status":"UNPLAYABLE","reason":"This video is available to this channel's members on level: \"Plus\" (or any higher level). Join this channel to get access to members-only content."""")),
    )

    @Test fun paid() = assertEquals(Lock.PAID, Lock.inPage(page(""""status":"UNPLAYABLE","reason":"This video requires payment to watch"""")))

    @Test fun normalVideoIsNotLocked() = assertNull(Lock.inPage(page(""""status":"OK","playableInEmbed":true""") + "\"reason\":\"Private video\""))

    /** The engine often gets past this one, so it must not be called locked. */
    @Test fun signInCheckIsNotALock() = assertNull(Lock.inPage(page(""""status":"LOGIN_REQUIRED","reason":"Sign in to confirm you’re not a bot"""")))

    @Test fun otherPagesSayNothing() { assertNull(Lock.inPage("<html>consent</html>")); assertNull(Lock.of(null)) }

    @Test fun knowsTheEnginesWords() {
        assertEquals(Lock.PRIVATE, Lock.of("ERROR: [youtube] abc: Private video. Sign in if you've been granted access to this video"))
        assertEquals(Lock.MEMBERS, Lock.of("ERROR: [youtube] abc: Join this channel to get access to members-only content"))
        assertEquals(Lock.PAID, Lock.of("ERROR: [youtube] abc: This video requires payment to watch"))
    }
}
