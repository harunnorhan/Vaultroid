package io.github.harunnorhan.vaultroid.navigation

import io.github.harunnorhan.vaultroid.core.domain.banking.AccountId
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionId
import kotlinx.serialization.Serializable

@Serializable
internal data object TransactionsGraph

// A malformed account argument must never become the all-account destination.
@Serializable
internal data object AllTransactionHistory

@Serializable
internal data class AccountTransactionHistory(val bank: String, val account: String) {
    constructor(id: AccountId) : this(encodeRoutePart(id.bankId), encodeRoutePart(id.value))

    fun accountId(): AccountId? = decodeRouteAccount(bank, account)

    override fun toString() = "AccountTransactionHistory(redacted)"
}

@Serializable
internal data class TransactionDetails(val bank: String, val account: String, val transaction: String) {
    constructor(id: TransactionId) : this(
        encodeRoutePart(id.accountId.bankId), encodeRoutePart(id.accountId.value), encodeRoutePart(id.value),
    )

    fun transactionId(): TransactionId? {
        val accountId = decodeRouteAccount(bank, account) ?: return null
        val value = decodeRoutePart(transaction) ?: return null
        return TransactionId(accountId, value)
    }

    override fun toString() = "TransactionDetails(redacted)"
}
