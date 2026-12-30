package io.github.harunnorhan.vaultroid.feature.transactions

import io.github.harunnorhan.vaultroid.core.domain.banking.Account
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountId
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountRepository
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Success
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode.EUR
import io.github.harunnorhan.vaultroid.core.domain.banking.Money
import io.github.harunnorhan.vaultroid.core.domain.banking.Transaction
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionCategory
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionHistoryCursor
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionHistoryPage
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionHistoryQuery
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionId
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionRepository
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionStatus
import io.github.harunnorhan.vaultroid.core.financialui.FinancialGrant
import java.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableSharedFlow

internal val account = Account(AccountId("A", "X"), "owner", "Daily", EUR, Money(1, EUR), null, Instant.EPOCH)
internal val all = TransactionsDestination(history = true)
internal val fixed = all.copy(fixed = true, accountId = account.id)

internal fun entry(index: Int) = Transaction(
    TransactionId(account.id, index.toString()), Money(index.toLong(), EUR),
    TransactionCategory.Transfer, TransactionStatus.Booked, null, null, Instant.EPOCH.minusSeconds(index.toLong()),
)

internal class HistoryFixture : AccountRepository, TransactionRepository, FinancialGrant {
    val changes = MutableSharedFlow<BankingResult<Unit>>(extraBufferCapacity = 10)
    val invalidation = CompletableDeferred<Unit>()
    var current = true
    val calls = mutableListOf<Pair<TransactionHistoryQuery, TransactionHistoryCursor?>>()
    val selections = mutableListOf<TransactionId>()
    var accountResult: BankingResult<Account> = Success(account)
    var lookup: suspend (TransactionId) -> BankingResult<Transaction> = { Success(entry(it.value.toInt())) }
    var load: suspend (TransactionHistoryQuery, TransactionHistoryCursor?) -> BankingResult<TransactionHistoryPage> =
        { _, _ -> page(listOf(entry(0))) }

    fun page(rows: List<Transaction>, next: TransactionHistoryCursor? = null) =
        Success(TransactionHistoryPage(rows, next, listOf(account)))

    fun first(query: TransactionHistoryQuery): Success<TransactionHistoryPage> {
        val rows = List(PAGE_SIZE, ::entry)
        return page(rows, TransactionHistoryCursor(query, rows.last().bookedAt, rows.last().id))
    }

    override fun isActive() = current && !invalidation.isCompleted
    override suspend fun isCurrent() = isActive()
    override suspend fun awaitInvalidation() = invalidation.await()
    override fun owns(account: Account) = account.ownerId == "owner"
    override fun observeAccounts(): Nothing = error("Unexpected duplicate observation")
    override suspend fun getAccount(id: AccountId) = accountResult
    override fun observePreview(accountId: AccountId?, limit: Int): Nothing = error("Unexpected preview")
    override fun observeTransactions(accountId: AccountId, limit: Int): Nothing = error("Unexpected preview")
    override fun observeHistoryChanges() = changes
    override suspend fun getHistoryPage(
        query: TransactionHistoryQuery, after: TransactionHistoryCursor?, pageSize: Int,
    ): BankingResult<TransactionHistoryPage> {
        check(pageSize == PAGE_SIZE)
        calls.add(query to after)
        return load(query, after)
    }

    override suspend fun getTransaction(id: TransactionId): BankingResult<Transaction> {
        selections.add(id)
        return lookup(id)
    }
}
