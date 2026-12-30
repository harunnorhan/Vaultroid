package io.github.harunnorhan.vaultroid.core.database

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.harunnorhan.vaultroid.core.database.mapper.toDomain
import io.github.harunnorhan.vaultroid.core.database.repository.RoomTransactionRepository
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountId
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingPreview
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Failure
import io.github.harunnorhan.vaultroid.core.domain.banking.Transaction
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionRepository
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferStatus
import io.github.harunnorhan.vaultroid.core.domain.banking.transactionHistoryOrder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.produceIn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith

internal fun TransferFixture.ledgerTransactions(): TransactionRepository =
    RoomTransactionRepository(BankingReadGuard({ grant }) {}, db::transactions)

@RunWith(AndroidJUnit4::class)
class BankingPreviewTest {
    @Test
    fun everyObservedMembershipBalanceAndWindowMatchesACommittedLedger() = ledgerTest {
        val repository = ledgerTransactions()
        coroutineScope {
            val home = repository.observePreview().produceIn(this)
            val details = repository.observePreview(from).produceIn(this)
            try {
                // Both observers must be consistent individually. They need not update simultaneously.
                repeat(7) { index ->
                    if (index != 0) assertEquals(TransferStatus.Succeeded, execute(command(1_000)).status)
                    val expected = accounts()
                    val entries = history()
                    val dashboard = home.receive().verified()
                    val selected = details.receive().verified()
                    assertEquals(expected, dashboard.accounts.associateBy { it.id })
                    assertEquals(expected, selected.accounts.associateBy { it.id })
                    assertEquals(expected.keys, dashboard.histories.keys)
                    assertEquals(setOf(from), selected.histories.keys)
                    assertEquals(87_000L - 1_000L * index, expected.getValue(from).bookedBalance.minorUnits)
                    assertEquals(40_000L + 1_000L * index, expected.getValue(to).bookedBalance.minorUnits)
                    dashboard.assertWindows(entries)
                    selected.assertWindows(entries)
                }
            } finally {
                home.cancel()
                details.cancel()
            }
        }
    }

    private fun BankingPreview.assertWindows(entries: List<Transaction>) {
        histories.forEach { (id, result) ->
            val expected = entries.filter { it.id.accountId == id }.sortedWith(transactionHistoryOrder).take(5)
            assertEquals(expected, result.verified())
        }
    }

    @Test
    fun scopedSelectionDistinguishesMissingEmptyAndMalformedWithoutLosingOtherWindows() = ledgerTest {
        val good = historyAccount("~bank", "shared")
        val empty = historyAccount("other", "shared")
        val bad = historyAccount("bad", "account")
        db.accounts().insertAll(listOf(good, empty, bad))
        db.transactions().insertAll(
            listOf(good.entry("second", 2), good.entry("first", 1), bad.entry("bad").copy(currency = "EUR")),
        )
        val history = db.testHistory()
        val all = history.observePreview(limit = 1).first().verified()
        val ids = setOf(good, empty, bad).map { it.toDomain().id }.toSet()
        assertEquals(ids, all.accounts.map { it.id }.toSet())
        assertEquals(ids, all.histories.keys)
        assertEquals(listOf(good.entry("second", 2).toDomain()), all.histories.getValue(good.toDomain().id).verified())
        assertTrue(all.histories.getValue(empty.toDomain().id).verified().isEmpty())
        assertEquals(Failure.InvalidData, all.histories.getValue(bad.toDomain().id))
        val missing = history.observePreview(AccountId("missing", "shared")).first().verified()
        assertEquals(all.accounts, missing.accounts)
        assertTrue(missing.histories.isEmpty())
    }

    @Test
    fun invalidationInsideMembershipReadCancelsTheEntireProjection() = ledgerTest {
        db.accounts().insertAll(listOf(historyAccount("one", "shared"), historyAccount("two", "shared")))
        var checks = 0
        val history = db.testHistory { ++checks < 7 }
        try {
            history.observePreview().first()
            fail("Invalidated preview was returned")
        } catch (_: CancellationException) {
            assertTrue(checks >= 7)
        }
    }
}
