package io.github.harunnorhan.vaultroid.core.database.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.Query
import io.github.harunnorhan.vaultroid.core.database.InvalidBankingData
import io.github.harunnorhan.vaultroid.core.database.VaultroidDatabase
import io.github.harunnorhan.vaultroid.core.database.entity.AccountEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

// SQLite permits unexpected storage classes. Validate the originals and project cursor-safe types
// so even a BLOB in a numeric column reaches the rejection below instead of crashing getLong().
private const val ACCOUNT_QUERY = """
    SELECT provider, ownerId, CAST(bankId AS TEXT) AS bankId, CAST(accountId AS TEXT) AS accountId,
        CAST(label AS TEXT) AS label, CAST(currency AS TEXT) AS currency,
        CAST(bookedMinor AS INTEGER) AS bookedMinor, CAST(availableMinor AS INTEGER) AS availableMinor,
        CAST(updatedSeconds AS INTEGER) AS updatedSeconds, CAST(updatedNanos AS INTEGER) AS updatedNanos,
        typeof(bankId) = 'text' AND typeof(accountId) = 'text'
        AND typeof(label) = 'text' AND typeof(currency) = 'text'
        AND typeof(bookedMinor) = 'integer' AND typeof(availableMinor) IN ('integer', 'null')
        AND typeof(updatedSeconds) = 'integer' AND typeof(updatedNanos) = 'integer' AS validStorage
    FROM accounts WHERE provider = :provider AND ownerId = :ownerId
"""

internal class AccountRow(@Embedded val account: AccountEntity, val validStorage: Boolean) {
    init {
        if (!validStorage) throw InvalidBankingData()
    }
}

internal const val HISTORY_ACCOUNT_BATCH = 32

@Dao
internal abstract class AccountDao(private val database: VaultroidDatabase) {
    fun changes(): Flow<Unit> = database.invalidationTracker.createFlow("accounts").map { Unit }

    @Query("SELECT EXISTS(SELECT 1 FROM accounts WHERE provider = :provider AND ownerId = :ownerId)")
    abstract suspend fun exists(provider: String, ownerId: String): Boolean

    @Query(ACCOUNT_QUERY + " ORDER BY accounts.bankId, accounts.accountId")
    protected abstract suspend fun listRows(provider: String, ownerId: String): List<AccountRow>

    suspend fun list(provider: String, ownerId: String): List<AccountEntity> =
        listRows(provider, ownerId).map { it.account }

    // Membership is paged by the stored TEXT pair, independently of the decoded history order.
    @Query(
        ACCOUNT_QUERY + """
        AND accounts.bankId >= :bank
        AND (accounts.bankId > :bank OR :account IS NULL OR accounts.accountId > :account)
        ORDER BY accounts.bankId, accounts.accountId
        LIMIT """ + HISTORY_ACCOUNT_BATCH,
    )
    abstract suspend fun historyAccounts(
        provider: String,
        ownerId: String,
        bank: String,
        account: String?,
    ): List<AccountRow>

    @Query(ACCOUNT_QUERY + " AND bankId = :bankId AND accountId = :accountId")
    protected abstract suspend fun findRow(
        provider: String,
        ownerId: String,
        bankId: String,
        accountId: String,
    ): AccountRow?

    suspend fun find(provider: String, ownerId: String, bankId: String, accountId: String): AccountEntity? =
        findRow(provider, ownerId, bankId, accountId)?.account

    @Query("""
        UPDATE accounts SET bookedMinor = :booked, availableMinor = :available,
            updatedSeconds = :seconds, updatedNanos = :nanos
        WHERE provider = :provider AND ownerId = :ownerId AND bankId = :bankId AND accountId = :accountId
          AND currency = :currency AND bookedMinor = :previousBooked AND availableMinor IS :previousAvailable
    """)
    abstract suspend fun updateBalances(
        provider: String, ownerId: String, bankId: String, accountId: String, currency: String,
        previousBooked: Long, previousAvailable: Long?, booked: Long, available: Long?, seconds: Long, nanos: Long,
    ): Int

    @Insert
    abstract suspend fun insertAll(accounts: List<AccountEntity>)

    @Query("DELETE FROM accounts WHERE provider = :provider AND ownerId = :ownerId")
    abstract suspend fun deletePartition(provider: String, ownerId: String): Int
}
