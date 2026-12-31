package io.github.harunnorhan.vaultroid.core.database.demo

import androidx.room.withTransaction
import io.github.harunnorhan.vaultroid.core.database.BankingSessionAccess.Grant
import io.github.harunnorhan.vaultroid.core.database.DemoBankingStore
import io.github.harunnorhan.vaultroid.core.database.InvalidBankingData
import io.github.harunnorhan.vaultroid.core.database.VaultroidDatabase
import io.github.harunnorhan.vaultroid.core.database.checkAccess
import io.github.harunnorhan.vaultroid.core.database.mapper.encodeIdentity
import io.github.harunnorhan.vaultroid.core.database.mapper.toDomain
import io.github.harunnorhan.vaultroid.core.database.mapper.toEntity

internal class DemoDataInitializer(private val database: VaultroidDatabase) {
    suspend fun initialize(grant: Grant) {
        require(grant.provider == DemoBankingStore.PROVIDER)
        val owner = encodeIdentity(grant.ownerId)
        val accounts = database.accounts()
        val transactions = database.transactions()
        database.withTransaction {
            grant.checkAccess()
            val cards = database.cards()
            if (!accounts.exists(grant.provider, owner)) {
                if (transactions.exists(grant.provider, owner) || database.operations().exists(grant.provider, owner) ||
                    cards.exists(grant.provider, owner)
                ) throw InvalidBankingData()

                // Only the offline review profile has sample data. Other owners may have no accounts.
                if (grant.ownerId != DemoCardFixtures.OWNER) return@withTransaction
                val fixtures = DemoBankingFixtures(grant.ownerId)
                grant.checkAccess()
                accounts.insertAll(fixtures.accounts.map { it.toEntity(grant.provider) })
                grant.checkAccess()
                transactions.insertAll(fixtures.transactions.map { it.toEntity(grant.provider, grant.ownerId) })
                grant.checkAccess()
            }

            // A migrated partition already has accounts. Never replace a card or invent a missing parent.
            if (grant.ownerId != DemoCardFixtures.OWNER || cards.exists(grant.provider, owner)) return@withTransaction
            for (card in DemoCardFixtures.cards) {
                val parent = accounts.find(grant.provider, owner, card.bankId, card.accountId) ?: return@withTransaction
                card.toDomain(parent.toDomain())
            }
            grant.checkAccess()
            cards.insertAll(DemoCardFixtures.cards)
            grant.checkAccess()
        }
    }
}
