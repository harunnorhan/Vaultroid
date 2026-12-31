package io.github.harunnorhan.vaultroid.core.database

import androidx.room.withTransaction
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.harunnorhan.vaultroid.core.database.demo.DemoDataInitializer
import io.github.harunnorhan.vaultroid.core.database.repository.RoomCardRepository
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Failure
import io.github.harunnorhan.vaultroid.core.domain.banking.CardId
import io.github.harunnorhan.vaultroid.core.domain.banking.CardStatus.Active
import io.github.harunnorhan.vaultroid.core.domain.banking.CardStatus.Frozen
import io.github.harunnorhan.vaultroid.core.domain.banking.CardStatusDecision.Outcome
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.produceIn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

internal fun TransferFixture.cardRepository(
    access: LedgerGrant = grant,
    database: VaultroidDatabase = db,
    writer: BankingWriteGuard = BankingWriteGuard(access),
) = RoomCardRepository(BankingReadGuard({ access }) {}, writer) { database }

@RunWith(AndroidJUnit4::class)
class CardRepositoryTest {
    private val id = CardId("dc-01")

    @Test
    fun scopedCardsSurviveInitializationAndReopenWithoutAnyFinancialChanges() = ledgerTest {
        execute(command())
        val ledger = sql.snapshotLedger()
        val cards = cardRepository()
        val original = cards.observeCards().first().verified()
        assertEquals(listOf("dc-01", "dc-02"), original.map { it.id.value })
        assertEquals(listOf("everyday", "travel"), original.map { it.account.id.value })
        assertEquals(listOf("TRY", "EUR"), original.map { it.account.currency.name })
        assertEquals(accounts().getValue(from), original.first().account)
        val frozen = cards.setCardStatus(id, Frozen, 0).verified().card
        assertEquals(Frozen, frozen.status)
        assertEquals(1L, frozen.revision)
        DemoDataInitializer(db).initialize(grant)
        reopen()
        val fresh = cardRepository()
        assertEquals(frozen, fresh.getCard(id).verified())
        val duplicate = fresh.setCardStatus(id, Frozen, 0).verified()
        assertEquals(Outcome.AlreadyAtTarget, duplicate.outcome)
        assertEquals(frozen, duplicate.card)
        val restored = fresh.setCardStatus(id, Active, 1).verified().card
        reopen()
        assertEquals(2L, restored.revision)
        assertEquals(Active, restored.status)
        assertEquals(listOf(restored, original.last()), cardRepository().observeCards().first().verified())
        assertTrue(ledger == sql.snapshotLedger())
    }

    @Test
    fun oneObservationTracksCardAndAccountChangesAndMissingCardsCannotBeRecreatedByWrites() = ledgerTest {
        val repo = cardRepository()
        coroutineScope {
            val snapshots = repo.observeCards().produceIn(this)
            try {
                assertEquals(2, snapshots.receive().verified().size)
                val saved = repo.setCardStatus(id, Frozen, 0).verified().card
                assertEquals(saved, snapshots.receive().verified().first())
                db.withTransaction { sql.execSQL("UPDATE accounts SET label='Changed' WHERE accountId='everyday'") }
                assertEquals("Changed", snapshots.receive().verified().first().account.label)
                db.withTransaction { sql.execSQL("DELETE FROM cards WHERE cardId='dc-01'") }
                assertEquals(CardId("dc-02"), snapshots.receive().verified().single().id)
            } finally {
                snapshots.cancel()
            }
        }
        assertEquals(Failure.NotFound, repo.getCard(id))
        assertEquals(Failure.NotFound, repo.setCardStatus(id, Active, 1))
        DemoDataInitializer(db).initialize(grant)
        assertEquals(Failure.NotFound, repo.getCard(id))
    }

    @Test
    fun aSuffixDoesNotAuthorizeAccessAndOtherOwnersOrProvidersCannotSeeOrChangeCards() = ledgerTest {
        val empty = LedgerGrant(ownerId = "empty")
        DemoDataInitializer(db).initialize(empty)
        val other = cardRepository(empty)
        assertTrue(other.observeCards().first().verified().isEmpty())
        assertEquals(Failure.NotFound, other.getCard(id))
        assertEquals(Failure.NotFound, other.setCardStatus(id, Frozen, 0))
        val unknown = cardRepository(LedgerGrant(provider = "elsewhere"))
        assertEquals(Failure.NotConfigured, unknown.observeCards().first())
        assertEquals(Failure.NotConfigured, unknown.getCard(id))
        assertEquals(Failure.NotConfigured, unknown.setCardStatus(id, Frozen, 0))
        assertEquals(Failure.NotFound, cardRepository().setCardStatus(CardId("1042"), Frozen, 0))
        assertEquals(Active, cardRepository().getCard(id).verified().status)
        assertFalse(db.accounts().exists(provider, empty.ownerId))
    }

    @Test
    fun malformedStorageCannotBeReadRepairedOrOverflowedByAStatusChange() = ledgerTest {
        val repo = cardRepository()
        for (bad in listOf(
            "revision=1.5", "revision=X'30'", "updatedNanos=-1", "status='OTHER'",
            "cardType='VIRTUAL'", "displaySuffix=X'31303432'", "accountId='savings'",
        )) {
            sql.execSQL("UPDATE cards SET $bad WHERE cardId='dc-01'")
            assertEquals(Failure.InvalidData, repo.getCard(id))
            assertEquals(Failure.InvalidData, repo.observeCards().first())
            assertEquals(Failure.InvalidData, repo.setCardStatus(id, Frozen, 0))
            sql.execSQL("""
                UPDATE cards SET revision=0, updatedNanos=0, status='ACTIVE', cardType='PHYSICAL',
                  displaySuffix='1042', accountId='everyday' WHERE cardId='dc-01'
            """)
        }
        sql.execSQL("UPDATE cards SET revision=9223372036854775807, status='FROZEN' WHERE cardId='dc-01'")
        assertEquals(Failure.InvalidData, repo.setCardStatus(id, Active, Long.MAX_VALUE))
        assertEquals(Long.MAX_VALUE, repo.getCard(id).verified().revision)
    }
}
