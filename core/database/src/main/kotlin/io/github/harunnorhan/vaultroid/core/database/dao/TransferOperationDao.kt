package io.github.harunnorhan.vaultroid.core.database.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.Query
import io.github.harunnorhan.vaultroid.core.database.InvalidBankingData
import io.github.harunnorhan.vaultroid.core.database.entity.TransferOperationEntity

// Check the original SQLite classes before trusting any cursor conversions.
private const val OPERATION = """
    SELECT o.provider, o.ownerId, CAST(o.operationId AS TEXT) AS operationId,
        CAST(o.sourceBankId AS TEXT) AS sourceBankId, CAST(o.sourceAccountId AS TEXT) AS sourceAccountId,
        CAST(o.destinationBankId AS TEXT) AS destinationBankId,
        CAST(o.destinationAccountId AS TEXT) AS destinationAccountId,
        CAST(o.currency AS TEXT) AS currency, CAST(o.amountMinor AS INTEGER) AS amountMinor,
        CAST(o.fingerprint AS BLOB) AS fingerprint, CAST(o.status AS TEXT) AS status,
        CAST(o.createdSeconds AS INTEGER) AS createdSeconds, CAST(o.createdNanos AS INTEGER) AS createdNanos,
        CAST(o.completedSeconds AS INTEGER) AS completedSeconds, CAST(o.completedNanos AS INTEGER) AS completedNanos,
        CAST(o.failure AS TEXT) AS failure, CAST(o.sourceLabel AS TEXT) AS sourceLabel,
        CAST(o.destinationLabel AS TEXT) AS destinationLabel,
        CAST(o.debitId AS BLOB) AS debitId, CAST(o.creditId AS BLOB) AS creditId,
        typeof(o.provider) = 'text' AND typeof(o.ownerId) = 'text' AND typeof(o.operationId) = 'text'
        AND typeof(o.sourceBankId) = 'text' AND typeof(o.sourceAccountId) = 'text'
        AND typeof(o.destinationBankId) = 'text' AND typeof(o.destinationAccountId) = 'text'
        AND typeof(o.currency) = 'text' AND typeof(o.amountMinor) = 'integer'
        AND typeof(o.fingerprint) = 'blob' AND typeof(o.status) = 'text'
        AND typeof(o.createdSeconds) = 'integer' AND typeof(o.createdNanos) = 'integer'
        AND typeof(o.completedSeconds) IN ('integer', 'null') AND typeof(o.completedNanos) IN ('integer', 'null')
        AND typeof(o.failure) IN ('text', 'null') AND typeof(o.sourceLabel) IN ('text', 'null')
        AND typeof(o.destinationLabel) IN ('text', 'null')
        AND typeof(o.debitId) IN ('blob', 'null') AND typeof(o.creditId) IN ('blob', 'null') AS validStorage
    FROM transfer_operations o WHERE o.provider = :provider AND o.ownerId = :ownerId
"""

internal class OperationRow(@Embedded val operation: TransferOperationEntity, val validStorage: Boolean) {
    init {
        if (!validStorage) throw InvalidBankingData()
    }
}

@Dao
internal interface TransferOperationDao {
    @Insert
    suspend fun insert(operation: TransferOperationEntity)

    @Query(OPERATION + " AND o.operationId = :id")
    suspend fun find(provider: String, ownerId: String, id: String): OperationRow?

    @Query(OPERATION + """
        AND (o.createdSeconds < :seconds
          OR (o.createdSeconds = :seconds AND o.createdNanos < :nanos)
          OR (o.createdSeconds = :seconds AND o.createdNanos = :nanos AND o.operationId < :id)
          OR :seconds IS NULL)
        ORDER BY o.createdSeconds DESC, o.createdNanos DESC, o.operationId DESC LIMIT :limit
    """)
    suspend fun page(
        provider: String, ownerId: String, seconds: Long?, nanos: Long?, id: String?, limit: Int,
    ): List<OperationRow>

    @Query("""
        UPDATE transfer_operations SET status = 'SUCCEEDED', completedSeconds = :seconds, completedNanos = :nanos,
        sourceLabel = :sourceLabel, destinationLabel = :destinationLabel, debitId = :debit, creditId = :credit
        WHERE provider = :provider AND ownerId = :ownerId AND operationId = :id
          AND status = 'PREPARED' AND fingerprint = :fingerprint
    """)
    suspend fun succeed(
        provider: String, ownerId: String, id: String, fingerprint: ByteArray, seconds: Long, nanos: Long,
        sourceLabel: String, destinationLabel: String, debit: ByteArray, credit: ByteArray,
    ): Int

    @Query("""
        UPDATE transfer_operations SET status = 'REJECTED', completedSeconds = :seconds,
            completedNanos = :nanos, failure = :reason
        WHERE provider = :provider AND ownerId = :ownerId AND operationId = :id
          AND status = 'PREPARED' AND fingerprint = :fingerprint
    """)
    suspend fun reject(
        provider: String, ownerId: String, id: String, fingerprint: ByteArray,
        seconds: Long, nanos: Long, reason: String,
    ): Int

    @Query("SELECT EXISTS(SELECT 1 FROM transfer_operations WHERE provider = :provider AND ownerId = :ownerId)")
    suspend fun exists(provider: String, ownerId: String): Boolean

    @Query("DELETE FROM transfer_operations WHERE provider = :provider AND ownerId = :ownerId")
    suspend fun deletePartition(provider: String, ownerId: String): Int

    // Detect lost parent rows even if a file was previously modified with foreign keys disabled.
    @Query("""
        SELECT EXISTS (
            SELECT 1 FROM transactions t
            LEFT JOIN accounts a ON a.provider = t.provider AND a.ownerId = t.ownerId
                AND a.bankId = t.bankId AND a.accountId = t.accountId
            WHERE t.provider = :provider AND t.ownerId = :ownerId AND (
                a.accountId IS NULL OR typeof(t.transactionId) <> 'blob'
                OR length(t.transactionId) = 0 OR length(t.transactionId) % 2 <> 0
                OR (substr(t.transactionId, 1, length(:prefix)) = :prefix AND NOT EXISTS (
                    SELECT 1 FROM transfer_operations o WHERE o.provider = t.provider
                      AND o.ownerId = t.ownerId AND o.status = 'SUCCEEDED'
                      AND ((o.sourceBankId = t.bankId AND o.sourceAccountId = t.accountId
                            AND o.debitId = t.transactionId)
                        OR (o.destinationBankId = t.bankId AND o.destinationAccountId = t.accountId
                            AND o.creditId = t.transactionId))
                ))
            )
        )
    """)
    suspend fun hasOrphan(provider: String, ownerId: String, prefix: ByteArray): Boolean
}
