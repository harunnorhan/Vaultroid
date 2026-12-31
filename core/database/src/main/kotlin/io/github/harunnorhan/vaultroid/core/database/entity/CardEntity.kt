package io.github.harunnorhan.vaultroid.core.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

@Entity(
    tableName = "cards",
    primaryKeys = ["provider", "ownerId", "cardId"],
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["provider", "ownerId", "bankId", "accountId"],
            childColumns = ["provider", "ownerId", "bankId", "accountId"],
        ),
    ],
    indices = [Index(name = "index_cards_account", value = ["provider", "ownerId", "bankId", "accountId"])],
)
internal data class CardEntity(
    val provider: String,
    val ownerId: String,
    val cardId: String,
    val bankId: String,
    val accountId: String,
    val label: String,
    val displaySuffix: String,
    val cardType: String,
    val status: String,
    val revision: Long,
    val updatedSeconds: Long,
    val updatedNanos: Long,
) {
    override fun toString() = "CardEntity(redacted)"
}
