package io.github.harunnorhan.vaultroid.core.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

@Entity(
    tableName = "transactions",
    primaryKeys = ["provider", "ownerId", "bankId", "accountId", "transactionId"],
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["provider", "ownerId", "bankId", "accountId"],
            childColumns = ["provider", "ownerId", "bankId", "accountId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(
            name = "index_transactions_history",
            value = ["provider", "ownerId", "bankId", "accountId", "bookedSeconds", "bookedNanos", "transactionId"],
            orders = [
                Index.Order.ASC, Index.Order.ASC, Index.Order.ASC, Index.Order.ASC,
                Index.Order.DESC, Index.Order.DESC, Index.Order.ASC,
            ],
        ),
    ],
)
internal data class TransactionEntity(
    val provider: String,
    val ownerId: String,
    val bankId: String,
    val accountId: String,
    val transactionId: ByteArray,
    val amountMinor: Long,
    val currency: String,
    val category: String,
    val status: String,
    val merchant: String?,
    val providerReference: String?,
    val bookedSeconds: Long?,
    val bookedNanos: Long?,
) {
    override fun toString(): String = "TransactionEntity(redacted)"
}
