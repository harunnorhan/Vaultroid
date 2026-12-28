package io.github.harunnorhan.vaultroid.core.domain.banking

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class TransactionTest {
    private val transaction = Transaction(
        id = TransactionId(AccountId("Bank-A", "001"), " Tx/01 "),
        amount = Money(-12345, CurrencyCode.EUR),
        category = TransactionCategory.Transfer,
        status = TransactionStatus.Booked,
        merchant = "Test merchant",
        providerReference = " Ref-A ",
        bookedAt = Instant.parse("2026-12-01T00:00:00Z"),
    )

    @Test
    fun identityIncludesTheWholeAccountAndPreservesOpaqueValues() {
        val id = transaction.id
        assertEquals(" Tx/01 ", id.value)
        assertEquals(" Ref-A ", transaction.providerReference)
        assertNotEquals(id, id.copy(accountId = AccountId("Bank-A", "002")))
        assertNotEquals(id, id.copy(accountId = AccountId("Bank-B", "001")))
        assertThrows(IllegalArgumentException::class.java) { TransactionId(id.accountId, " ") }
        assertThrows(IllegalArgumentException::class.java) { id.copy(value = "") }
    }

    @Test
    fun directionUsesOnlyTheSignAndPreservesTheAmount() {
        val cases = mapOf(
            Long.MIN_VALUE to TransactionDirection.Outgoing,
            0L to TransactionDirection.Neutral,
            Long.MAX_VALUE to TransactionDirection.Incoming,
        )
        for ((units, expected) in cases) {
            val amount = Money(units, CurrencyCode.EUR)
            for (category in TransactionCategory.entries) {
                val movement = transaction.copy(amount = amount, category = category)
                assertEquals(amount, movement.amount)
                assertEquals(expected, movement.direction)
            }
        }
    }

    @Test
    fun bookedRequiresAnInstantAndPendingRejectsOne() {
        assertThrows(IllegalArgumentException::class.java) { transaction.copy(bookedAt = null) }
        assertThrows(IllegalArgumentException::class.java) { transaction.copy(status = TransactionStatus.Pending) }
        val pending = transaction.copy(status = TransactionStatus.Pending, bookedAt = null)
        assertNull(pending.bookedAt)
    }

    @Test
    fun unknownStatusPreservesSuppliedOrAbsentBookingInformation() {
        val unknown = transaction.copy(
            category = TransactionCategory.Unknown,
            status = TransactionStatus.Unknown,
            merchant = null,
            providerReference = null,
        )
        assertEquals(transaction.bookedAt, unknown.bookedAt)
        assertNull(unknown.copy(bookedAt = null).bookedAt)
        assertNull(unknown.merchant)
        assertNull(unknown.providerReference)
    }

    @Test
    fun diagnosticsOmitTransactionDetails() {
        val failure = assertThrows(IllegalArgumentException::class.java) {
            transaction.copy(bookedAt = null)
        }
        val diagnostics = "${transaction.id} $transaction ${failure.message}"
        listOf("Bank-A", "Tx/01", "12345", "Test merchant", "Ref-A").forEach {
            assertFalse(diagnostics.contains(it))
        }
    }
}
