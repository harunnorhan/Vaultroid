package io.github.harunnorhan.vaultroid.core.database

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.harunnorhan.vaultroid.core.database.demo.DemoCardFixtures
import io.github.harunnorhan.vaultroid.core.database.mapper.toEntity
import io.github.harunnorhan.vaultroid.core.domain.auth.DemoIdentity
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Failure
import io.github.harunnorhan.vaultroid.core.domain.banking.CardId
import io.github.harunnorhan.vaultroid.core.domain.banking.CardStatus.Active
import io.github.harunnorhan.vaultroid.core.domain.banking.CardStatus.Frozen
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CardRecoveryTest {
    private val id = CardId("dc-01")
    private val identity = DemoIdentity(DemoCardFixtures.OWNER)

    @Test
    fun coldProcessRequiresAnExplicitDecisionEvenWhenStatusReturnsToItsSeedBeforeInterruptedLogout() = ledgerTest {
        val scope = CoroutineScope(Job())
        val initial = DemoBankingStore(lazyOf(db), scope)
        val first = initial.acquire()
        assertEquals(LedgerAccess.Ready, initial.openLedger(first, false))
        initial.cards(first).setCardStatus(id, Frozen, 0).verified()
        reopen()
        val next = DemoBankingStore(lazyOf(db), scope)
        val second = next.acquire()
        assertEquals(LedgerAccess.DecisionRequired, next.openLedger(second, false))
        val repo = next.cards(second)
        assertEquals(Failure.Unavailable, repo.getCard(id))
        assertEquals(Failure.Unavailable, repo.observeCards().first())
        assertEquals(Failure.Forbidden, repo.setCardStatus(id, Active, 1))
        assertEquals(LedgerAccess.Ready, next.openLedger(second, true))
        assertEquals(Frozen, repo.getCard(id).verified().status)
        val restored = repo.setCardStatus(id, Active, 1).verified().card
        assertEquals(2L, restored.revision)
        // Simulate the process losing its cleanup worker before the marker can be persisted.
        scope.cancel()
        next.release(second, logout = true)
        assertNull(db.resets().ticket(provider, owner))
        assertFalse(db.operations().exists(provider, owner))
        reopen()
        coroutineScope {
            val fresh = DemoBankingStore(lazyOf(db), this)
            val third = fresh.acquire()
            assertEquals(LedgerAccess.DecisionRequired, fresh.openLedger(third, false))
            assertEquals(LedgerAccess.Ready, fresh.openLedger(third, true))
            assertEquals(restored, fresh.cards(third).getCard(id).verified())
        }
    }

    @Test
    fun lockKeepsTheCardAndLogoutBlocksPeersUntilVerifiedScopedCleanup() = ledgerTest {
        val otherScopes = listOf("demo" to "other", "other" to owner)
        for ((p, o) in otherScopes) {
            db.accounts().insertAll(listOf(seed.accounts.first().copy(ownerId = o).toEntity(p)))
            db.cards().insertAll(listOf(DemoCardFixtures.cards.first().copy(provider = p, ownerId = o)))
        }
        coroutineScope {
            val store = DemoBankingStore(lazyOf(db), this)
            val first = store.acquire()
            assertEquals(LedgerAccess.Ready, store.openLedger(first, false))
            val original = store.cards(first)
            val previous = original.observeCards()
            val saved = original.setCardStatus(id, Frozen, 0).verified().card
            store.release(first, logout = false)
            val unlocked = store.acquire()
            assertEquals(Failure.Unauthorized, previous.first())
            assertEquals(saved, store.cards(unlocked).getCard(id).verified())
            val peer = store.acquire()
            store.release(unlocked, logout = true)
            val fresh = store.acquire()
            assertEquals(LedgerAccess.Unavailable, store.openLedger(fresh, true))
            assertEquals(Failure.Forbidden, store.cards(peer).setCardStatus(id, Active, 1))
            assertNotNull(db.resets().ticket(provider, owner))
            assertEquals(0, db.cards().deleteMarked(provider, owner, "wrong-ticket"))
            assertEquals(saved, store.cards(peer).getCard(id).verified())
            store.release(peer, logout = false)
            assertEquals(LedgerAccess.Ready, store.openLedger(fresh, false))
            assertEquals(0L, store.cards(fresh).getCard(id).verified().revision)
            assertEquals(Failure.Unauthorized, original.setCardStatus(id, Frozen, 0))
            assertNull(db.resets().ticket(provider, owner))
            for ((p, o) in otherScopes) assertTrue(db.cards().exists(p, o))
        }
    }

    @Test
    fun failedCleanupRetainsTicketAndAllRowsUntilNextSuccessfulOpen() = ledgerTest {
        execute(command())
        cardRepository().setCardStatus(id, Frozen, 0).verified()
        coroutineScope {
            val store = DemoBankingStore(lazyOf(db), this)
            val current = store.acquire()
            assertEquals(LedgerAccess.Ready, store.openLedger(current, true))
            sql.execSQL("CREATE TEMP TRIGGER fail_card_reset BEFORE DELETE ON cards BEGIN SELECT RAISE(ABORT,'test'); END")
            store.release(current, logout = true)
            coroutineContext[Job]!!.children.toList().joinAll()
            assertNotNull(db.resets().ticket(provider, owner))
            assertTrue(db.operations().exists(provider, owner))
            assertTrue(db.cards().exists(provider, owner))
            assertEquals(11, history().size)
            assertEquals(LedgerAccess.Unavailable, store.openLedger(store.acquire(), true))
        }
        reopen()
        coroutineScope {
            val store = DemoBankingStore(lazyOf(db), this)
            val fresh = store.acquire()
            assertEquals(LedgerAccess.Ready, store.openLedger(fresh, false))
            assertNull(db.resets().ticket(provider, owner))
            assertFalse(db.operations().exists(provider, owner))
            assertEquals(9, history().size)
            assertEquals(0L, store.cards(fresh).getCard(id).verified().revision)
        }
    }

    @Test
    fun logoutDuringMutationRevokesAdmissionAndSerializesResetBeforeReseeding() = ledgerTest {
        coroutineScope {
            val store = DemoBankingStore(lazyOf(db), this)
            val current = store.acquire()
            assertEquals(LedgerAccess.Ready, store.openLedger(current, false))
            val writing = CompletableDeferred<Unit>()
            current.admission = {
                if (db.cards().find(provider, owner, id.value)?.card?.revision == 1L) {
                    writing.complete(Unit)
                    current.ended.await()
                }
                current.current
            }
            val request = launch { store.cards(current).setCardStatus(id, Frozen, 0) }
            writing.await()
            store.release(current, logout = true)
            val fresh = store.acquire()
            assertEquals(LedgerAccess.Ready, store.openLedger(fresh, false))
            request.join()
            assertTrue(request.isCancelled)
            assertEquals(Failure.Unauthorized, store.cards(current).setCardStatus(id, Frozen, 0))
            assertEquals(0L, store.cards(fresh).getCard(id).verified().revision)
            assertNull(db.resets().ticket(provider, owner))
        }
    }

    @Test
    fun corruptedRevisionOrPartialCardSetBlocksReuseEvenOnExplicitContinuation() = ledgerTest {
        coroutineScope {
            val store = DemoBankingStore(lazyOf(db), this)
            val current = store.acquire()
            sql.execSQL("UPDATE cards SET revision=0.5")
            assertEquals(LedgerAccess.Unavailable, store.openLedger(current, false))
            sql.execSQL("UPDATE cards SET revision=0")
            sql.execSQL("DELETE FROM cards WHERE cardId='dc-02'")
            assertEquals(LedgerAccess.Unavailable, store.openLedger(current, true))
            assertEquals(1, db.cards().list(provider, owner).size)
        }
    }

    private fun DemoBankingStore.acquire() = LedgerGrant().also { onGranted(identity, it) }

    private fun DemoBankingStore.release(grant: LedgerGrant, logout: Boolean) {
        grant.current = false
        grant.ended.complete(Unit)
        onReleased(identity, grant, logout)
    }
}
