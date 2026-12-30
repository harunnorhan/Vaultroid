package io.github.harunnorhan.vaultroid.core.database

import io.github.harunnorhan.vaultroid.core.database.mapper.encodeTransactionId
import io.github.harunnorhan.vaultroid.core.database.mapper.prepared
import io.github.harunnorhan.vaultroid.core.database.mapper.toDomain
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountId
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode.KWD
import io.github.harunnorhan.vaultroid.core.domain.banking.Money
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferCommand
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferFailure
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferOperationId
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferStatus
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class TransferMappersTest {
    private val command = TransferCommand(
        TransferOperationId.random(), AccountId("~bank", "a\u0000"), AccountId("B", "two\uDFFF"), Money(1, KWD),
    )
    private val row = command.prepared("demo", "owner\uD800", Instant.MIN)
    private val terminal = row.copy(status = "REJECTED", completedSeconds = 2, completedNanos = 987_654_321)
    private val successful = terminal.copy(
        status = "SUCCEEDED", sourceLabel = "From", destinationLabel = "To",
        debitId = encodeTransactionId(command.debitId.value), creditId = encodeTransactionId(command.creditId.value),
    )

    @Test
    fun preservesExactTimestampsOpaqueIdentitiesAndRedactedDiagnostics() {
        assertEquals("TransferOperationEntity(redacted)", row.toString())
        assertEquals(Instant.MIN, row.toDomain().createdAt)
        assertEquals(command, row.toDomain().command)
        val receipt = requireNotNull(successful.toDomain().receipt)
        assertEquals(command, receipt.command)
        assertEquals(Instant.ofEpochSecond(2, 987_654_321), receipt.completedAt)
        assertEquals(Money.zero(KWD), receipt.fee)
        val rejected = terminal.copy(failure = "InsufficientBookedFunds").toDomain()
        assertEquals(TransferStatus.Rejected, rejected.status)
        assertEquals(TransferFailure.InsufficientBookedFunds, rejected.failure)
    }

    @Test
    fun malformedKeysFingerprintsTimestampPairsStatusesAndLedgerLinksFailClosed() {
        for (invalid in listOf(
            row.copy(operationId = "malformed"),
            row.copy(fingerprint = ByteArray(33)),
            row.copy(createdSeconds = Long.MAX_VALUE),
            row.copy(createdNanos = -1),
            row.copy(currency = "TRY"),
            row.copy(amountMinor = 2L),
            row.copy(destinationAccountId = "~bad"),
            row.copy(sourceAccountId = row.destinationAccountId),
            row.copy(status = "PENDING"),
            row.copy(status = "SUCCEEDED"),
            row.copy(completedNanos = 1),
            row.copy(failure = "InsufficientAvailableFunds"),
            terminal,
            terminal.copy(failure = "StorageFailure"),
            terminal.copy(failure = "invalid"),
            successful.copy(completedNanos = null),
            successful.copy(completedNanos = 1_000_000_000),
            successful.copy(creditId = successful.debitId),
            successful.copy(sourceLabel = ""),
            successful.copy(failure = "CurrencyMismatch"),
        )) assertThrows(InvalidBankingData::class.java) { invalid.toDomain() }
    }
}
