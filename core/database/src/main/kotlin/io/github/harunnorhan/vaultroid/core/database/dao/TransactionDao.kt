package io.github.harunnorhan.vaultroid.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.withTransaction
import io.github.harunnorhan.vaultroid.core.database.VaultroidDatabase
import io.github.harunnorhan.vaultroid.core.database.entity.TransactionEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

// Validate before accepting a row. Cast only the cursor projection, never the key predicates or ordering.
internal const val TRANSACTION_COLUMNS = """
    SELECT t.provider, t.ownerId, t.bankId, t.accountId, CAST(t.transactionId AS BLOB) AS transactionId,
        CAST(t.amountMinor AS INTEGER) AS amountMinor, CAST(t.currency AS TEXT) AS currency,
        CAST(t.category AS TEXT) AS category, CAST(t.status AS TEXT) AS status,
        CAST(t.merchant AS TEXT) AS merchant, CAST(t.providerReference AS TEXT) AS providerReference,
        CAST(t.bookedSeconds AS INTEGER) AS bookedSeconds, CAST(t.bookedNanos AS INTEGER) AS bookedNanos,
        t.transactionId IS NULL OR (
        typeof(t.transactionId) = 'blob' AND typeof(t.amountMinor) = 'integer'
        AND typeof(t.currency) = 'text' AND typeof(t.category) = 'text' AND typeof(t.status) = 'text'
        AND typeof(t.merchant) IN ('text', 'null') AND typeof(t.providerReference) IN ('text', 'null')
        AND typeof(t.bookedSeconds) IN ('integer', 'null') AND typeof(t.bookedNanos) IN ('integer', 'null')
    ) AS validStorage
"""

private const val SCOPED_TRANSACTIONS = TRANSACTION_COLUMNS + """
    FROM accounts a LEFT JOIN transactions t
        ON t.provider = a.provider AND t.ownerId = a.ownerId
        AND t.bankId = a.bankId AND t.accountId = a.accountId
    WHERE a.provider = :provider AND a.ownerId = :ownerId AND a.bankId = :bankId AND a.accountId = :accountId
"""

// SQLite sorts NULL last for DESC. The BLOB key compares the original UTF-16 code units, including for ties.
internal const val HISTORY_QUERY = SCOPED_TRANSACTIONS + """
    ORDER BY t.bookedSeconds DESC, t.bookedNanos DESC, t.transactionId ASC
    LIMIT :limit
"""

@Dao
internal abstract class TransactionDao(private val database: VaultroidDatabase) {
    fun changes(): Flow<Unit> = database.invalidationTracker.createFlow("accounts", "transactions").map { Unit }

    suspend fun <T> readSnapshot(block: suspend (AccountDao) -> T): T =
        database.withTransaction { block(database.accounts()) }

    @Query(FIRST_RANGE)
    abstract suspend fun firstRange(
        provider: String, ownerId: String, bankId: String, accountId: String,
        direction: String?, category: String?, status: String?, start: Long?, endExclusive: Long?,
        search: String, matchingCategories: List<String>, limit: Int,
    ): List<HistoryRow>

    @Query(TIE_RANGE)
    abstract suspend fun tieRange(
        provider: String, ownerId: String, bankId: String, accountId: String,
        direction: String?, category: String?, status: String?, start: Long?, endExclusive: Long?,
        search: String, matchingCategories: List<String>, limit: Int,
        seconds: Long?, nanos: Int?, transactionId: ByteArray, includeEqual: Boolean,
    ): List<HistoryRow>

    @Query(OLDER_RANGE)
    abstract suspend fun olderRange(
        provider: String, ownerId: String, bankId: String, accountId: String,
        direction: String?, category: String?, status: String?, start: Long?, endExclusive: Long?,
        search: String, matchingCategories: List<String>, limit: Int,
        seconds: Long, nanos: Int,
    ): List<HistoryRow>

    @Query(UNDATED_RANGE)
    abstract suspend fun undatedRange(
        provider: String, ownerId: String, bankId: String, accountId: String,
        direction: String?, category: String?, status: String?,
        search: String, matchingCategories: List<String>, limit: Int,
    ): List<HistoryRow>

    @Query("SELECT EXISTS(SELECT 1 FROM transactions WHERE provider = :provider AND ownerId = :ownerId)")
    abstract suspend fun exists(provider: String, ownerId: String): Boolean

    @Query(HISTORY_QUERY)
    protected abstract suspend fun history(
        provider: String,
        ownerId: String,
        bankId: String,
        accountId: String,
        limit: Int,
    ): List<HistoryRow>

    suspend fun snapshot(
        provider: String,
        ownerId: String,
        bankId: String,
        accountId: String,
        limit: Int,
    ): List<HistoryRow> {
        require(limit > 0)
        return history(provider, ownerId, bankId, accountId, limit)
    }

    @Query(SCOPED_TRANSACTIONS + " AND t.transactionId = :transactionId")
    protected abstract suspend fun findRow(
        provider: String,
        ownerId: String,
        bankId: String,
        accountId: String,
        transactionId: ByteArray,
    ): HistoryRow?

    suspend fun find(
        provider: String,
        ownerId: String,
        bankId: String,
        accountId: String,
        transactionId: ByteArray,
    ): TransactionEntity? = findRow(provider, ownerId, bankId, accountId, transactionId)?.transaction

    @Insert
    abstract suspend fun insertAll(transactions: List<TransactionEntity>)
}
