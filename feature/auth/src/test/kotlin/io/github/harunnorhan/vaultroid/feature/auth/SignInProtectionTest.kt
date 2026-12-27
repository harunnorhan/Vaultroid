package io.github.harunnorhan.vaultroid.feature.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class SignInProtectionTest {
    // Equal but distinct instances must never satisfy the decor's identity checks.
    private data class Token(val id: Int)

    private val owner = Token(1)
    private val root = Token(2)
    private var currentOwner: Token? = owner
    private var attachedRoot: Token? = root
    private val events = mutableListOf<String>()
    private var releases = 0

    private fun complete(
        accepted: Boolean = true,
        canDraw: Boolean = true,
        valid: Boolean = true,
        signaled: Boolean = true,
        latch: Long = 20,
        signal: Long = 30,
        failAt: String? = null,
    ) {
        fun observe(event: String) {
            events += event
            if (event == failAt) error("Unavailable observation")
        }

        fun <T> read(event: String, value: T): T {
            observe(event)
            return value
        }

        releaseIfConfirmed(
            accepted = accepted,
            stillOwned = {
                observe("owner")
                ownsVisibleSurface(
                    owner = owner,
                    currentOwner = currentOwner,
                    root = root,
                    attachedRoot = { read("root", attachedRoot) },
                    canDraw = { read("drawable", canDraw) },
                )
            },
            presentFence = {
                observe("open")
                AutoCloseable { observe("close") }
            },
            confirm = {
                observe("valid")
                confirmsPresentation(
                    requestedAt = 10,
                    valid = valid,
                    awaitNow = { read("wait", signaled) },
                    latchTime = { read("latch", latch) },
                    signalTime = { read("signal", signal) },
                    now = { read("now", 40L) },
                )
            },
        ) {
            observe("release")
            currentOwner = null
            releases++
        }
    }

    @Test
    fun confirmedPresentationClosesFenceBeforeReleasingExactlyOnce() {
        complete()
        assertEquals(
            listOf(
                "owner", "root", "drawable", "open", "valid", "wait", "latch",
                // Kotlin evaluates the range on the right of `in` before its element.
                "latch", "now", "signal", "close", "release",
            ),
            events,
        )
        events.clear()
        complete()
        assertEquals(listOf("owner"), events)
        assertEquals(1, releases)
    }

    @Test
    fun requestLatchSignalAndObservationBoundariesAreInclusive() {
        complete(latch = 10, signal = 10)
        assertEquals(1, releases)
        currentOwner = owner
        complete(latch = 40, signal = 40)
        assertEquals(2, releases)
    }

    @Test
    fun rejectedTransactionDoesNotInspectTheWindowOrFence() {
        complete(accepted = false)
        assertRetained()
        assertEquals(emptyList<String>(), events)
    }

    @Test
    fun replacementDisarmsPendingCompletionEvenIfEvidenceWouldBeValid() {
        currentOwner = null
        complete()
        assertEquals(listOf("owner"), events)
        assertEquals(0, releases)
        assertNull(currentOwner)
    }

    @Test
    fun staleCompletionCannotConsumeAnEqualButDifferentOwner() {
        val replacement = owner.copy()
        currentOwner = replacement
        complete()
        assertEquals(listOf("owner"), events)
        assertEquals(0, releases)
        assertSame(replacement, currentOwner)
    }

    @Test
    fun detachedOrReplacedRootStopsBeforeDrawabilityAndFenceAccess() {
        for (unavailable in listOf(null, root.copy())) {
            attachedRoot = unavailable
            events.clear()
            complete()
            assertRetained()
            assertEquals(listOf("owner", "root"), events)
        }
    }

    @Test
    fun hiddenOrUnacceleratedWindowDoesNotOpenFence() {
        complete(canDraw = false)
        assertRetained()
        assertEquals(listOf("owner", "root", "drawable"), events)
    }

    @Test
    fun invalidFenceCannotAuthorizeReleaseEvenWhenWaitWouldSucceed() {
        complete(valid = false, signaled = true)
        assertRetained()
        assertEquals(listOf("open", "valid", "close"), events.drop(3))
    }

    @Test
    fun unsuccessfulImmediateWaitDoesNotReadTimestampsOrRetry() {
        complete(signaled = false)
        assertRetained()
        assertEquals(listOf("open", "valid", "wait", "close"), events.drop(3))
    }

    @Test
    fun oldLatchStopsBeforeReadingSignalTime() {
        complete(latch = 9)
        assertRetained()
        assertEquals(listOf("open", "valid", "wait", "latch", "close"), events.drop(3))
    }

    @Test
    fun invalidPendingEarlyAndFutureSignalTimesRetainProtection() {
        for (signal in listOf(-1L, Long.MAX_VALUE, 19L, 41L)) {
            events.clear()
            complete(signal = signal)
            assertRetained()
            assertEquals("close", events.last())
        }
    }

    @Test
    fun failuresOpeningReadingOrClosingFenceCannotReleaseProtection() {
        for (failure in listOf("open", "valid", "wait", "latch", "signal", "now", "close")) {
            events.clear()
            complete(failAt = failure)
            assertRetained()
            assertEquals(if (failure == "open") 0 else 1, events.count { it == "close" })
            assertEquals(1, events.count { it == failure })
        }
    }

    private fun assertRetained() {
        assertEquals(0, releases)
        assertSame(owner, currentOwner)
    }
}
