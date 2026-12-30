package io.github.harunnorhan.vaultroid.core.database

import io.github.harunnorhan.vaultroid.core.database.repository.HistoryWindow
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountId
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode
import io.github.harunnorhan.vaultroid.core.domain.banking.Money
import io.github.harunnorhan.vaultroid.core.domain.banking.Transaction
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionCategory
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionHistoryCursor
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionHistoryQuery
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionId
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionStatus
import io.github.harunnorhan.vaultroid.core.domain.banking.transactionHistoryOrder
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HistoryPageReaderTest {
    private val query = TransactionHistoryQuery()

    @Test
    fun mergingInterleavedAccountsRetainsTheBestRowsRegardlessOfVisitOrder() {
        val entries = (0..79).flatMap { bank ->
            (1..8).map { index -> transaction(bank, index) }
        }
        val ordered = entries.sortedWith(transactionHistoryOrder)
        for (size in listOf(1, 30, 50)) {
            for (sequence in listOf(entries, entries.asReversed(), ordered)) {
                val window = HistoryWindow(size)
                sequence.forEach(window::add)
                val page = window.page(query, emptyList())
                assertEquals(ordered.take(size), page.transactions)
                val last = ordered[size - 1]
                assertEquals(TransactionHistoryCursor(query, last.bookedAt, last.id), page.next)
            }
        }
    }

    @Test
    fun exactSizeIsTerminalAndUndatedLookaheadUsesTheLastDeliveredIdentity() {
        val window = HistoryWindow(2)
        assertNull(window.page(query, emptyList()).next)
        val last = transaction(1, 8)
        window.add(last)
        window.add(transaction(0, 8))
        assertNull(window.page(query, emptyList()).next)
        window.add(transaction(2, 8))
        assertEquals(TransactionHistoryCursor(query, null, last.id), window.page(query, emptyList()).next)
    }

    private fun transaction(bank: Int, index: Int) = Transaction(
        TransactionId(AccountId("b$bank", "a"), "t$index"),
        Money(index.toLong(), CurrencyCode.JPY),
        TransactionCategory.Transfer, TransactionStatus.Unknown, null, null,
        if (index == 8) null else Instant.ofEpochSecond(2, (bank % 5 + index).toLong()),
    )
}
