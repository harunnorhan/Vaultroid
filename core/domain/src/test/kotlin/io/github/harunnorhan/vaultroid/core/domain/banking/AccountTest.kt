package io.github.harunnorhan.vaultroid.core.domain.banking

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class AccountTest {
    private val account = Account(
        id = AccountId(" Bank-A ", " 001/A "),
        ownerId = " Owner-A ",
        label = "Test account",
        currency = CurrencyCode.EUR,
        bookedBalance = Money(-12345, CurrencyCode.EUR),
        availableBalance = Money(-100, CurrencyCode.EUR),
        updatedAt = Instant.parse("2026-12-01T00:00:00Z"),
    )

    @Test
    fun identityIncludesTheBankAndPreservesOpaqueValues() {
        assertEquals(" Bank-A ", account.id.bankId)
        assertEquals(" 001/A ", account.id.value)
        assertEquals(" Owner-A ", account.ownerId)
        assertNotEquals(account.id, account.id.copy(bankId = " Bank-B "))
        assertNotEquals(account.id, account.id.copy(value = " 001/a "))
    }

    @Test
    fun rejectsBlankIdentifiersAndLabels() {
        assertThrows(IllegalArgumentException::class.java) { AccountId(" ", "001") }
        assertThrows(IllegalArgumentException::class.java) { account.id.copy(value = "") }
        assertThrows(IllegalArgumentException::class.java) { account.copy(ownerId = "\t") }
        assertThrows(IllegalArgumentException::class.java) { account.copy(label = " ") }
    }

    @Test
    fun preservesNegativeBalancesAndAvailableAboveBookedOrAbsent() {
        assertEquals(Money(-12345, CurrencyCode.EUR), account.bookedBalance)
        assertEquals(Money(-100, CurrencyCode.EUR), account.availableBalance)
        assertNull(account.copy(availableBalance = null).availableBalance)
    }

    @Test
    fun eachBalanceMustMatchTheAccountCurrency() {
        val other = Money(12345, CurrencyCode.USD)
        assertThrows(IllegalArgumentException::class.java) { account.copy(bookedBalance = other) }
        assertThrows(IllegalArgumentException::class.java) { account.copy(availableBalance = other) }
        assertThrows(IllegalArgumentException::class.java) { account.copy(currency = CurrencyCode.USD) }
    }

    @Test
    fun diagnosticsOmitAccountDetails() {
        val failure = assertThrows(IllegalArgumentException::class.java) {
            account.copy(currency = CurrencyCode.USD)
        }
        val diagnostics = "${account.id} $account ${failure.message}"
        listOf("Bank-A", "001/A", "Owner-A", "Test account", "12345").forEach {
            assertFalse(diagnostics.contains(it))
        }
    }
}
