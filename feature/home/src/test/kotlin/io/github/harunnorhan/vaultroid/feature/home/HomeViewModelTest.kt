package io.github.harunnorhan.vaultroid.feature.home

import androidx.lifecycle.viewModelScope
import io.github.harunnorhan.vaultroid.core.domain.banking.Account
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountId
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountRepository
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Failure
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Success
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode.EUR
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {
    private val first = Account(
        AccountId("bank-a", "1"), "test-owner", "Everyday", TRY, Money(500, TRY), null, Instant.EPOCH,
    )
    private val second = first.copy(id = AccountId("bank-b", "1"), label = "Savings")
    private val banking = Banking()
    private val grant = Grant()
    private val models = mutableListOf<HomeViewModel>()

    @Before
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun tearDown() {
        models.forEach { it.viewModelScope.cancel() }
        Dispatchers.resetMain()
    }

    private fun model(access: Grant = grant, active: Boolean = true) = HomeViewModel(banking, banking, access).also {
        models.add(it)
        it.setActive(active)
    }

    @Test
    fun onlyTheActiveDashboardObservesAndReconcilesNewMembershipOnReturn() = runTest {
        val home = model(active = false)
        runCurrent()
        assertTrue(banking.accounts.isEmpty())
        home.setActive(true)
        home.setActive(true)
        runCurrent()
        val old = banking.accounts.single()
        old.send(Success(listOf(first, second)))
        runCurrent()
        val history = banking.history(first)
        history.send(Failure.Unavailable)
        val previous = home.state.value
        val oldKey = previous.accounts.first().key
        assertEquals(first.id, home.accountIdFor(oldKey))

        home.setActive(false)
        home.retry(previous)
        runCurrent()
        assertFalse(home.canRender(previous))
        assertTrue(old.cancelled)
        assertTrue(banking.transactions.all { it.second.cancelled })
        assertNull(home.accountIdFor(oldKey))
        old.send(Success(listOf(first)))
        history.send(Success(listOf(entry(first))))
        assertEquals(HomeUiState(), home.state.value)

        home.setActive(true)
        runCurrent()
        assertEquals(2, banking.accounts.size)
        assertEquals(2, banking.transactions.size)
        banking.accounts.last().send(Success(listOf(second)))
        runCurrent()
        assertEquals(3, banking.transactions.size)
        old.send(Failure.Unauthorized)
        history.send(Success(listOf(entry(first))))
        home.retry(previous)
        runCurrent()
        val current = home.state.value
        assertTrue(current.transactions.isEmpty())
        assertEquals(second.id, home.accountIdFor(current.accounts.single().key))
        assertNull(home.accountIdFor(oldKey))
        assertEquals(3, banking.transactions.size)
    }

    @Test
    fun inactiveHomeStillObservesInvalidationAndChecksExpiryBeforeResuming() = runTest {
        val home = populated()
        home.setActive(false)
        grant.revoke()
        runCurrent()
        assertCleared(home)
        home.setActive(true)
        val next = Grant()
        val expired = model(next, active = false)
        next.current = false
        expired.setActive(true)
        runCurrent()
        assertCleared(expired)
        assertEquals(1, banking.accounts.size)
    }

    @Test
    fun cardKeysIdentifyTheFullAccountAndNeverResolveMissingReaddedOrForeignSnapshots() = runTest {
        val home = populated()
        val accounts = banking.accounts.single()
        val firstKey = home.state.value.accounts.first().key
        val secondKey = home.state.value.accounts.last().key
        accounts.send(Success(listOf(second.copy(label = first.label), first)))
        assertEquals(second.id, home.accountIdFor(secondKey))
        assertEquals(first.id, home.accountIdFor(firstKey))
        accounts.send(Success(listOf(second)))
        assertNull(home.accountIdFor(firstKey))
        accounts.send(Success(listOf(first, second)))
        assertNull(home.accountIdFor(firstKey))
        assertEquals(first.id, home.accountIdFor(home.state.value.accounts.first().key))
        accounts.send(Success(listOf(second.copy(ownerId = "another-owner"))))
        assertEquals(SectionState.Restricted, home.state.value.accountState)
        assertTrue(home.state.value.accounts.isEmpty())
        assertTrue(home.state.value.transactions.isEmpty())
        assertNull(home.accountIdFor(secondKey))
    }

    @Test
    fun loadingAndConfirmedEmptyStatesRequireSuccessfulObservations() = runTest {
        val home = model()
        assertEquals(HomeUiState(), home.state.value)
        runCurrent()
        val accounts = banking.accounts.single()
        accounts.send(Success(emptyList()))
        assertEquals(SectionState.Ready, home.state.value.accountState)
        assertTrue(home.state.value.totals.isEmpty())
        assertTrue(banking.transactions.isEmpty())
        accounts.send(Success(listOf(first)))
        runCurrent()
        assertEquals(SectionState.Loading, home.state.value.historyState)
        assertEquals(first.bookedBalance, home.state.value.totals.single().amount)
        banking.history(first).send(Success(emptyList()))
        assertEquals(SectionState.Ready, home.state.value.historyState)
        assertTrue(home.state.value.transactions.isEmpty())
    }

    @Test
    fun balanceAndLabelUpdatesKeepCollectorsAndKeysWhileRemovedAccountsLoseTheirRows() = runTest {
        val home = populated()
        val initial = home.state.value
        val accounts = banking.accounts.single()
        val old = banking.history(first)
        val updated = first.copy(label = "Updated", bookedBalance = Money(600, TRY))
        accounts.send(Success(listOf(second, updated)))
        runCurrent()
        val refreshed = home.state.value
        assertEquals(2, banking.transactions.size)
        assertEquals(initial.accounts.first().key, refreshed.accounts.last().key)
        assertEquals("Updated", refreshed.accounts.last().label)
        assertEquals(Money(1_100, TRY), refreshed.totals.single().amount)
        assertEquals(initial.transactions, refreshed.transactions)
        assertEquals(2, refreshed.transactions.map { it.key }.distinct().size)
        accounts.send(Success(listOf(second)))
        runCurrent()
        assertTrue(old.cancelled)
        assertFalse(banking.history(second).cancelled)
        assertEquals("Savings", home.state.value.transactions.single().merchant)
        accounts.send(Success(listOf(first, second)))
        runCurrent()
        assertEquals(3, banking.transactions.size)
        old.send(Success(listOf(entry(first))))
        assertEquals("Savings", home.state.value.transactions.single().merchant)
        assertEquals(SectionState.Loading, home.state.value.historyState)
        banking.history(first).send(Success(listOf(entry(first))))
        assertEquals(SectionState.Ready, home.state.value.historyState)
        assertNotEquals(initial.accounts.first().key, home.state.value.accounts.first().key)
    }

    @Test
    fun onlyCurrentMergedPreviewKeysOpenTheFullCompositeTransaction() = runTest {
        val home = populated()
        val rows = home.state.value.transactions
        val firstKey = rows.first().key
        val secondKey = rows.last().key
        assertEquals(entry(first).id, home.transactionIdFor(firstKey))
        assertEquals(entry(second).id, home.transactionIdFor(secondKey))
        banking.history(second).send(Success((5 downTo 1).map { entry(second, it) }))
        assertNull(home.transactionIdFor(firstKey))
        assertNull(home.transactionIdFor(secondKey))
        val latest = home.state.value.transactions.first().key
        assertEquals(entry(second, 5).id, home.transactionIdFor(latest))
        home.setActive(false)
        assertNull(home.transactionIdFor(latest))
    }

    @Test
    fun previewReactsToMultipleAccountsAndBoundsTheMergedRows() = runTest {
        val home = populated()
        val incoming = (1..5).map { entry(first, it) }
        banking.history(first).send(Success(incoming.reversed()))
        banking.history(second).send(Success(listOf(entry(second, 6))))
        assertEquals(listOf(6L, 5L, 4L, 3L, 2L), home.state.value.transactions.map { it.bookedAt?.epochSecond })
        banking.accounts.single().send(Success(emptyList()))
        runCurrent()
        assertTrue(home.state.value.accounts.isEmpty())
        assertTrue(home.state.value.transactions.isEmpty())
        assertTrue(banking.transactions.all { it.second.cancelled })
    }

    @Test
    fun partialHistoryRetryReplacesOnlyTheFailedCollectorAndRejectsStaleCallbacks() = runTest {
        val home = populated()
        val broken = banking.history(second)
        broken.send(Failure.Unavailable)
        val failed = home.state.value
        assertEquals(SectionState.Unavailable, failed.historyState)
        assertEquals(SectionState.Ready, failed.accountState)
        assertEquals("Everyday", failed.transactions.single().merchant)
        home.retry(failed)
        home.retry(failed)
        runCurrent()
        assertEquals(3, banking.transactions.size)
        assertTrue(broken.cancelled)
        assertFalse(banking.history(first).cancelled)
        assertEquals(SectionState.Loading, home.state.value.historyState)
        broken.send(Success(listOf(entry(second))))
        assertEquals(failed.transactions, home.state.value.transactions)
        banking.history(second).send(Failure.Timeout)
        home.retry(failed)
        runCurrent()
        assertEquals(3, banking.transactions.size)
        home.retry(home.state.value)
        runCurrent()
        banking.history(second).send(Success(listOf(entry(second))))
        assertEquals(2, home.state.value.transactions.size)
        assertEquals(SectionState.Ready, home.state.value.historyState)
        assertEquals(1, banking.accounts.size)
    }

    @Test
    fun accountFailureCanRetryAndOnlyTransientErrorsKeepLabeledStaleBalances() = runTest {
        val home = model()
        runCurrent()
        val original = banking.accounts.single()
        original.send(Failure.Unavailable)
        assertEquals(SectionState.Unavailable, home.state.value.accountState)
        home.retry(home.state.value)
        runCurrent()
        assertTrue(original.cancelled)
        assertEquals(SectionState.Loading, home.state.value.accountState)
        original.send(Success(listOf(first)))
        assertTrue(home.state.value.accounts.isEmpty())
        val current = banking.accounts.last()
        current.send(Success(listOf(first)))
        runCurrent()
        banking.history(first).send(Success(listOf(entry(first))))
        val previousKey = home.state.value.accounts.single().key
        current.send(Failure.Offline)
        runCurrent()
        val stale = home.state.value
        assertEquals(SectionState.Stale, stale.accountState)
        assertEquals(first.bookedBalance, stale.totals.single().amount)
        assertNull(home.accountIdFor(previousKey))
        assertTrue(stale.transactions.isEmpty())
        assertTrue(banking.history(first).cancelled)
        home.retry(stale)
        runCurrent()
        banking.accounts.last().send(Success(listOf(first)))
        runCurrent()
        assertEquals(SectionState.Ready, home.state.value.accountState)
        assertNull(home.accountIdFor(previousKey))
        assertEquals(first.id, home.accountIdFor(home.state.value.accounts.single().key))
        banking.accounts.last().send(Failure.InvalidData)
        assertTrue(home.state.value.accounts.isEmpty())
        assertTrue(home.state.value.totals.isEmpty())
    }

    @Test
    fun inaccessibleHistoryAndAccountsNeverShowFormerOrCrossAccountData() = runTest {
        val home = populated()
        banking.history(first).send(Success(listOf(entry(second))))
        assertEquals("Savings", home.state.value.transactions.single().merchant)
        val oldKey = home.state.value.accounts.first().key
        banking.history(first).send(Failure.Forbidden)
        assertEquals(SectionState.Restricted, home.state.value.historyState)
        assertNull(home.accountIdFor(oldKey))
        assertEquals(second.label, home.state.value.accounts.single().label)
        home.retry(home.state.value)
        runCurrent()
        assertEquals(2, banking.transactions.size)
        banking.history(second).send(Failure.NotFound)
        assertEquals(SectionState.Restricted, home.state.value.accountState)
        assertTrue(home.state.value.accounts.isEmpty() && home.state.value.totals.isEmpty())
        assertTrue(home.state.value.transactions.isEmpty())
        banking.accounts.single().send(Failure.Forbidden)
        assertEquals(SectionState.Restricted, home.state.value.accountState)
        assertTrue(home.state.value.accounts.isEmpty())
        assertTrue(home.state.value.transactions.isEmpty())
    }

    @Test
    fun historyRemovalBeforeListFailureEvictsDeniedAmountsAndRequiresFreshKeysOnReinsertion() = runTest {
        val home = populated()
        val accounts = banking.accounts.single()
        val travel = first.copy(
            id = AccountId("bank-a", "2"), label = "Travel", currency = EUR, bookedBalance = Money(700, EUR),
        )
        accounts.send(Success(listOf(first, second, travel)))
        runCurrent()
        val original = home.state.value
        val oldKey = original.accounts.first().key
        val secondKey = original.accounts[1].key
        val removed = banking.history(first)
        removed.send(Failure.NotFound)
        runCurrent()
        assertTrue(removed.cancelled)
        assertFalse(banking.history(second).cancelled)
        assertNull(home.accountIdFor(oldKey))
        assertEquals(second.id, home.accountIdFor(secondKey))
        banking.history(travel).send(Success(emptyList()))
        val partial = home.state.value
        assertEquals(SectionState.Restricted, partial.historyState)
        assertEquals(listOf(second.label, travel.label), partial.accounts.map { it.label })
        assertEquals(second.label, partial.transactions.single().merchant)
        assertNull(partial.totals.single { it.currency == TRY }.amount)
        assertEquals(travel.bookedBalance, partial.totals.single { it.currency == EUR }.amount)

        accounts.send(Failure.Unavailable)
        val stale = home.state.value
        assertEquals(SectionState.Stale, stale.accountState)
        assertEquals(partial.accounts, stale.accounts)
        assertEquals(partial.totals, stale.totals)
        home.retry(stale)
        runCurrent()
        banking.accounts.last().send(Success(listOf(first, second)))
        runCurrent()
        val fresh = home.state.value
        assertEquals(first.bookedBalance + second.bookedBalance, fresh.totals.single().amount)
        assertNull(home.accountIdFor(oldKey))
        assertEquals(first.id, home.accountIdFor(fresh.accounts.first().key))
        removed.send(Failure.Forbidden)
        removed.send(Success(listOf(entry(first))))
        assertEquals(fresh, home.state.value)
    }

    @Test
    fun invalidationWithoutAnyUiCollectorClearsStateAndSameOwnerRegrantStartsFresh() = runTest {
        val old = populated()
        val oldKey = old.state.value.accounts.first().key
        val oldHistory = banking.history(second)
        oldHistory.send(Failure.Unavailable)
        val snapshot = old.state.value
        val oldAccounts = banking.accounts.single()
        grant.revoke()
        assertFalse(old.canRender())
        val fresh = model(Grant())
        old.retry(snapshot)
        assertNull(old.accountIdFor(oldKey))
        runCurrent()
        assertTrue(oldAccounts.cancelled)
        assertTrue(banking.transactions.all { it.second.cancelled })
        assertEquals(HomeUiState(), fresh.state.value)
        banking.accounts.last().send(Success(listOf(first)))
        runCurrent()
        oldAccounts.send(Success(listOf(second)))
        oldHistory.send(Success(listOf(entry(second))))
        assertCleared(old)
        assertEquals(2, banking.accounts.size)
        assertEquals(3, banking.transactions.size)
        assertEquals(first.id, fresh.accountIdFor(fresh.state.value.accounts.single().key))
        assertEquals(first.label, fresh.state.value.accounts.single().label)
    }

    @Test
    fun expiredGrantRejectsBothInitialReadAndLatePublicationBeforeWatcherRuns() = runTest {
        val expired = Grant().apply { current = false }
        val denied = model(expired)
        runCurrent()
        assertCleared(denied)
        assertTrue(banking.accounts.isEmpty())
        val home = populated()
        grant.current = false
        banking.history(first).send(Success(listOf(entry(first, 10))))
        runCurrent()
        assertCleared(home)
        assertTrue(banking.accounts.single().cancelled)
    }

    @Test
    fun unauthorizedFromOneChildPermanentlyRetiresTheDashboard() = runTest {
        val home = populated()
        banking.history(second).send(Failure.Unauthorized)
        runCurrent()
        assertCleared(home)
        assertTrue(banking.transactions.all { it.second.cancelled })
        banking.accounts.single().send(Success(listOf(first)))
        home.retry(home.state.value)
        runCurrent()
        assertCleared(home)
        assertEquals(1, banking.accounts.size)
    }

    private fun assertCleared(home: HomeViewModel) {
        assertFalse(home.canRender())
        val state = home.state.value
        assertEquals(SectionState.Invalidated, state.accountState)
        assertEquals(SectionState.Invalidated, state.historyState)
        assertTrue(state.accounts.isEmpty() && state.transactions.isEmpty() && state.totals.isEmpty())
    }

    private suspend fun TestScope.populated(): HomeViewModel {
        val home = model()
        runCurrent()
        banking.accounts.single().send(Success(listOf(first, second)))
        runCurrent()
        banking.history(first).send(Success(listOf(entry(first))))
        banking.history(second).send(Success(listOf(entry(second))))
        return home
    }

    private fun entry(account: Account, index: Int = 0) = Transaction(
        TransactionId(account.id, "transaction-$index"), Money(1, TRY), TransactionCategory.Transfer,
        TransactionStatus.Booked, account.label, null, Instant.ofEpochSecond(index.toLong()),
    )

    private class Grant : FinancialGrant {
        private val invalidation = CompletableDeferred<Unit>()
        var current = true
        override fun isActive() = !invalidation.isCompleted
        override suspend fun isCurrent() = current && isActive()
        override fun owns(account: Account) = account.ownerId == "test-owner"
        override suspend fun awaitInvalidation() = invalidation.await()
        fun revoke() = invalidation.complete(Unit)
    }

    private class Banking : AccountRepository, TransactionRepository {
        val accounts = mutableListOf<Read<Account>>()
        val transactions = mutableListOf<Pair<AccountId, Read<Transaction>>>()
        fun history(account: Account) = transactions.last { it.first == account.id }.second
        override fun observeAccounts() = Read<Account>().also { accounts.add(it) }
        override fun observeTransactions(accountId: AccountId, limit: Int): Flow<BankingResult<List<Transaction>>> {
            assertEquals(5, limit)
            return Read<Transaction>().also { transactions.add(accountId to it) }
        }

        override suspend fun getAccount(id: AccountId): Nothing = error("Unexpected single-account read")
        override suspend fun getTransaction(id: TransactionId): Nothing = error("Unexpected single-transaction read")
        override fun observeHistoryChanges(): Nothing = error("Unexpected history observation")
        override suspend fun getHistoryPage(
            query: TransactionHistoryQuery,
            after: TransactionHistoryCursor?,
            pageSize: Int,
        ): Nothing = error("Unexpected history page")
    }

    // Deliberately retain the callback so tests can deliver a late result even after cancellation.
    private class Read<T> : Flow<BankingResult<List<T>>> {
        private lateinit var callback: FlowCollector<BankingResult<List<T>>>
        var cancelled = false
            private set

        override suspend fun collect(collector: FlowCollector<BankingResult<List<T>>>) {
            callback = collector
            try {
                awaitCancellation()
            } finally {
                cancelled = true
            }
        }

        suspend fun send(result: BankingResult<List<T>>) = callback.emit(result)
    }
}
