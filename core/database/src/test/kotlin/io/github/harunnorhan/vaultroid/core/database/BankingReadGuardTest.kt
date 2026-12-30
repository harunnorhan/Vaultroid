package io.github.harunnorhan.vaultroid.core.database

import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Failure
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Success
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

internal class TestGrant(
    override val ownerId: String = "owner",
    override val provider: String = "demo",
) : BankingSessionAccess.Grant {
    val ended = CompletableDeferred<Unit>()
    var expired = false
    override suspend fun isCurrent() = !expired && !ended.isCompleted
    override suspend fun awaitInvalidation() = ended.await()
}

@OptIn(ExperimentalCoroutinesApi::class)
class BankingReadGuardTest {
    private var active = TestGrant()
    private val guard = BankingReadGuard({ active }) {}

    @Test
    fun deferredCollectionNeverInheritsAnotherGrantForTheSameOwner() = runTest {
        val observation = guard.observe<Int>({ flowOf(Unit) }) { error("Unexpected read") }
        active.ended.complete(Unit)
        active = TestGrant()
        assertEquals(Failure.Unauthorized, observation.first())
    }

    @Test
    fun revokeCancelsAnIdleObserverAndItCannotResume() = runTest {
        val changes = MutableSharedFlow<Unit>()
        var deliveries = 0
        val observer = launch { guard.observe({ changes }) { Success(1) }.collect { deliveries++ } }
        runCurrent()
        changes.emit(Unit)
        runCurrent()
        assertEquals(1, deliveries)
        active.ended.complete(Unit)
        active = TestGrant()
        observer.join()
        assertTrue(observer.isCancelled)
        assertEquals(0, changes.subscriptionCount.value)
        changes.emit(Unit)
        assertEquals(1, deliveries)
    }

    @Test
    fun cancellationAndLateFailureCannotCrossGrantBoundaries() = runTest {
        for (lateFailure in listOf(false, true)) {
            val finish = CompletableDeferred<Unit>()
            var delivered = false
            val read = launch {
                guard.read {
                    withContext(NonCancellable) { finish.await() }
                    if (lateFailure) throw IOException()
                    Success(1)
                }
                delivered = true
            }
            runCurrent()
            active.ended.complete(Unit)
            active = TestGrant()
            runCurrent()
            finish.complete(Unit)
            read.join()
            assertTrue(read.isCancelled)
            assertFalse(delivered)
        }
    }

    @Test
    fun expiryWhileReadingSuppressesDeliveryEvenBeforeAnInvalidationSignal() = runTest {
        var delivered = false
        val read = launch {
            guard.observe({ flowOf(Unit) }) {
                active.expired = true
                Success(1)
            }.collect { delivered = true }
        }
        read.join()
        assertFalse(delivered)
        assertTrue(read.isCancelled)
    }

    @Test
    fun invalidationDuringInitializationCancelsTheWork() = runTest {
        var stopped = false
        val pending = BankingReadGuard({ active }) {
            try {
                awaitCancellation()
            } finally {
                stopped = true
            }
        }
        val read = launch { pending.read<Int> { error("Read after invalidation") } }
        runCurrent()
        active.ended.complete(Unit)
        read.join()
        assertTrue(stopped)
        assertTrue(read.isCancelled)
    }

    @Test
    fun reauthenticationDrainsPendingResetBeforeSeedAndOldWorkerBecomesHarmless() = runTest {
        val events = mutableListOf<String>()
        val partitions = DemoPartitions(this, { _, ticket -> ticket }) { _, _ -> events.add("delete") }
        partitions.acquire(active.ownerId, active)
        partitions.release(active.ownerId, active, logout = true)
        partitions.acquire(active.ownerId, active)
        partitions.access(active, { events.add("seed") }) {}
        runCurrent()
        partitions.access(active, { error("Already initialized") }) {}
        assertEquals(listOf("delete", "seed"), events)
    }

    @Test
    fun newReadWaitsForAnInFlightDeleteAndOtherConsumersPreventIt() = runTest {
        val finish = CompletableDeferred<Unit>()
        var attempts = 0
        val partitions = DemoPartitions(this, { _, ticket -> ticket }) { _, _ ->
            attempts++
            finish.await()
        }
        val peer = Any()
        partitions.acquire(active.ownerId, active)
        partitions.acquire(active.ownerId, peer)
        partitions.release(active.ownerId, active, logout = true)
        runCurrent()
        assertEquals(0, attempts)
        partitions.release(active.ownerId, peer, logout = false)
        runCurrent()
        assertEquals(1, attempts)
        partitions.acquire(active.ownerId, active)
        var seeded = false
        val read = launch { partitions.access(active, { seeded = true }) {} }
        runCurrent()
        assertFalse(seeded)
        finish.complete(Unit)
        read.join()
        assertTrue(seeded)
        assertEquals(1, attempts)
    }

    @Test
    fun failedCleanupBlocksSeedingUntilASeparateSuccessfulRetry() = runTest {
        var attempts = 0
        val partitions = DemoPartitions(this, { _, ticket -> ticket }) { _, _ ->
            if (++attempts <= 2) throw IOException()
        }
        partitions.acquire(active.ownerId, active)
        partitions.release(active.ownerId, active, logout = true)
        runCurrent()
        assertEquals(1, attempts)
        partitions.acquire(active.ownerId, active)
        var seeded = false
        val guarded = BankingReadGuard({ active }) { grant ->
            partitions.access(grant, { seeded = true }) {}
        }
        assertEquals(Failure.Unavailable, guarded.read<Int> { error("Read without cleanup") })
        assertFalse(seeded)
        runCurrent()
        assertEquals(2, attempts)
        assertEquals(Success(1), guarded.read { Success(1) })
        assertTrue(seeded)
        assertEquals(3, attempts)
    }
}
