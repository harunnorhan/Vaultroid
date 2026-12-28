package io.github.harunnorhan.vaultroid.core.domain.banking

import java.time.Instant

data class TransactionId(
    val accountId: AccountId,
    val value: String,
) {
    init {
        require(value.isNotBlank()) { "Transaction ID must be nonblank" }
    }

    override fun toString(): String = "TransactionId(redacted)"
}

enum class TransactionCategory { Transfer, Purchase, Fee, Unknown }

enum class TransactionStatus { Pending, Booked, Unknown }

enum class TransactionDirection { Incoming, Outgoing, Neutral }

/** Use Unknown for unrecognized classifications and preserve any supplied booking instant. */
data class Transaction(
    val id: TransactionId,
    val amount: Money,
    val category: TransactionCategory,
    val status: TransactionStatus,
    val merchant: String?,
    val providerReference: String?,
    val bookedAt: Instant?,
) {
    init {
        when (status) {
            TransactionStatus.Booked -> require(bookedAt != null) { "Booked transactions require a booking time" }
            TransactionStatus.Pending -> require(bookedAt == null) { "Pending transactions cannot have a booking time" }
            TransactionStatus.Unknown -> Unit
        }
    }

    val direction: TransactionDirection
        get() = when {
            amount.minorUnits > 0L -> TransactionDirection.Incoming
            amount.minorUnits < 0L -> TransactionDirection.Outgoing
            else -> TransactionDirection.Neutral
        }

    override fun toString(): String = "Transaction(redacted)"
}
