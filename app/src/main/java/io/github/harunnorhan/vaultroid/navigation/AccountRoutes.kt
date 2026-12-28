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
    constructor(id: AccountId) : this(encode(id.bankId), encode(id.value))

    fun accountId(): AccountId? {
        val bankId = decode(bank) ?: return null
        val value = decode(account) ?: return null
        return AccountId(bankId, value)
    }

    override fun toString() = "AccountDetails(redacted)"
}

// Encode UTF-16 code units directly. UTF-8 conversion would replace isolated surrogates.
// The prefix also keeps the Navigation string sentinel "null" out of the representation.
private fun encode(value: String): String {
    val buffer = ByteBuffer.allocate(value.length * Char.SIZE_BYTES)
    buffer.asCharBuffer().put(value)
    return "_" + Base64.getUrlEncoder().withoutPadding().encodeToString(buffer.array())
}

private fun decode(part: String): String? {
    if (!part.startsWith('_')) return null
    val bytes = try {
        Base64.getUrlDecoder().decode(part.substring(1))
    } catch (_: IllegalArgumentException) {
        return null
    }
    if (bytes.size % Char.SIZE_BYTES != 0) return null
    val value = ByteBuffer.wrap(bytes).asCharBuffer().toString()
    return value.takeIf { it.isNotBlank() && encode(it) == part }
}
