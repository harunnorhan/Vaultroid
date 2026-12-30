package io.github.harunnorhan.vaultroid.core.database.mapper

import io.github.harunnorhan.vaultroid.core.database.InvalidBankingData
import io.github.harunnorhan.vaultroid.core.database.entity.AccountEntity
import io.github.harunnorhan.vaultroid.core.database.entity.TransactionEntity
import io.github.harunnorhan.vaultroid.core.domain.banking.Account
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountId
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode
import io.github.harunnorhan.vaultroid.core.domain.banking.Money
import io.github.harunnorhan.vaultroid.core.domain.banking.Transaction
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionCategory
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionId
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionStatus
import java.time.DateTimeException
import java.time.Instant

internal fun Account.toEntity(provider: String) = AccountEntity(
    provider = provider,
    ownerId = encodeIdentity(ownerId),
    bankId = encodeIdentity(id.bankId),
    accountId = encodeIdentity(id.value),
    label = label,
    currency = currency.name,
    bookedMinor = bookedBalance.minorUnits,
    availableMinor = availableBalance?.minorUnits,
    updatedSeconds = updatedAt.epochSecond,
    updatedNanos = updatedAt.nano.toLong(),
)

internal fun Transaction.toEntity(provider: String, ownerId: String) = TransactionEntity(
    provider = provider,
    ownerId = encodeIdentity(ownerId),
    bankId = encodeIdentity(id.accountId.bankId),
    accountId = encodeIdentity(id.accountId.value),
    transactionId = encodeTransactionId(id.value),
    amountMinor = amount.minorUnits,
    currency = amount.currency.name,
    category = category.name,
    status = status.name,
    merchant = merchant,
    providerReference = providerReference?.let(::encodeIdentity),
    bookedSeconds = bookedAt?.epochSecond,
    bookedNanos = bookedAt?.nano?.toLong(),
)

internal fun AccountEntity.toDomain(): Account = readPersisted {
    require(provider.isNotBlank())
    val code = CurrencyCode.fromCode(currency)
    Account(
        id = AccountId(decodeIdentity(bankId), decodeIdentity(accountId)),
        ownerId = decodeIdentity(ownerId),
        label = label,
        currency = code,
        bookedBalance = Money(bookedMinor, code),
        availableBalance = availableMinor?.let { Money(it, code) },
        updatedAt = readInstant(updatedSeconds, updatedNanos),
    )
}

internal fun TransactionEntity.toDomain(): Transaction = readPersisted {
    require(provider.isNotBlank() && decodeIdentity(ownerId).isNotBlank())
    val account = AccountId(decodeIdentity(bankId), decodeIdentity(accountId))
    Transaction(
        id = TransactionId(account, decodeTransactionId(transactionId)),
        amount = Money(amountMinor, CurrencyCode.fromCode(currency)),
        category = TransactionCategory.entries.firstOrNull { it.name == category } ?: TransactionCategory.Unknown,
        status = TransactionStatus.entries.firstOrNull { it.name == status } ?: TransactionStatus.Unknown,
        merchant = merchant,
        providerReference = providerReference?.let(::decodeIdentity),
        bookedAt = if (bookedSeconds == null && bookedNanos == null) {
            null
        } else {
            readInstant(requireNotNull(bookedSeconds), requireNotNull(bookedNanos))
        },
    )
}

internal fun readInstant(seconds: Long, nanos: Long): Instant {
    // ofEpochSecond normalizes out-of-range adjustments, which would change corrupted data.
    require(nanos in 0L..999_999_999L)
    return Instant.ofEpochSecond(seconds, nanos)
}

internal inline fun <T> readPersisted(decode: () -> T): T = try {
    decode()
} catch (_: IllegalArgumentException) {
    throw InvalidBankingData()
} catch (_: DateTimeException) {
    throw InvalidBankingData()
}
