package io.github.harunnorhan.vaultroid.core.domain.banking

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class TransferOperationTest {
    private val id = TransferOperationId("deadbeef-fabc-4abc-aabc-000000000001")
    private val command = TransferCommand(id, AccountId("a", "1"), AccountId("a", "2"), Money(12, CurrencyCode.JPY))
    private val operation = TransferOperation(command, Instant.EPOCH, TransferStatus.Prepared)
    private val now = Instant.ofEpochSecond(2, 123456789)
    private val receipt = TransferReceipt(command, "From", "To", Money.zero(CurrencyCode.JPY),
        now, command.debitId, command.creditId)

    @Test
    fun onlyCanonicalV4IdsAndValidCommandsAreAccepted() {
        listOf(id.value.uppercase(), id.value.replace("-4", "-3"), id.value.replace("-aabc", "-fabc"),
            "1-2-4000-8000-1", "").forEach { value ->
            assertThrows(IllegalArgumentException::class.java) { TransferOperationId(value) }
        }
        assertEquals(100, List(100) { TransferOperationId.random() }.toSet().size)
        assertThrows(IllegalArgumentException::class.java) { command.copy(source = command.destination) }
        assertThrows(IllegalArgumentException::class.java) { command.copy(amount = receipt.fee) }
        listOf(id, receipt, command, operation).forEach { assertTrue(it.toString().contains("redacted")) }
    }

    @Test
    fun noPartialSuccessOrTransientRejectionCanBeRepresented() {
        val succeeded = operation.copy(status = TransferStatus.Succeeded, completedAt = now, receipt = receipt)
        assertEquals(command, succeeded.receipt?.command)
        val rejected = operation.copy(status = TransferStatus.Rejected, completedAt = now,
            failure = TransferFailure.InsufficientAvailableFunds)
        assertThrows(IllegalArgumentException::class.java) { rejected.copy(failure = TransferFailure.StorageFailure) }
        assertThrows(IllegalArgumentException::class.java) { succeeded.copy(completedAt = Instant.EPOCH) }
        assertThrows(IllegalArgumentException::class.java) { succeeded.copy(receipt = null) }
        assertThrows(IllegalArgumentException::class.java) { succeeded.copy(status = TransferStatus.Prepared) }
        assertThrows(IllegalArgumentException::class.java) { receipt.copy(creditId = command.debitId) }
        assertThrows(IllegalArgumentException::class.java) { receipt.copy(fee = command.amount) }
    }
}
