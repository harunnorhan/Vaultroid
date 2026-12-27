package io.github.harunnorhan.vaultroid.feature.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SessionTimeoutsTest {
    private val timeouts = SessionTimeouts(grantedAt = 100)

    @Test
    fun inactivityExpiresAtFiveMinutesFromTheLastInteraction() {
        assertNull(timeouts.expiredAt(300_099))
        timeouts.interact(300_099)
        assertNull(timeouts.expiredAt(600_098))
        assertEquals(LockReason.Inactivity, timeouts.expiredAt(600_099))
        assertEquals(LockReason.Inactivity, timeouts.expiredAt(600_100))
    }

    @Test
    fun repeatedStopsCannotExtendTheThirtySecondBackgroundDeadline() {
        timeouts.background(1_000)
        timeouts.background(30_000)
        assertNull(timeouts.expiredAt(30_999))
        assertEquals(LockReason.Background, timeouts.expiredAt(31_000))
        assertEquals(LockReason.Background, timeouts.expiredAt(310_000))
    }

    @Test
    fun returningClearsOnlyTheCurrentBackgroundDeadline() {
        timeouts.background(1_000)
        timeouts.foreground()
        assertNull(timeouts.expiredAt(31_000))
        timeouts.background(32_000)
        assertEquals(62_000L, timeouts.nextDeadline)
        timeouts.foreground()
        assertEquals(300_100L, timeouts.nextDeadline)
    }

    @Test
    fun inactivityWinsWhenItFallsBeforeOrAtTheBackgroundDeadline() {
        for (stop in listOf(270_100L, 270_101L)) {
            val session = SessionTimeouts(grantedAt = 100)
            session.background(stop)
            assertNull(session.expiredAt(300_099))
            assertEquals(LockReason.Inactivity, session.expiredAt(300_100))
            assertEquals(LockReason.Inactivity, session.expiredAt(400_000))
        }
    }
}
