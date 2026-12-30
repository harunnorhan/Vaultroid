package io.github.harunnorhan.vaultroid.core.domain.banking

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TransferRulesTest {
    private val code = CurrencyCode.TRY
    private fun money(value: Long) = Money(value, code)
    private val source = Account(AccountId("a", "x"), "owner", "A", code, money(10), money(8), Instant.EPOCH)
    private val target = source.copy(id = AccountId("b", "x"), availableBalance = null)

    @Test
    fun matchesFullIdentitiesAndBothCurrencyChecks() {
        assertNull(TransferRules.validate(source, target, money(8)))
        assertEquals(TransferFailure.MissingAccount, TransferRules.validate(source, null, money(1)))
        assertEquals(TransferFailure.SameAccount, TransferRules.validate(source, source, money(1)))
        assertEquals(TransferFailure.UnauthorizedAccount,
            TransferRules.validate(source, target.copy(ownerId = "other"), money(1)))
        val usd = Money(1, CurrencyCode.USD)
        assertEquals(TransferFailure.CurrencyMismatch, TransferRules.validate(source, target, usd))
        assertEquals(TransferFailure.CurrencyMismatch, TransferRules.validate(
            source, target.copy(currency = usd.currency, bookedBalance = usd), money(1),
        ))
    }

    @Test
    fun rejectsBothIndependentShortfallsAndUnknownSource() {
        for (value in listOf(0L, -1L, Long.MIN_VALUE)) {
            assertEquals(TransferFailure.InvalidAmount, TransferRules.validate(source, target, money(value)))
        }
        assertEquals(TransferFailure.InsufficientAvailableFunds, TransferRules.validate(source, target, money(9)))
        assertEquals(TransferFailure.InsufficientBookedFunds,
            TransferRules.validate(source.copy(bookedBalance = money(1)), target, money(2)))
        assertEquals(TransferFailure.UnknownAvailableBalance, TransferRules.validate(target, source, money(1)))
    }

    @Test
    fun checksBothDestinationBoundsIndependently() {
        val max = money(Long.MAX_VALUE)
        for (account in listOf(target.copy(bookedBalance = max), target.copy(availableBalance = max))) {
            assertEquals(TransferFailure.ArithmeticOverflow, TransferRules.validate(source, account, money(1)))
        }
        assertNull(TransferRules.validate(source, target.copy(bookedBalance = money(Long.MAX_VALUE - 1)), money(1)))
    }
}
