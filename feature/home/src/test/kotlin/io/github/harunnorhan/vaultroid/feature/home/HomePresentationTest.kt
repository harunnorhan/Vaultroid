package io.github.harunnorhan.vaultroid.feature.home

import io.github.harunnorhan.vaultroid.core.domain.banking.AccountId
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode.TRY
import io.github.harunnorhan.vaultroid.core.domain.banking.Money
import io.github.harunnorhan.vaultroid.core.domain.banking.Transaction
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionCategory
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionId
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionStatus
import io.github.harunnorhan.vaultroid.core.financialui.toRow
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomePresentationTest {
    @Test
    fun orderingUsesNanosecondsThenUnmodifiedIdsThenFullAccountIdentity() {
        val instant = Instant.parse("2026-11-30T08:00:00.123456788Z")
        val newest = entry("z", instant.plusNanos(1))
        val first = entry(" A", instant, "z", "z")
        val second = entry("A", instant, "a", "a")
        val third = entry("A", instant, "a", "b")
        val fourth = entry("A", instant, "b", "a")
        val all = listOf(entry("a", instant), entry("0", null), fourth, second, first, newest, third)
        val expected = listOf(newest, first, second, third, fourth)
        assertEquals(expected, recentTransactions(all))
        assertEquals(expected, recentTransactions(all.reversed()))
    }

    @Test
    fun undatedItemsFollowDatedItemsAndUseTheSameStableTieBreakers() {
        val dated = entry("z", Instant.EPOCH)
        val first = entry("a", null, "a")
        val second = entry("a", null, "b")
        val third = entry("b", null)
        assertEquals(listOf(dated, first, second, third), recentTransactions(listOf(third, second, dated, first)))
        assertEquals(TransactionStatus.Pending, first.toRow(5).status)
        assertNull(first.toRow(5).bookedAt)
    }

    private fun entry(id: String, time: Instant?, bank: String = "bank", account: String = "account") = Transaction(
        id = TransactionId(AccountId(bank, account), id),
        amount = Money(1, TRY),
        category = TransactionCategory.Transfer,
        status = if (time == null) TransactionStatus.Pending else TransactionStatus.Booked,
        merchant = null,
        providerReference = null,
        bookedAt = time,
    )
}
