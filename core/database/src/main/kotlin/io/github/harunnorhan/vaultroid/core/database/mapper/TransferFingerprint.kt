package io.github.harunnorhan.vaultroid.core.database.mapper

import io.github.harunnorhan.vaultroid.core.domain.banking.TransferCommand
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.security.MessageDigest

// The operation UUID is the lookup key. The fingerprint binds its immutable request and scope.
// Raw UTF-16 code units preserve opaque IDs, including isolated surrogates. Never use writeUTF.
internal fun TransferCommand.fingerprint(provider: String, owner: String): ByteArray {
    val buffer = ByteArrayOutputStream()
    DataOutputStream(buffer).use { output ->
        fun field(value: String) {
            output.writeInt(value.length)
            output.writeChars(value)
        }
        field("demo-transfer:v1")
        field(provider)
        field(owner)
        field(source.bankId)
        field(source.value)
        field(destination.bankId)
        field(destination.value)
        field(amount.currency.name)
        output.writeLong(amount.minorUnits)
        field("zero-fee:v1")
    }
    return byteArrayOf(1) + MessageDigest.getInstance("SHA-256").digest(buffer.toByteArray())
}
