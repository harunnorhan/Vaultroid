package io.github.harunnorhan.vaultroid.core.database.repository

import io.github.harunnorhan.vaultroid.core.database.BankingReadGuard
import io.github.harunnorhan.vaultroid.core.database.dao.TransactionDao
import io.github.harunnorhan.vaultroid.core.database.mapper.encodeIdentity
import io.github.harunnorhan.vaultroid.core.database.mapper.encodeTransactionId
import io.github.harunnorhan.vaultroid.core.database.mapper.toDomain
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountId
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingPreview
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Failure
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Success
import io.github.harunnorhan.vaultroid.core.domain.banking.Transaction
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionHistoryCursor
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionHistoryPage
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionHistoryQuery
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionId
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionRepository
import kotlinx.coroutines.flow.Flow

internal class RoomTransactionRepository(
    private val guard: BankingReadGuard,
    private val dao: () -> TransactionDao,
) : TransactionRepository {
    override fun observePreview(accountId: AccountId?, limit: Int): Flow<BankingResult<BankingPreview>> {
        require(limit in 1..50)
        return guard.observe({ dao().changes() }) { grant ->
            Success(BankingPreviewReader(dao(), grant).read(accountId, limit))
        }
    }

    override fun observeHistoryChanges(): Flow<BankingResult<Unit>> =
        guard.observe({ dao().changes() }) { Success(Unit) }

    override suspend fun getHistoryPage(
        query: TransactionHistoryQuery,
        after: TransactionHistoryCursor?,
        pageSize: Int,
    ): BankingResult<TransactionHistoryPage> {
        require(pageSize in 1..50)
        require(after == null || after.query == query)
        return guard.read { grant -> HistoryPageReader(dao(), grant, query, after, pageSize).read() }
    }

    override fun observeTransactions(accountId: AccountId, limit: Int): Flow<BankingResult<List<Transaction>>> {
        require(limit > 0)
        return guard.observe({ dao().changes() }) { grant ->
            val rows = dao().snapshot(
                grant.provider, encodeIdentity(grant.ownerId), encodeIdentity(accountId.bankId),
                encodeIdentity(accountId.value), limit,
            )
            if (rows.isEmpty()) Failure.NotFound else Success(rows.mapNotNull { it.transaction?.toDomain() })
        }
    }

    override suspend fun getTransaction(id: TransactionId): BankingResult<Transaction> = guard.read { grant ->
        val transaction = dao().find(
            grant.provider, encodeIdentity(grant.ownerId), encodeIdentity(id.accountId.bankId),
            encodeIdentity(id.accountId.value), encodeTransactionId(id.value),
        )
        if (transaction == null) Failure.NotFound else Success(transaction.toDomain())
    }
}
