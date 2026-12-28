package io.github.harunnorhan.vaultroid.feature.home

import io.github.harunnorhan.vaultroid.core.domain.banking.Account
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountId
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode.EUR
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode.TRY
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode.USD
import io.github.harunnorhan.vaultroid.core.domain.banking.Money
import io.github.harunnorhan.vaultroid.core.domain.banking.Transaction
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionCategory
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionDirection
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionId
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionStatus
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomePresentationTest {
    @Test
    fun totalsUseOnlyBookedValuesInEachCurrencyAndKeepTheFirstCurrencyFirst() {
        val everyday = account("first", 87_000, TRY).copy(availableBalance = Money(85_000, TRY))
        val savings = account("second", 40_000, TRY)
        val snapshot = listOf(everyday, account("third", 16_500, EUR), savings, account("fourth", 29_900, USD))
        assertEquals(
            listOf(BalanceTotal(TRY, Money(127_000, TRY)), BalanceTotal(EUR, Money(16_500, EUR)),
                BalanceTotal(USD, Money(29_900, USD))),
            bookedTotals(snapshot),
        )
        assertEquals(Money(85_000, TRY), everyday.toRow(1).available)
        assertNull(savings.toRow(2).available)
        assertTrue(bookedTotals(emptyList()).isEmpty())
    }

    @Test
    fun signedOverflowIsLocalToOneCurrencyAndIntermediateOverflowIsReconciledExactly() {
        val snapshot = listOf(
            account("a", Long.MAX_VALUE, TRY), account("b", 1, TRY),
            account("c", Long.MIN_VALUE, USD), account("d", -1, USD),
            account("e", 100, EUR), account("f", -125, EUR),
        )
        val result = bookedTotals(snapshot)
        assertEquals(listOf(BalanceTotal(TRY, null), BalanceTotal(USD, null), BalanceTotal(EUR, Money(-25, EUR))), result)
        val balanced = snapshot + account("g", -1, TRY)
        assertEquals(Money(Long.MAX_VALUE, TRY), bookedTotals(balanced).first().amount)
    }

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

    @Test
    fun rowPreservesStatusAndSignIndependentlyOfCategoryWithoutExposingReferences() {
        val source = entry("id", Instant.EPOCH).copy(
            status = TransactionStatus.Unknown,
            category = TransactionCategory.Fee,
            merchant = "   ",
            providerReference = "private-reference",
        )
        val credit = source.toRow(1)
        assertEquals(TransactionDirection.Incoming, credit.direction)
        assertEquals(TransactionCategory.Fee, credit.category)
        assertEquals(TransactionStatus.Unknown, credit.status)
        assertEquals(Instant.EPOCH, credit.bookedAt)
        assertNull(credit.merchant)
        assertEquals(TransactionDirection.Outgoing, source.copy(amount = Money(-1, TRY)).toRow(2).direction)
        assertEquals(TransactionDirection.Neutral, source.copy(amount = Money.zero(TRY)).toRow(3).direction)
        assertFalse(credit.toString().contains("private-reference"))
        assertFalse(source.copy(merchant = "private-shop").toRow(1).toString().contains("private-shop"))
    }

    private fun account(id: String, amount: Long, currency: CurrencyCode) = Account(
        AccountId("test-bank", id), "test-owner", id, currency, Money(amount, currency), null, Instant.EPOCH,
    )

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
