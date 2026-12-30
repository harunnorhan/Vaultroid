package io.github.harunnorhan.vaultroid.core.database.mapper

import io.github.harunnorhan.vaultroid.core.database.entity.TransferOperationEntity
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountId
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode
import io.github.harunnorhan.vaultroid.core.domain.banking.Money
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionId
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferCommand
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferFailure
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferOperation
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferOperationId
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferReceipt
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferStatus
import java.time.Instant

internal fun TransferCommand.prepared(provider: String, owner: String, at: Instant) = TransferOperationEntity(
    provider = provider,
    ownerId = encodeIdentity(owner),
    operationId = operationId.value,
    sourceBankId = encodeIdentity(source.bankId),
    sourceAccountId = encodeIdentity(source.value),
    destinationBankId = encodeIdentity(destination.bankId),
    destinationAccountId = encodeIdentity(destination.value),
    currency = amount.currency.name,
    amountMinor = amount.minorUnits,
    fingerprint = fingerprint(provider, owner),
    status = "PREPARED",
    createdSeconds = at.epochSecond,
    createdNanos = at.nano.toLong(),
)

internal fun TransferOperationEntity.toDomain(): TransferOperation = readPersisted {
    val owner = decodeIdentity(ownerId)
    require(provider.isNotBlank() && owner.isNotBlank())
    val command = TransferCommand(
        TransferOperationId(operationId),
        AccountId(decodeIdentity(sourceBankId), decodeIdentity(sourceAccountId)),
        AccountId(decodeIdentity(destinationBankId), decodeIdentity(destinationAccountId)),
        Money(amountMinor, CurrencyCode.fromCode(currency)),
    )
    require(fingerprint.contentEquals(command.fingerprint(provider, owner)))
    val state = when (status) {
        "PREPARED" -> TransferStatus.Prepared
        "REJECTED" -> TransferStatus.Rejected
        "SUCCEEDED" -> TransferStatus.Succeeded
        else -> throw IllegalArgumentException("Invalid transfer state")
    }
    val completedAt = if (completedSeconds == null && completedNanos == null) null
    else readInstant(requireNotNull(completedSeconds), requireNotNull(completedNanos))
    val receipt = if (state == TransferStatus.Succeeded) {
        TransferReceipt(
            command, requireNotNull(sourceLabel), requireNotNull(destinationLabel),
            Money.zero(command.amount.currency), requireNotNull(completedAt),
            TransactionId(command.source, decodeTransactionId(requireNotNull(debitId))),
            TransactionId(command.destination, decodeTransactionId(requireNotNull(creditId))),
        )
    } else {
        require(sourceLabel == null && destinationLabel == null && debitId == null && creditId == null)
        null
    }
    TransferOperation(
        command, readInstant(createdSeconds, createdNanos), state, completedAt,
        failure?.let { TransferFailure.valueOf(it) }, receipt,
    )
}
