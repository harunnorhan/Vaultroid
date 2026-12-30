package io.github.harunnorhan.vaultroid.core.domain.banking

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class TransactionHistoryTest {
    private val account = AccountId("bank-A", "one")
    private val id = TransactionId(account, "entry")

    @Test
    fun scopeAndWholeSecondDateBoundsCannotBeBypassedByAFilterOrCursor() {
        val pinned = TransactionHistoryScope.Pinned(account)
        val differentBank = account.copy(bankId = "bank-B")
        val query = TransactionHistoryQuery(pinned, fromInclusive = Instant.EPOCH, untilExclusive = Instant.ofEpochSecond(1))
        assertEquals(account, query.effectiveAccountId)
        assertThrows(IllegalArgumentException::class.java) { TransactionHistoryQuery(pinned, differentBank) }
        assertThrows(IllegalArgumentException::class.java) {
            TransactionHistoryCursor(query, Instant.EPOCH, id.copy(accountId = differentBank))
        }
        assertThrows(IllegalArgumentException::class.java) {
            TransactionHistoryQuery(fromInclusive = Instant.EPOCH, untilExclusive = Instant.EPOCH)
        }
        assertThrows(IllegalArgumentException::class.java) {
            TransactionHistoryQuery(untilExclusive = Instant.EPOCH.plusNanos(1))
        }
        assertThrows(IllegalArgumentException::class.java) { TransactionHistoryQuery(direction = TransactionDirection.Neutral) }
        for (invalid in listOf(null, Instant.EPOCH.minusNanos(1), Instant.EPOCH.plusSeconds(1))) {
            assertThrows(IllegalArgumentException::class.java) { TransactionHistoryCursor(query, invalid, id) }
        }
        val last = Instant.EPOCH.plusNanos(999_999_999)
        assertEquals(last, TransactionHistoryCursor(query, last, id).bookedAt)
    }

    @Test
    fun searchCountsCodePointsPreservesLiteralInternalWhitespaceAndRejectsInvalidInput() {
        val text = "İ  e\u0301_%\\'"
        assertEquals(text, TransactionHistoryQuery(search = "  $text\t").search)
        assertEquals("", TransactionHistoryQuery.normalizeSearch(" \n\t"))
        val hundred = "\uD83D\uDE80".repeat(100)
        assertEquals(hundred, TransactionHistoryQuery.normalizeSearch(hundred))
        for (input in listOf(hundred + "x", "a\u0000b", "\uD800", "a\uDD00")) {
            assertNull(TransactionHistoryQuery.normalizeSearch(input))
            assertThrows(IllegalArgumentException::class.java) { TransactionHistoryQuery(search = input) }
        }
    }

    @Test
    fun immutableSnapshotsAndRedactedDiagnosticsDoNotLeakSearchOrIdentityValues() {
        val choices = mutableSetOf(TransactionCategory.Purchase)
        val query = TransactionHistoryQuery(search = " secret-term ", matchingCategories = choices)
        val copy = TransactionHistoryQuery(search = "secret-term", matchingCategories = choices)
        choices.clear()
        assertEquals(copy, query)
        assertEquals(copy.hashCode(), query.hashCode())
        val cursor = TransactionHistoryCursor(query, null, id)
        val entries = mutableListOf(transfer(id, null))
        val page = TransactionHistoryPage(entries, cursor)
        entries.clear()
        assertEquals(1, page.transactions.size)
        val text = "$query $cursor $page"
        for (value in listOf("secret-term", "bank-A", "entry")) assertFalse(text.contains(value))
    }

    @Test
    fun rawUtf16TransactionThenBankThenAccountBreakAllTiesAfterExactInstant() {
        val first = transfer(id.copy(value = "z"), Instant.EPOCH.plusNanos(1))
        val same = listOf(
            id.copy(value = "a\u0000"), id, id.copy(accountId = account.copy(value = "two")),
            id.copy(accountId = account.copy(bankId = "bank-B")),
            id.copy(value = "\uD800\uDC00"), id.copy(value = "\uE000"),
        )
        val expected = listOf(first) + same.map { transfer(it, Instant.EPOCH) } + same.map { transfer(it, null) }
        assertEquals(expected, expected.reversed().sortedWith(transactionHistoryOrder))
    }

    private fun transfer(id: TransactionId, time: Instant?) = Transaction(
        id, Money(0, CurrencyCode.TRY), TransactionCategory.Transfer, TransactionStatus.Unknown, null, null, time,
    )
}
