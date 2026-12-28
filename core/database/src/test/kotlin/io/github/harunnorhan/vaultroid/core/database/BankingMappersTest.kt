package io.github.harunnorhan.vaultroid.core.database

import io.github.harunnorhan.vaultroid.core.database.demo.DemoBankingFixtures
import io.github.harunnorhan.vaultroid.core.database.mapper.toDomain
import io.github.harunnorhan.vaultroid.core.database.mapper.toEntity
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountId
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode
import io.github.harunnorhan.vaultroid.core.domain.banking.Money
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionCategory
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionId
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionStatus
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class BankingMappersTest {
    private val owner = " Owner\u0000\uD800 "
    private val fixtures = DemoBankingFixtures(owner)
    private val account = fixtures.accounts.first().copy(id = AccountId("~Bank\uDFFF", " A\u0000 "))
    private val transaction = fixtures.transactions.first().copy(
        id = TransactionId(account.id, " Tx\uD800\u0000 "),
        providerReference = " Ref\uDFFF\u0000 ",
    )

    @Test
    fun preservesOpaqueKeysExactAmountsCurrenciesAndInstantRange() {
        for (currency in CurrencyCode.entries) {
            val balance = account.copy(
                currency = currency,
                bookedBalance = Money(Long.MIN_VALUE, currency),
                availableBalance = Money(Long.MAX_VALUE, currency),
                updatedAt = Instant.MIN,
            )
            val row = balance.toEntity("demo")
            assertEquals(balance, row.toDomain())
            for (amount in listOf(Long.MIN_VALUE, 0L, Long.MAX_VALUE)) {
                val movement = transaction.copy(amount = Money(amount, currency), bookedAt = Instant.MAX)
                val stored = movement.toEntity("demo", owner)
                assertEquals(row.ownerId, stored.ownerId)
                assertEquals(row.bankId, stored.bankId)
                assertEquals(row.accountId, stored.accountId)
                assertEquals(movement, stored.toDomain())
            }
        }
    }

    @Test
    fun preservesAbsentBalancesBookingTimesMerchantsAndReferences() {
        val unknownBalance = account.copy(availableBalance = null)
        val pending = transaction.copy(
            status = TransactionStatus.Pending,
            bookedAt = null,
            merchant = null,
            providerReference = null,
        )
        assertEquals(unknownBalance, unknownBalance.toEntity("demo").toDomain())
        assertEquals(pending, pending.toEntity("demo", owner).toDomain())
    }

    @Test
    fun unrecognizedClassificationsUseUnknownWithoutChangingBookingInformation() {
        val row = transaction.toEntity("demo", owner).copy(category = "Additional", status = "InReview")
        val expected = transaction.copy(category = TransactionCategory.Unknown, status = TransactionStatus.Unknown)
        assertEquals(expected, row.toDomain())
        assertEquals(expected.copy(bookedAt = null), row.copy(bookedSeconds = null, bookedNanos = null).toDomain())
    }

    @Test
    fun rejectsCorruptAccountFieldsInsteadOfRepairingThem() {
        val row = account.toEntity("demo")
        listOf(
            row.copy(provider = ""),
            row.copy(ownerId = " "),
            row.copy(bankId = "~invalid"),
            row.copy(accountId = ""),
            row.copy(label = "\t"),
            row.copy(currency = "try"),
            row.copy(updatedNanos = -1),
            row.copy(updatedNanos = 1L shl 32),
            row.copy(updatedSeconds = Long.MIN_VALUE),
        ).forEach { invalid ->
            assertThrows(InvalidBankingData::class.java) { invalid.toDomain() }
        }
    }

    @Test
    fun rejectsCorruptTransactionFieldsAndInconsistentBookingTimes() {
        val row = transaction.toEntity("demo", owner)
        listOf(
            row.copy(ownerId = " "),
            row.copy(transactionId = byteArrayOf(1)),
            row.copy(providerReference = "~invalid"),
            row.copy(currency = "GBP"),
            row.copy(bookedSeconds = null),
            row.copy(bookedNanos = null, status = "Unknown"),
            row.copy(bookedSeconds = null, bookedNanos = null),
            row.copy(bookedNanos = 1_000_000_000),
            row.copy(bookedSeconds = Long.MAX_VALUE),
            row.copy(status = "Pending"),
        ).forEach { invalid ->
            assertThrows(InvalidBankingData::class.java) { invalid.toDomain() }
        }
    }

    @Test
    fun entityDiagnosticsDoNotExposeRecordContents() {
        assertEquals("AccountEntity(redacted)", account.toEntity("demo").toString())
        assertEquals("TransactionEntity(redacted)", transaction.toEntity("demo", owner).toString())
    }
}
