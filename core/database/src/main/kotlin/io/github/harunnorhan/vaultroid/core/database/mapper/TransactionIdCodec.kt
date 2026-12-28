package io.github.harunnorhan.vaultroid.core.database.mapper

import io.github.harunnorhan.vaultroid.core.database.InvalidBankingData
import java.nio.ByteBuffer
import java.util.Base64

/**
 * SQLite compares BLOBs bytewise. Big-endian code units give the same order as String.compareTo,
 * even for isolated surrogates, embedded NULs and a leading byte-order mark.
 */
internal fun encodeTransactionId(value: String): ByteArray = encodeCodeUnits(value)

internal fun decodeTransactionId(bytes: ByteArray): String =
    decodeCodeUnits(bytes).also { if (it.isBlank()) throw InvalidBankingData() }

// The other opaque fields use TEXT. Escape the marker itself and strings that can change
// when Android's SQLite bridge converts between UTF-16 and UTF-8.
internal fun encodeIdentity(value: String): String =
    if (value.startsWith('~') || value.any { it == '\u0000' || it == '\uFEFF' || it == '\uFFFE' || it.isSurrogate() }) {
        "~" + Base64.getEncoder().encodeToString(encodeCodeUnits(value))
    } else {
        value
    }

internal fun decodeIdentity(value: String): String {
    val decoded = if (value.startsWith('~')) {
        val bytes = try {
            Base64.getDecoder().decode(value.substring(1))
        } catch (_: IllegalArgumentException) {
            throw InvalidBankingData()
        }
        decodeCodeUnits(bytes)
    } else {
        value
    }
    // Reject aliases so distinct stored keys cannot resolve to the same identity.
    if (encodeIdentity(decoded) != value) throw InvalidBankingData()
    return decoded
}

private fun encodeCodeUnits(value: String): ByteArray {
    val buffer = ByteBuffer.allocate(value.length * Char.SIZE_BYTES)
    buffer.asCharBuffer().put(value)
    return buffer.array()
}

private fun decodeCodeUnits(bytes: ByteArray): String {
    if (bytes.size % Char.SIZE_BYTES != 0) throw InvalidBankingData()
    return ByteBuffer.wrap(bytes).asCharBuffer().toString()
}
