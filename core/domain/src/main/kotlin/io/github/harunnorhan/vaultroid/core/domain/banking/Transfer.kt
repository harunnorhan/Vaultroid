package io.github.harunnorhan.vaultroid.core.domain.banking

import java.time.Instant
import java.util.UUID

data class TransferOperationId(val value: String) {
    init {
        val uuid = try {
            UUID.fromString(value)
        } catch (_: IllegalArgumentException) {
            throw IllegalArgumentException("Invalid operation ID")
        }
        require(uuid.version() == 4 && uuid.variant() == 2 && uuid.toString() == value)
    }

    override fun toString() = "TransferOperationId(redacted)"

    companion object {
        fun random() = TransferOperationId(UUID.randomUUID().toString())
    }
}

data class TransferCommand(
    val operationId: TransferOperationId,
    val source: AccountId,
    val destination: AccountId,
    val amount: Money,
) {
    init {
        require(source != destination && amount.minorUnits > 0)
    }

    val debitId get() = TransactionId(source, "demo-transfer:v1:${operationId.value}:D")
    val creditId get() = TransactionId(destination, "demo-transfer:v1:${operationId.value}:C")
    override fun toString() = "TransferCommand(redacted)"
}

sealed interface TransferDecision

enum class TransferFailure : TransferDecision {
    InvalidAmount, UnsupportedPrecision, SameAccount, CurrencyMismatch, MissingAccount, UnauthorizedAccount,
    UnknownAvailableBalance, InsufficientBookedFunds, InsufficientAvailableFunds, ArithmeticOverflow,
    IdempotencyConflict, StorageFailure, UncertainOutcome,
}

enum class TransferStatus { Prepared, Succeeded, Rejected }

data class TransferReceipt(
    val command: TransferCommand,
    val sourceLabel: String,
    val destinationLabel: String,
    val fee: Money,
    val completedAt: Instant,
    val debitId: TransactionId,
    val creditId: TransactionId,
) {
    init {
        require(sourceLabel.isNotBlank() && destinationLabel.isNotBlank())
        require(fee == Money.zero(command.amount.currency))
        require(debitId == command.debitId && creditId == command.creditId)
    }

    override fun toString() = "TransferReceipt(redacted)"
}

data class TransferOperation(
    val command: TransferCommand,
    val createdAt: Instant,
    val status: TransferStatus,
    val completedAt: Instant? = null,
    val failure: TransferFailure? = null,
    val receipt: TransferReceipt? = null,
) : TransferDecision {
    init {
        when (status) {
            TransferStatus.Prepared -> require(completedAt == null && failure == null && receipt == null)
            TransferStatus.Succeeded -> {
                require(failure == null && receipt != null)
                require(receipt.command == command && completedAt == receipt.completedAt)
            }
            TransferStatus.Rejected -> {
                require(completedAt != null && receipt == null)
                require(
                    when (failure) {
                        TransferFailure.CurrencyMismatch, TransferFailure.UnknownAvailableBalance,
                        TransferFailure.InsufficientBookedFunds, TransferFailure.InsufficientAvailableFunds,
                        TransferFailure.ArithmeticOverflow -> true
                        else -> false
                    },
                )
            }
        }
    }

    override fun toString() = "TransferOperation(redacted)"
}
