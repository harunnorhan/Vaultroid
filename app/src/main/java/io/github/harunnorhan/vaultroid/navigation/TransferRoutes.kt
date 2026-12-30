package io.github.harunnorhan.vaultroid.navigation

import io.github.harunnorhan.vaultroid.core.domain.banking.AccountId
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferOperationId
import kotlinx.serialization.Serializable

@Serializable internal data object TransferGraph
@Serializable internal data object TransferDraft
@Serializable internal data object TransferReview
@Serializable internal data object TransferActivity

@Serializable
internal data class TransferFromAccount(val bank: String, val account: String) {
    constructor(id: AccountId) : this(encodeRoutePart(id.bankId), encodeRoutePart(id.value))
    fun source(origin: AccountId?) = decodeRouteAccount(bank, account)?.takeIf { it == origin }
    override fun toString() = "TransferFromAccount(redacted)"
}

@Serializable
internal data class TransferResult(val operationId: String) {
    override fun toString() = "TransferResult(redacted)"
}

@Serializable
internal data class TransferRecovery(val operationId: String) {
    override fun toString() = "TransferRecovery(redacted)"
}

@Serializable
internal data class TransferReceipt(val operationId: String) {
    override fun toString() = "TransferReceipt(redacted)"
}

internal fun decodeOperation(value: String?): TransferOperationId? = try {
    if (value?.length == 36) TransferOperationId(value) else null
} catch (_: IllegalArgumentException) {
    null
}
