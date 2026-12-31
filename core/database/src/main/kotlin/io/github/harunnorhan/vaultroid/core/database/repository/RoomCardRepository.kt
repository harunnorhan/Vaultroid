package io.github.harunnorhan.vaultroid.core.database.repository

import androidx.room.withTransaction
import io.github.harunnorhan.vaultroid.core.database.BankingReadGuard
import io.github.harunnorhan.vaultroid.core.database.BankingWriteGuard
import io.github.harunnorhan.vaultroid.core.database.InvalidBankingData
import io.github.harunnorhan.vaultroid.core.database.MissingBankingRecord
import io.github.harunnorhan.vaultroid.core.database.VaultroidDatabase
import io.github.harunnorhan.vaultroid.core.database.admit
import io.github.harunnorhan.vaultroid.core.database.entity.CardEntity
import io.github.harunnorhan.vaultroid.core.database.mapper.encodeIdentity
import io.github.harunnorhan.vaultroid.core.database.mapper.storageValue
import io.github.harunnorhan.vaultroid.core.database.mapper.toDomain
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult
import io.github.harunnorhan.vaultroid.core.domain.banking.Card
import io.github.harunnorhan.vaultroid.core.domain.banking.CardId
import io.github.harunnorhan.vaultroid.core.domain.banking.CardRepository
import io.github.harunnorhan.vaultroid.core.domain.banking.CardStatus
import io.github.harunnorhan.vaultroid.core.domain.banking.CardStatusDecision
import io.github.harunnorhan.vaultroid.core.domain.banking.CardStatusDecision.Outcome
import java.time.Instant
import java.util.Collections
import kotlinx.coroutines.flow.Flow

internal class RoomCardRepository(
    private val reads: BankingReadGuard,
    private val writer: BankingWriteGuard,
    private val database: () -> VaultroidDatabase,
) : CardRepository {
    override fun observeCards(): Flow<BankingResult<List<Card>>> =
        reads.observe({ database().cards().changes() }) { grant ->
            val db = database()
            val snapshot = db.withTransaction { db.readCards(grant.provider, encodeIdentity(grant.ownerId)) }
            BankingResult.Success(Collections.unmodifiableList(snapshot))
        }

    // A reconciliation read must wait for any admitted write to finish.
    override suspend fun getCard(id: CardId) = writer.read { grant ->
        val db = database()
        db.withTransaction { db.readCard(grant.provider, encodeIdentity(grant.ownerId), id) }
    }

    override suspend fun setCardStatus(id: CardId, target: CardStatus, expectedRevision: Long) = writer.write { grant ->
        val db = database()
        val owner = encodeIdentity(grant.ownerId)
        db.withTransaction {
            val current = db.readCard(grant.provider, owner, id)
            val decision = when {
                current.status == target -> CardStatusDecision(current, Outcome.AlreadyAtTarget)
                current.revision != expectedRevision -> CardStatusDecision(current, Outcome.StaleRevision)
                expectedRevision == Long.MAX_VALUE -> throw InvalidBankingData()
                else -> {
                    val now = Instant.now()
                    grant.admit()
                    val changed = db.cards().setStatus(
                        grant.provider, owner, encodeIdentity(id.value), expectedRevision,
                        current.status.storageValue(), target.storageValue(), now.epochSecond, now.nano.toLong(),
                    )
                    if (changed != 1) throw InvalidBankingData()
                    val saved = db.readCard(grant.provider, owner, id)
                    if (saved != current.copy(status = target, revision = expectedRevision + 1, updatedAt = now)) {
                        throw InvalidBankingData()
                    }
                    CardStatusDecision(saved, Outcome.Applied)
                }
            }
            grant.admit()
            decision
        }
    }
}

/** Call inside a single transaction so account metadata and card status belong to one snapshot. */
internal suspend fun VaultroidDatabase.readCards(provider: String, owner: String): List<Card> =
    cards().list(provider, owner).map { linkedCard(it.card) }

private suspend fun VaultroidDatabase.readCard(provider: String, owner: String, id: CardId): Card {
    val row = cards().find(provider, owner, encodeIdentity(id.value)) ?: throw MissingBankingRecord()
    return linkedCard(row.card)
}

private suspend fun VaultroidDatabase.linkedCard(row: CardEntity): Card {
    val account = accounts().find(row.provider, row.ownerId, row.bankId, row.accountId) ?: throw InvalidBankingData()
    return row.toDomain(account.toDomain())
}
