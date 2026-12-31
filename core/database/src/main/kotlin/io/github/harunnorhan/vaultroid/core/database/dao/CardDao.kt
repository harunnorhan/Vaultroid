package io.github.harunnorhan.vaultroid.core.database.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.Query
import io.github.harunnorhan.vaultroid.core.database.InvalidBankingData
import io.github.harunnorhan.vaultroid.core.database.VaultroidDatabase
import io.github.harunnorhan.vaultroid.core.database.entity.CardEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

// Check SQLite's original storage classes before trusting the cursor-safe projections.
private const val CARDS = """
    SELECT provider, ownerId, CAST(cardId AS TEXT) AS cardId, CAST(bankId AS TEXT) AS bankId,
        CAST(accountId AS TEXT) AS accountId, CAST(label AS TEXT) AS label,
        CAST(displaySuffix AS TEXT) AS displaySuffix, CAST(cardType AS TEXT) AS cardType,
        CAST(status AS TEXT) AS status, CAST(revision AS INTEGER) AS revision,
        CAST(updatedSeconds AS INTEGER) AS updatedSeconds, CAST(updatedNanos AS INTEGER) AS updatedNanos,
        typeof(provider) = 'text' AND typeof(ownerId) = 'text' AND typeof(cardId) = 'text'
        AND typeof(bankId) = 'text' AND typeof(accountId) = 'text' AND typeof(label) = 'text'
        AND typeof(displaySuffix) = 'text' AND typeof(cardType) = 'text' AND typeof(status) = 'text'
        AND typeof(revision) = 'integer' AND typeof(updatedSeconds) = 'integer'
        AND typeof(updatedNanos) = 'integer' AS validStorage
    FROM cards WHERE provider = :provider AND ownerId = :ownerId
"""

internal class CardRow(@Embedded val card: CardEntity, val validStorage: Boolean) {
    init {
        if (!validStorage) throw InvalidBankingData()
    }
}

@Dao
internal abstract class CardDao(private val database: VaultroidDatabase) {
    fun changes(): Flow<Unit> = database.invalidationTracker.createFlow("cards", "accounts").map { Unit }

    @Query("SELECT EXISTS(SELECT 1 FROM cards WHERE provider = :provider AND ownerId = :ownerId)")
    abstract suspend fun exists(provider: String, ownerId: String): Boolean

    @Query(CARDS + " ORDER BY cards.cardId")
    abstract suspend fun list(provider: String, ownerId: String): List<CardRow>

    @Query(CARDS + " AND cards.cardId = :cardId")
    abstract suspend fun find(provider: String, ownerId: String, cardId: String): CardRow?

    @Insert
    abstract suspend fun insertAll(cards: List<CardEntity>)

    @Query("""
        UPDATE cards SET status = :target, revision = revision + 1,
            updatedSeconds = :seconds, updatedNanos = :nanos
        WHERE provider = :provider AND ownerId = :ownerId AND cardId = :cardId
          AND revision = :expectedRevision AND status = :expectedStatus
          AND revision < 9223372036854775807
    """)
    abstract suspend fun setStatus(
        provider: String, ownerId: String, cardId: String, expectedRevision: Long,
        expectedStatus: String, target: String, seconds: Long, nanos: Long,
    ): Int

    @Query("""
        DELETE FROM cards WHERE provider = :provider AND ownerId = :ownerId
          AND EXISTS (SELECT 1 FROM demo_resets
                      WHERE provider = :provider AND ownerId = :ownerId AND ticket = :ticket)
    """)
    abstract suspend fun deleteMarked(provider: String, ownerId: String, ticket: String): Int
}
