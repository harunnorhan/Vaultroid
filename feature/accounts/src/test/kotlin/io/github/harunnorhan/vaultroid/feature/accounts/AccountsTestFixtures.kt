package io.github.harunnorhan.vaultroid.feature.accounts

import io.github.harunnorhan.vaultroid.core.domain.banking.Account
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountId
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountRepository
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingPreview
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode.TRY
import io.github.harunnorhan.vaultroid.core.domain.banking.Money
import io.github.harunnorhan.vaultroid.core.domain.banking.Transaction
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionCategory
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionHistoryCursor
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionHistoryQuery
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionId
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionRepository
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionStatus
import io.github.harunnorhan.vaultroid.core.financialui.FinancialGrant
import java.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import org.junit.Assert.assertEquals

internal val daily = Account(
    AccountId("bank-A", "shared"), "sample", "Daily", TRY, Money(125, TRY), Money(90, TRY), Instant.EPOCH,
)
internal val savings = daily.copy(
    id = AccountId("bank-B", "shared"), label = "Savings", bookedBalance = Money(73, TRY), availableBalance = null,
)

internal fun item(account: Account, number: Int = 1) = Transaction(
    TransactionId(account.id, "item-$number"), Money(-number.toLong(), account.currency), TransactionCategory.Purchase,
    TransactionStatus.Booked, account.label, null, Instant.ofEpochSecond(1, number.toLong()),
)

internal class TestGrant : FinancialGrant {
    private val invalidated = CompletableDeferred<Unit>()
    var current = true
    var pause: CompletableDeferred<Unit>? = null
    override fun isActive() = !invalidated.isCompleted
    override suspend fun isCurrent(): Boolean {
        pause?.await()
        return isActive() && current
    }
    override suspend fun awaitInvalidation() = invalidated.await()
    override fun owns(account: Account) = account.ownerId == daily.ownerId
    fun revoke() = invalidated.complete(Unit)
}

internal class TestBanking : AccountRepository, TransactionRepository {
    val lists = mutableListOf<Observation<List<Account>>>()
    val histories = mutableListOf<PreviewObservation>()
    val selected = mutableListOf<AccountId>()

    override fun observeAccounts() = Observation<List<Account>>().also { lists.add(it) }
    override fun observeTransactions(accountId: AccountId, limit: Int): Nothing = error("Independent preview")
    override fun observePreview(accountId: AccountId?, limit: Int): Flow<BankingResult<BankingPreview>> {
        assertEquals(5, limit)
        selected.add(checkNotNull(accountId))
        return PreviewObservation(accountId).also { histories.add(it) }
    }

    override suspend fun getAccount(id: AccountId): Nothing = error("Unexpected single-account lookup")
    override suspend fun getTransaction(id: TransactionId): Nothing = error("Unexpected transaction lookup")
    override fun observeHistoryChanges(): Nothing = error("Unexpected history observation")
    override suspend fun getHistoryPage(
        query: TransactionHistoryQuery,
        after: TransactionHistoryCursor?,
        pageSize: Int,
    ): Nothing = error("Unexpected history page")
}

/** Retain the callback so a test can deliberately deliver a result after cancellation. */
internal open class Observation<T> : Flow<BankingResult<T>> {
    private lateinit var callback: FlowCollector<BankingResult<T>>
    var cancelled = false
        private set

    override suspend fun collect(collector: FlowCollector<BankingResult<T>>) {
        callback = collector
        try {
            awaitCancellation()
        } finally {
            cancelled = true
        }
    }

    suspend fun emit(value: BankingResult<T>) = callback.emit(value)
}

internal class PreviewObservation(private val selected: AccountId) : Observation<BankingPreview>() {
    suspend fun send(
        history: BankingResult<List<Transaction>>,
        accounts: List<Account> = listOf(daily, savings),
    ) {
        val windows = if (accounts.any { it.id == selected }) mapOf(selected to history) else emptyMap()
        emit(BankingResult.Success(BankingPreview(accounts, windows)))
    }
}
