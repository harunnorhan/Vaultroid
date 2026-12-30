package io.github.harunnorhan.vaultroid.core.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

@Entity(
    tableName = "transfer_operations",
    primaryKeys = ["provider", "ownerId", "operationId"],
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["provider", "ownerId", "bankId", "accountId"],
            childColumns = ["provider", "ownerId", "sourceBankId", "sourceAccountId"],
        ),
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["provider", "ownerId", "bankId", "accountId"],
            childColumns = ["provider", "ownerId", "destinationBankId", "destinationAccountId"],
        ),
        ForeignKey(
            entity = TransactionEntity::class,
            parentColumns = ["provider", "ownerId", "bankId", "accountId", "transactionId"],
            childColumns = ["provider", "ownerId", "sourceBankId", "sourceAccountId", "debitId"],
        ),
        ForeignKey(
            entity = TransactionEntity::class,
            parentColumns = ["provider", "ownerId", "bankId", "accountId", "transactionId"],
            childColumns = ["provider", "ownerId", "destinationBankId", "destinationAccountId", "creditId"],
        ),
    ],
    indices = [
        Index(
            name = "index_transfer_operations_debit",
            value = ["provider", "ownerId", "sourceBankId", "sourceAccountId", "debitId"],
            unique = true,
        ),
        Index(
            name = "index_transfer_operations_credit",
            value = ["provider", "ownerId", "destinationBankId", "destinationAccountId", "creditId"],
            unique = true,
        ),
        Index(
            name = "index_transfer_operations_recovery",
            value = ["provider", "ownerId", "createdSeconds", "createdNanos", "operationId"],
            orders = [Index.Order.ASC, Index.Order.ASC, Index.Order.DESC, Index.Order.DESC, Index.Order.DESC],
        ),
    ],
)
internal data class TransferOperationEntity(
    val provider: String,
    val ownerId: String,
    val operationId: String,
    val sourceBankId: String,
    val sourceAccountId: String,
    val destinationBankId: String,
    val destinationAccountId: String,
    val currency: String,
    val amountMinor: Long,
    val fingerprint: ByteArray,
    val status: String,
    val createdSeconds: Long,
    val createdNanos: Long,
    val completedSeconds: Long? = null,
    val completedNanos: Long? = null,
    val failure: String? = null,
    val sourceLabel: String? = null,
    val destinationLabel: String? = null,
    val debitId: ByteArray? = null,
    val creditId: ByteArray? = null,
) {
    override fun toString() = "TransferOperationEntity(redacted)"
}
