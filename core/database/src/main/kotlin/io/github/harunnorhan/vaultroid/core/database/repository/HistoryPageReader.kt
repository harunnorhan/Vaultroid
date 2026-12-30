package io.github.harunnorhan.vaultroid.core.database.repository

import io.github.harunnorhan.vaultroid.core.database.BankingSessionAccess.Grant
import io.github.harunnorhan.vaultroid.core.database.InvalidBankingData
import io.github.harunnorhan.vaultroid.core.database.checkAccess
import io.github.harunnorhan.vaultroid.core.database.dao.HISTORY_ACCOUNT_BATCH
import io.github.harunnorhan.vaultroid.core.database.dao.HistoryRow
import io.github.harunnorhan.vaultroid.core.database.dao.TransactionDao
import io.github.harunnorhan.vaultroid.core.database.dao.merchantPattern
import io.github.harunnorhan.vaultroid.core.database.entity.AccountEntity
import io.github.harunnorhan.vaultroid.core.database.mapper.encodeIdentity
import io.github.harunnorhan.vaultroid.core.database.mapper.encodeTransactionId
import io.github.harunnorhan.vaultroid.core.database.mapper.toDomain
import io.github.harunnorhan.vaultroid.core.domain.banking.Account
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountId
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult
import io.github.harunnorhan.vaultroid.core.domain.banking.Transaction
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionHistoryCursor
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionHistoryPage
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionHistoryQuery
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionHistoryScope
import io.github.harunnorhan.vaultroid.core.domain.banking.transactionHistoryOrder
import java.util.PriorityQueue

/** One Room snapshot per request, including membership, all account ranges and lookahead. */
internal class HistoryPageReader(
    private val dao: TransactionDao,
    private val grant: Grant,
    private val query: TransactionHistoryQuery,
    private val after: TransactionHistoryCursor?,
    private val pageSize: Int,
) {
    private val provider = grant.provider
    private val owner = encodeIdentity(grant.ownerId)
    private val direction = query.direction?.name
    private val category = query.category?.name
    private val status = query.status?.name
    private val start = query.fromInclusive?.epochSecond
    private val end = query.untilExclusive?.epochSecond
    private val search = merchantPattern(query.search)
    private val matches = query.matchingCategories.map { it.name }
    private val window = HistoryWindow(pageSize)

    suspend fun read(): BankingResult<TransactionHistoryPage> = dao.readSnapshot { accounts ->
        val membership = mutableListOf<Account>()
        val requested = query.effectiveAccountId
        var found = false
        suspend fun visit(row: AccountEntity) {
            val account = row.toDomain()
            if (account.ownerId != grant.ownerId || row.provider != provider) throw InvalidBankingData()
            if (after == null) membership.add(account)
            if (requested == null || requested == account.id) {
                found = true
                readAccount(row, account.id)
            }
        }

        // A narrowed all-account first page still needs the original picker choices.
        if (requested != null && (query.scope is TransactionHistoryScope.Pinned || after != null)) {
            grant.checkAccess()
            val account = accounts.find(provider, owner, encodeIdentity(requested.bankId), encodeIdentity(requested.value))
            if (account != null) visit(account)
        } else {
            var last: AccountEntity? = null
            do {
                grant.checkAccess()
                val batch = accounts.historyAccounts(provider, owner, last?.bankId.orEmpty(), last?.accountId)
                for (row in batch) visit(row.account)
                last = batch.lastOrNull()?.account
            } while (batch.size == HISTORY_ACCOUNT_BATCH)
        }
        grant.checkAccess()
        if (requested != null && !found) BankingResult.Failure.NotFound
        else BankingResult.Success(window.page(query, membership))
    }

    private suspend fun readAccount(account: AccountEntity, id: AccountId) {
        val bank = account.bankId
        val number = account.accountId
        var remaining = pageSize + 1
        fun accept(rows: List<HistoryRow>) {
            for (row in rows) {
                val transaction = row.transaction?.toDomain() ?: throw InvalidBankingData()
                if (transaction.id.accountId != id) throw InvalidBankingData()
                window.add(transaction)
            }
            remaining -= rows.size
        }

        grant.checkAccess()
        if (after == null) {
            accept(dao.firstRange(provider, owner, bank, number, direction, category, status, start, end,
                search, matches, remaining))
            return
        }
        val time = after.bookedAt
        val includeEqual = compareValuesBy(id, after.id.accountId, AccountId::bankId, AccountId::value) > 0
        accept(dao.tieRange(provider, owner, bank, number, direction, category, status, start, end,
            search, matches, remaining, time?.epochSecond, time?.nano, encodeTransactionId(after.id.value), includeEqual))
        if (time == null || remaining == 0) return

        grant.checkAccess()
        accept(dao.olderRange(provider, owner, bank, number, direction, category, status, start, end,
            search, matches, remaining, time.epochSecond, time.nano))
        if (remaining == 0 || start != null || end != null) return

        grant.checkAccess()
        accept(dao.undatedRange(provider, owner, bank, number, direction, category, status,
            search, matches, remaining))
    }
}

/** The worst retained candidate is at the head, so account count never increases the merge window. */
internal class HistoryWindow(private val pageSize: Int) {
    private val candidates = PriorityQueue(pageSize + 1, transactionHistoryOrder.reversed())

    fun add(transaction: Transaction) {
        if (candidates.size == pageSize + 1) {
            if (transactionHistoryOrder.compare(transaction, candidates.element()) >= 0) return
            candidates.remove()
        }
        candidates.add(transaction)
    }

    fun page(query: TransactionHistoryQuery, accounts: List<Account>): TransactionHistoryPage {
        val rows = candidates.sortedWith(transactionHistoryOrder).take(pageSize)
        val next = if (candidates.size > pageSize) {
            val last = rows.last()
            TransactionHistoryCursor(query, last.bookedAt, last.id)
        } else null
        return TransactionHistoryPage(rows, next, accounts)
    }
}
