package io.github.harunnorhan.vaultroid.core.database.demo

import androidx.room.withTransaction
import io.github.harunnorhan.vaultroid.core.database.BankingSessionAccess.Grant
import io.github.harunnorhan.vaultroid.core.database.DemoBankingStore
import io.github.harunnorhan.vaultroid.core.database.InvalidBankingData
import io.github.harunnorhan.vaultroid.core.database.VaultroidDatabase
import io.github.harunnorhan.vaultroid.core.database.checkAccess
import io.github.harunnorhan.vaultroid.core.database.mapper.encodeIdentity
import io.github.harunnorhan.vaultroid.core.database.mapper.toEntity

internal class DemoDataInitializer(private val database: VaultroidDatabase) {
    suspend fun initialize(grant: Grant) {
        require(grant.provider == DemoBankingStore.PROVIDER)
        val owner = encodeIdentity(grant.ownerId)
        val accounts = database.accounts()
        val transactions = database.transactions()
        database.withTransaction {
            grant.checkAccess()
            if (accounts.exists(grant.provider, owner)) return@withTransaction
            grant.checkAccess()
            if (transactions.exists(grant.provider, owner) || database.operations().exists(grant.provider, owner)) {
                throw InvalidBankingData()
            }

            // Only the offline review profile has sample data. Other authorized owners can have no accounts.
            if (grant.ownerId != "demo-reviewer") return@withTransaction
            val fixtures = DemoBankingFixtures(grant.ownerId)
            grant.checkAccess()
            accounts.insertAll(fixtures.accounts.map { it.toEntity(grant.provider) })
            grant.checkAccess()
            transactions.insertAll(fixtures.transactions.map { it.toEntity(grant.provider, grant.ownerId) })
            grant.checkAccess()
        }
    }
}
