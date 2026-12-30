package io.github.harunnorhan.vaultroid.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import io.github.harunnorhan.vaultroid.core.database.InvalidBankingData
import io.github.harunnorhan.vaultroid.core.database.entity.DemoResetEntity

@Dao
internal abstract class DemoResetDao {
    @Insert
    abstract suspend fun insert(reset: DemoResetEntity)

    @Query("""
        SELECT CASE WHEN typeof(ticket) = 'text' THEN ticket ELSE '' END
        FROM demo_resets WHERE provider = :provider AND ownerId = :ownerId
    """)
    protected abstract suspend fun loadTicket(provider: String, ownerId: String): String?

    suspend fun ticket(provider: String, ownerId: String): String? =
        loadTicket(provider, ownerId)?.also { if (it.isBlank()) throw InvalidBankingData() }

    @Query("DELETE FROM demo_resets WHERE provider = :provider AND ownerId = :ownerId AND ticket = :ticket")
    abstract suspend fun delete(provider: String, ownerId: String, ticket: String): Int
}
