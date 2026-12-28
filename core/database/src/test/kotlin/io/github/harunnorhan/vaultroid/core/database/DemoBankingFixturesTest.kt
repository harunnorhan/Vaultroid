package io.github.harunnorhan.vaultroid.core.database

import io.github.harunnorhan.vaultroid.core.database.demo.DemoBankingFixtures
import io.github.harunnorhan.vaultroid.core.domain.banking.Money
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DemoBankingFixturesTest {
    private val owner = "sample"
    private val fixtures = DemoBankingFixtures(owner)

    @Test
    fun deterministicDemoSnapshotsReconcileWithBookedTransactionsAndPendingHold() {
        val again = DemoBankingFixtures(owner)
        assertEquals(again.accounts, fixtures.accounts)
        assertEquals(again.transactions, fixtures.transactions)
        assertEquals(4, fixtures.accounts.map { it.id }.distinct().size)
        assertEquals(9, fixtures.transactions.map { it.id }.distinct().size)
        assertEquals(listOf("TRY", "TRY", "EUR", "USD"), fixtures.accounts.map { it.currency.name })
        assertEquals(listOf(87_000L, 40_000L, 16_500L, 29_900L), fixtures.accounts.map { it.bookedBalance.minorUnits })
        assertNull(fixtures.accounts[1].availableBalance)
        assertEquals(85_000L, fixtures.accounts.first().availableBalance?.minorUnits)
        assertEquals(fixtures.accounts.map { it.id }.toSet(), fixtures.transactions.map { it.id.accountId }.toSet())
        for (snapshot in fixtures.accounts) {
            assertEquals(owner, snapshot.ownerId)
            val history = fixtures.transactions.filter { it.id.accountId == snapshot.id }
            val zero = Money.zero(snapshot.currency)
            val (booked, pending) = history.partition { it.status == TransactionStatus.Booked }
            assertTrue(booked.all { requireNotNull(it.bookedAt) <= snapshot.updatedAt })
            assertTrue(pending.all { it.status == TransactionStatus.Pending })
            assertEquals(snapshot.bookedBalance, booked.fold(zero) { sum, item -> sum + item.amount })
            snapshot.availableBalance?.let { available ->
                assertEquals(available, history.fold(zero) { sum, item -> sum + item.amount })
            }
        }
    }
}
