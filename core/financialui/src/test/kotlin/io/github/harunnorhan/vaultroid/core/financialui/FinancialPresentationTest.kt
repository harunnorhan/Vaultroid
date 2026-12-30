package io.github.harunnorhan.vaultroid.core.financialui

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

class FinancialPresentationTest {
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

    @Test
    fun rowsFromDifferentAccountsWithTheSameOpaqueIdRetainTheirIndependentKeysAndMissingDates() {
        val pending = entry("same", null).toRow(1)
        val unknown = entry("same", null, bank = "other").copy(
            category = TransactionCategory.Unknown,
            status = TransactionStatus.Unknown,
            amount = Money(Long.MIN_VALUE, TRY),
        ).toRow(2)
        assertEquals(1L, pending.key)
        assertEquals(2L, unknown.key)
        assertEquals(TransactionStatus.Pending, pending.status)
        assertEquals(TransactionStatus.Unknown, unknown.status)
        assertEquals(TransactionCategory.Unknown, unknown.category)
        assertNull(pending.bookedAt)
        assertNull(unknown.bookedAt)
        assertEquals(Long.MIN_VALUE, unknown.amount.minorUnits)
        assertEquals(TransactionDirection.Outgoing, unknown.direction)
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
