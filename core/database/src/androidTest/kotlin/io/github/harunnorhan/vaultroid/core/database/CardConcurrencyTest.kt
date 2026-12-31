package io.github.harunnorhan.vaultroid.core.database

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Failure
import io.github.harunnorhan.vaultroid.core.domain.banking.CardId
import io.github.harunnorhan.vaultroid.core.domain.banking.CardStatus.Active
import io.github.harunnorhan.vaultroid.core.domain.banking.CardStatus.Frozen
import io.github.harunnorhan.vaultroid.core.domain.banking.CardStatusDecision.Outcome
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CardConcurrencyTest {
    private val id = CardId("dc-01")

    @Test
    fun independentConnectionsSerializeDuplicatesAndRejectAnObsoleteFreezeAfterUnfreeze() = ledgerTest {
        val second = VaultroidDatabase.open(context, name)
        try {
            val a = cardRepository()
            val b = cardRepository(database = second)
            assertEquals(Active, b.getCard(id).verified().status)
            val results = coroutineScope {
                val start = CompletableDeferred<Unit>()
                val requests = listOf(a, b).map { repo ->
                    async(Dispatchers.IO) { start.await(); repo.setCardStatus(id, Frozen, 0).verified() }
                }
                start.complete(Unit)
                requests.awaitAll()
            }
            assertEquals(setOf(Outcome.Applied, Outcome.AlreadyAtTarget), results.map { it.outcome }.toSet())
            assertEquals(results.first().card, results.last().card)
            assertEquals(1L, results.first().card.revision)

            // Both possible orderings of an obsolete freeze racing the reviewed unfreeze leave it Active.
            coroutineScope {
                val start = CompletableDeferred<Unit>()
                val old = async(Dispatchers.IO) { start.await(); a.setCardStatus(id, Frozen, 0).verified() }
                val latest = async(Dispatchers.IO) { start.await(); b.setCardStatus(id, Active, 1).verified() }
                start.complete(Unit)
                assertEquals(Outcome.Applied, latest.await().outcome)
                assertTrue(old.await().outcome in setOf(Outcome.AlreadyAtTarget, Outcome.StaleRevision))
            }
            val stale = a.setCardStatus(id, Frozen, 0).verified()
            assertEquals(Outcome.StaleRevision, stale.outcome)
            assertEquals(Active, stale.card.status)
            assertEquals(2L, stale.card.revision)
            assertEquals(stale.card, b.getCard(id).verified())
        } finally {
            second.close()
        }
    }

    @Test
    fun queuedRevocationPreventsAdmissionAndFinalDenialRollsBackTheChange() = ledgerTest {
        val queued = LedgerGrant()
        val guard = BankingWriteGuard(queued) { write -> queued.current = false; write() }
        expectCancellation { cardRepository(queued, writer = guard).setCardStatus(id, Frozen, 0) }
        assertEquals(Active, cardRepository().getCard(id).verified().status)
        grant.admission = { db.cards().find(provider, owner, id.value)?.card?.revision == 0L }
        assertEquals(Failure.Forbidden, cardRepository().setCardStatus(id, Frozen, 0))
        reopen()
        assertEquals(0L, cardRepository().getCard(id).verified().revision)
    }

    @Test
    fun revocationAfterFinalDecisionSuppressesDeliveryButDoesNotUndoCommit() = ledgerTest {
        grant.admission = {
            val authorized = grant.current
            // The authority just made its last decision and the invalidation watcher has not run yet.
            if (db.cards().find(provider, owner, id.value)?.card?.revision == 1L) grant.current = false
            authorized
        }
        expectCancellation { cardRepository().setCardStatus(id, Frozen, 0) }
        reopen()
        assertEquals(Failure.Unauthorized, cardRepository().getCard(id))
        val saved = cardRepository(LedgerGrant()).getCard(id).verified()
        assertEquals(Frozen, saved.status)
        assertEquals(1L, saved.revision)
    }

    @Test
    fun lostDeliveryReconcilesTheCommittedRowAndInconsistentReadbackRollsBack() = ledgerTest {
        val lost = BankingWriteGuard(grant) { write -> write(); throw IOException() }
        assertEquals(Failure.Unavailable, cardRepository(writer = lost).setCardStatus(id, Frozen, 0))
        val repo = cardRepository()
        val saved = repo.getCard(id).verified()
        assertEquals(Frozen, saved.status)
        assertEquals(1L, saved.revision)
        sql.execSQL("""
            CREATE TEMP TRIGGER interfere AFTER UPDATE OF status ON cards
            BEGIN UPDATE cards SET updatedSeconds=updatedSeconds+1 WHERE cardId=NEW.cardId; END
        """)
        assertEquals(Failure.InvalidData, repo.setCardStatus(id, Active, 1))
        assertEquals(saved, repo.getCard(id).verified())
    }

    private suspend fun expectCancellation(block: suspend () -> Unit) {
        try {
            block()
            fail("Obsolete status was delivered")
        } catch (_: CancellationException) {
            // The fresh authorized lookup is the authority on commit.
        }
    }
}
