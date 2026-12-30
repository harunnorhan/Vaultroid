package io.github.harunnorhan.vaultroid.core.database

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.harunnorhan.vaultroid.core.database.mapper.prepared
import io.github.harunnorhan.vaultroid.core.database.repository.RoomTransferRepository
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Failure
import io.github.harunnorhan.vaultroid.core.domain.banking.ConfirmationMode.New
import io.github.harunnorhan.vaultroid.core.domain.banking.ConfirmationMode.ResumePrepared
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferFailure
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferStatus
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TransferRecoveryTest {
    @Test
    fun interruptedBetweenCommitsRequiresExplicitResumeAcrossReopen() = ledgerTest {
        val request = command()
        var preparedChecks = 0
        grant.admission = {
            if (db.operations().find(provider, owner, request.operationId.value)?.operation?.status == "PREPARED") {
                // First observed before the preparation commit, then after the execution re-read.
                if (++preparedChecks == 2) throw CancellationException("Execution interrupted")
            }
            true
        }
        cancelled { repository().confirm(request, New) }
        reopen()
        val fresh = repository(LedgerGrant())
        val pending = fresh.operation(request.operationId).verified()
        assertEquals(TransferStatus.Prepared, pending.status)
        assertEquals(pending, fresh.confirm(request, New).verified())
        val conflict = request.copy(amount = command(1).amount)
        assertEquals(TransferFailure.IdempotencyConflict, fresh.confirm(conflict, ResumePrepared).verified())
        assertEquals(9, history().size)
        fresh.confirm(request, ResumePrepared).verified()
        assertEquals(TransferStatus.Succeeded, fresh.operation(request.operationId).verified().status)
        assertEquals(11, history().size)
    }

    @Test
    fun invalidatedBeforeFinalAdmissionRollsBackEvenAfterWritingBothLegs() = ledgerTest {
        val request = command()
        grant.admission = {
            if (db.operations().find(provider, owner, request.operationId.value)?.operation?.status == "SUCCEEDED") {
                grant.current = false
            }
            grant.current
        }
        cancelled { repository().confirm(request, New) }
        reopen()
        assertEquals(TransferStatus.Prepared, repository(LedgerGrant()).operation(request.operationId).verified().status)
        assertEquals(seed.accounts.toSet(), accounts().values.toSet())
        assertEquals(9, history().size)
    }

    @Test
    fun revocationAfterFinalDecisionMayCommitTheWholeLedgerButCannotPublishAnObsoleteResult() = ledgerTest {
        val request = command()
        val decided = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()
        grant.admission = {
            val allowed = grant.current
            if (db.operations().find(provider, owner, request.operationId.value)?.operation?.status == "SUCCEEDED") {
                // Linearized on the authority, cancellation watcher has not yet been dispatched.
                decided.complete(Unit)
                finish.await()
            }
            allowed
        }
        coroutineScope {
            val job = async { repository().confirm(request, New) }
            decided.await()
            grant.current = false
            finish.complete(Unit)
            cancelled { job.await() }
        }
        reopen()
        val fresh = repository(LedgerGrant())
        val verified = fresh.operation(request.operationId).verified()
        assertEquals(TransferStatus.Succeeded, verified.status)
        assertEquals(verified, fresh.confirm(request, New).verified())
        assertEquals(11, history().size)
        assertEquals(62_000L, accounts().getValue(from).bookedBalance.minorUnits)
        assertEquals(65_000L, accounts().getValue(to).bookedBalance.minorUnits)
    }

    @Test
    fun lostDeliveryKeepsImmutableReceiptAcrossReopenAndRenaming() = ledgerTest {
        val request = command()
        val guard = BankingWriteGuard(grant) { committed ->
            committed()
            throw CancellationException("Delivery lost")
        }
        cancelled { RoomTransferRepository(guard) { db }.confirm(request, New) }
        reopen()
        val result = repository().operation(request.operationId).verified()
        sql.execSQL("UPDATE accounts SET label='Renamed'")
        reopen()
        val receipt = requireNotNull(repository().operation(request.operationId).verified().receipt)
        assertEquals("Everyday", receipt.sourceLabel)
        assertEquals("Savings", receipt.destinationLabel)
        assertEquals(result.receipt, receipt)
        assertEquals(result, execute(request))
        assertEquals(11, history().size)
    }

    @Test
    fun boundedRecoveryCursorUsesCreationNanosThenCanonicalIdAndCannotWidenScope() = ledgerTest {
        val rows = List(11) { index ->
            val timestamp = Instant.ofEpochSecond(10, (index % 3).toLong())
            command().prepared(provider, owner, timestamp)
        }
        rows.forEach { db.operations().insert(it) }
        val expected = rows.sortedWith(compareByDescending<io.github.harunnorhan.vaultroid.core.database.entity.TransferOperationEntity> {
            it.createdNanos
        }.thenByDescending { it.operationId })
        val repo = repository()
        val first = repo.operations(limit = 5).verified()
        val next = repo.operations(first.last().command.operationId, 5).verified()
        val last = repo.operations(next.last().command.operationId, 5).verified()
        assertEquals(expected.map { it.operationId }, (first + next + last).map { it.command.operationId.value })
        assertTrue(repo.operations(last.single().command.operationId).verified().isEmpty())
        assertEquals(Failure.NotFound, repo.operations(command().operationId))
        assertEquals(9, history().size)
    }

    private suspend fun cancelled(block: suspend () -> Unit) {
        try {
            block()
            fail("Expected cancellation")
        } catch (_: CancellationException) {
            // No financial result can be inferred from this exception.
        }
    }
}
