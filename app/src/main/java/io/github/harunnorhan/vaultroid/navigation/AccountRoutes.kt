package io.github.harunnorhan.vaultroid.navigation

import io.github.harunnorhan.vaultroid.core.domain.banking.AccountId
import java.nio.ByteBuffer
import java.util.Base64
import kotlinx.serialization.Serializable

@Serializable
internal data object AccountsGraph

@Serializable
internal data object AccountList

/** Only the two opaque parts of the lookup key travel with the destination. */
@Serializable
internal data class AccountDetails(val bank: String, val account: String) {
    constructor(id: AccountId) : this(encodeRoutePart(id.bankId), encodeRoutePart(id.value))

    fun accountId(): AccountId? = decodeRouteAccount(bank, account)

    override fun toString() = "AccountDetails(redacted)"
}

internal fun decodeRouteAccount(bank: String, account: String): AccountId? {
    val bankId = decodeRoutePart(bank) ?: return null
    val value = decodeRoutePart(account) ?: return null
    return AccountId(bankId, value)
}

// Encode UTF-16 code units directly. UTF-8 conversion would replace isolated surrogates.
// The prefix also keeps the Navigation string sentinel "null" out of the representation.
internal fun encodeRoutePart(value: String): String {
    val buffer = ByteBuffer.allocate(value.length * Char.SIZE_BYTES)
    buffer.asCharBuffer().put(value)
    return "_" + Base64.getUrlEncoder().withoutPadding().encodeToString(buffer.array())
}

internal fun decodeRoutePart(part: String): String? {
    if (!part.startsWith('_')) return null
    val bytes = try {
        Base64.getUrlDecoder().decode(part.substring(1))
    } catch (_: IllegalArgumentException) {
        return null
    }
    if (bytes.size % Char.SIZE_BYTES != 0) return null
    val value = ByteBuffer.wrap(bytes).asCharBuffer().toString()
    return value.takeIf { it.isNotBlank() && encodeRoutePart(it) == part }
}
