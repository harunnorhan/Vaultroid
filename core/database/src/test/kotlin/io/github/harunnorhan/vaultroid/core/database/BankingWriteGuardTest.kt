package io.github.harunnorhan.vaultroid.core.database

import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Failure
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BankingWriteGuardTest {
    private val revoked = CompletableDeferred<Unit>()
    private var foreground = true
    private var expired = false
    private val grant = object : BankingSessionAccess.WriteGrant {
        override val provider = "demo"
        override val ownerId = "synthetic"
        override suspend fun isCurrent() = !revoked.isCompleted && !expired
        override suspend fun canWrite() = foreground && isCurrent()
        override suspend fun awaitInvalidation() = revoked.await()
    }

    @Test
    fun backgroundAndExpiredGrantsNeverEnterTheWriter() = runTest {
        val guard = BankingWriteGuard(grant) { error("Writer must not be acquired") }
        foreground = false
        assertEquals(Failure.Forbidden, guard.write<Int> { error("Admitted") })
        expired = true
        assertEquals(Failure.Unauthorized, guard.write<Int> { error("Admitted") })
    }

    @Test
    fun queuedAttemptRechecksForegroundAndRejectsRevokedWork() = runTest {
        val barrier = CompletableDeferred<Unit>()
        val guard = BankingWriteGuard(grant) { block -> barrier.await(); block() }
        var refused = false
        val queued = launch {
            refused = guard.write<Unit> { error("Obsolete admission") } == Failure.Forbidden
        }
        runCurrent()
        foreground = false
        barrier.complete(Unit)
        queued.join()
        assertTrue(refused)
        foreground = true
        val held = CompletableDeferred<Unit>()
        val attempt = launch { guard.write { held.await(); error("Obsolete result") } }
        runCurrent()
        revoked.complete(Unit)
        attempt.join()
        assertTrue(attempt.isCancelled)
    }

    @Test
    fun backgroundingAfterCommitWithholdsOutcomeWithoutUndoingCommit() = runTest {
        var committed = false
        val guard = BankingWriteGuard(grant) { block ->
            block()
            committed = true
            foreground = false
        }
        assertEquals(Failure.Forbidden, guard.write { it.admit() })
        assertTrue(committed)
    }

    @Test
    fun lostDeliveryCannotPublishAnAlreadyCommittedValue() = runTest {
        var committed = false
        var delivered = false
        val guard = BankingWriteGuard(grant) { block ->
            block()
            committed = true
            expired = true
        }
        val attempt = launch {
            guard.write { it.admit() }
            delivered = true
        }
        attempt.join()
        assertTrue(attempt.isCancelled && committed)
        assertFalse(delivered)
    }

    @Test
    fun markerFailureBlocksNewReadersAndOldWorkerCannotRecreateMarker() = runTest {
        var broken = true
        val events = mutableListOf<String>()
        val partitions = DemoPartitions(this, { _, ticket ->
            if (broken) throw IOException()
            events.add("marked")
            ticket
        }) { _, _ -> events.add("deleted") }
        partitions.acquire(grant.ownerId, grant)
        partitions.access(grant, {}) {}
        partitions.release(grant.ownerId, grant, true)
        partitions.acquire(grant.ownerId, grant)
        assertFalse(partitions.writable(grant))
        val reads = BankingReadGuard({ grant }) { partitions.access(grant, { events.add("seeded") }) {} }
        assertEquals(Failure.Unavailable, reads.read<Int> { error("Read before cleanup") })
        broken = false
        partitions.access(grant, { events.add("seeded") }) {}
        runCurrent()
        assertEquals(listOf("marked", "deleted", "seeded"), events)
    }

    @Test
    fun logoutRegistersImmediatelyButMarkerWaitsForAdmittedWriter() = runTest {
        val events = mutableListOf<String>()
        val finish = CompletableDeferred<Unit>()
        val partitions = DemoPartitions(this, { _, ticket -> events.add("marked"); ticket }) { _, _ ->
            events.add("deleted")
        }
        partitions.acquire(grant.ownerId, grant)
        val write = launch {
            partitions.access(grant, {}) {
                events.add("admitted")
                finish.await()
                events.add("committed")
            }
        }
        runCurrent()
        partitions.release(grant.ownerId, grant, true)
        runCurrent()
        assertFalse(partitions.writable(grant))
        assertEquals(listOf("admitted"), events)
        finish.complete(Unit)
        write.join()
        runCurrent()
        assertEquals(listOf("admitted", "committed", "marked", "deleted"), events)
    }
}
