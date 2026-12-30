package io.github.harunnorhan.vaultroid.core.database

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.harunnorhan.vaultroid.core.domain.banking.ConfirmationMode.New
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferFailure
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferOperation
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferStatus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TransferConcurrencyTest {
    @Test
    fun concurrentDuplicatesAcrossIndependentRoomConnectionsCanBookOnlyOnePair() = ledgerTest {
        val request = command()
        val second = VaultroidDatabase.open(context, name)
        try {
            val a = repository()
            val b = repository(database = second)
            assertTrue(b.operations().verified().isEmpty())
            val results = race(10) { (if (it % 2 == 0) a else b).confirm(request, New).verified() }
            val authoritative = a.operation(request.operationId).verified()
            assertEquals(TransferStatus.Succeeded, authoritative.status)
            assertTrue(results.contains(authoritative))
            // A duplicate can observe PREPARED between the two separately committed transactions.
            assertTrue(results.all { it == authoritative || (it is TransferOperation && it.status == TransferStatus.Prepared) })
            assertEquals(authoritative, b.confirm(request, New).verified())
            assertEquals(TransferFailure.IdempotencyConflict, a.confirm(request.copy(amount = command(1).amount), New).verified())
            assertEquals(TransferFailure.IdempotencyConflict, b.confirm(request.copy(destination = from, source = to), New).verified())
            assertEquals(11, history().size)
            assertEquals(62_000L, accounts().getValue(from).bookedBalance.minorUnits)
        } finally {
            second.close()
        }
    }

    @Test
    fun independentRequestsCannotOverdrawUnderContention() = ledgerTest {
        val results = race(8) { execute(command(50_000)) }
        assertEquals(1, results.count { it.status == TransferStatus.Succeeded })
        assertEquals(7, results.count {
            it.status == TransferStatus.Rejected && it.failure == TransferFailure.InsufficientBookedFunds
        })
        assertEquals(8, results.map { it.command.operationId }.distinct().size)
        assertEquals(results.toSet(), repository().operations().verified().toSet())
        for (result in results) assertEquals(result, execute(result.command))
        val source = accounts().getValue(from)
        assertEquals(37_000L, source.bookedBalance.minorUnits)
        assertEquals(35_000L, source.availableBalance?.minorUnits)
        assertEquals(11, history().size)
    }

    @Test
    fun concurrentDistinctRequestsPreserveEveryUpdate() = ledgerTest {
        val results = race(12) { execute(command(1_000)) }
        assertTrue(results.all { it.status == TransferStatus.Succeeded })
        assertEquals(12, results.map { it.command.operationId }.distinct().size)
        assertEquals(75_000L, accounts().getValue(from).bookedBalance.minorUnits)
        assertEquals(52_000L, accounts().getValue(to).bookedBalance.minorUnits)
        assertEquals(33, history().size)
    }

    // Each request has a separate repository and no shared application mutex.
    private suspend fun <T> race(count: Int, block: suspend (Int) -> T): List<T> = coroutineScope {
        val start = CompletableDeferred<Unit>()
        val jobs = List(count) { index -> async(Dispatchers.IO) { start.await(); block(index) } }
        start.complete(Unit)
        jobs.awaitAll()
    }
}
