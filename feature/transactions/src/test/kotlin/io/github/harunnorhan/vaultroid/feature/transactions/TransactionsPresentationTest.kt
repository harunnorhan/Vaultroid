package io.github.harunnorhan.vaultroid.feature.transactions

import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode.EUR
import io.github.harunnorhan.vaultroid.core.financialui.toRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class TransactionsPresentationTest {
    @Test
    fun pageChunksPreservePreviousSnapshotsAndStableOrder() {
        val option = HistoryAccountOption(1, "Sample", EUR)
        val rows = List(2 * PAGE_SIZE + 1) { HistoryItem(entry(it).toRow(it.toLong()), option) }
        val first = HistoryItems().append(rows.take(PAGE_SIZE))
        val full = rows.drop(PAGE_SIZE).chunked(PAGE_SIZE).fold(first) { items, next -> items.append(next) }
        assertEquals(rows.take(PAGE_SIZE), first)
        assertEquals(rows, full)
        assertFalse(TransactionsAction.Search("synthetic").toString().contains("synthetic"))
        assertFalse(TransactionHistoryUiState(search = "synthetic").toString().contains("synthetic"))
    }
}
