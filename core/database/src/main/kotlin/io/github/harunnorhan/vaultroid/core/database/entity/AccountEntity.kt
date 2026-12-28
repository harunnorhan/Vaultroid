package io.github.harunnorhan.vaultroid.core.database.entity

import androidx.room.Entity

@Entity(
    tableName = "accounts",
    primaryKeys = ["provider", "ownerId", "bankId", "accountId"],
)
internal data class AccountEntity(
    val provider: String,
    val ownerId: String,
    val bankId: String,
    val accountId: String,
    val label: String,
    val currency: String,
    val bookedMinor: Long,
    val availableMinor: Long?,
    val updatedSeconds: Long,
    val updatedNanos: Long,
) {
    override fun toString(): String = "AccountEntity(redacted)"
}
