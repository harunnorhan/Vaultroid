package io.github.harunnorhan.vaultroid.feature.accounts

import io.github.harunnorhan.vaultroid.core.domain.banking.AccountId
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Failure
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Success
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode.JPY
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode.TRY
import io.github.harunnorhan.vaultroid.core.domain.banking.Money
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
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
class AccountsViewModelTest {
    private val banking = TestBanking()
    private val grant = TestGrant()
    private lateinit var model: AccountsViewModel
    private val state get() = model.state.value
    private val list get() = state.list
    private val details get() = state.details
    private val snapshot = Success(listOf(savings, daily))

    @Before
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
        model = AccountsViewModel(banking, banking, grant)
    }

    @After
    fun tearDown() {
        model.deactivate()
        Dispatchers.resetMain()
    }

    @Test
    fun listAndHistoryBecomeEmptyOnlyAfterSuccessfulSnapshots() = runTest {
        assertEquals(AccountsUiState(), state)
        assertTrue(model.matchesList())
        runCurrent()
        val accounts = banking.lists.single()
        accounts.emit(Success(emptyList()))
        assertEquals(AccountsStatus.Ready, list.status)
        assertTrue(list.accounts.isEmpty())
        accounts.emit(snapshot)
        model.emphasize(TRY)
        model.emphasize(JPY)
        assertEquals(TRY, list.emphasized)
        assertEquals(2, list.accounts.size)
        assertTrue(banking.histories.isEmpty())
        assertEquals(savings.id, model.accountId(list.accounts.last().key))
        model.showDetails(savings.id)
        runCurrent()
        assertEquals(savings.label, details.account?.label)
        assertNull(details.account?.available)
        assertEquals(AccountsStatus.Loading, details.historyStatus)
        banking.histories.single().send(Success(emptyList()))
        assertEquals(AccountsStatus.Ready, details.historyStatus)
        assertTrue(details.transactions.isEmpty())
        model.showList()
        runCurrent()
        assertTrue(banking.histories.single().cancelled)
        assertTrue(model.matchesList())
        assertEquals(TRY, list.emphasized)
        assertEquals(AccountDetailsUiState(), details)
    }

    @Test
    fun directEntryWaitsForMembershipAndRetainsTheObserverAcrossMetadataUpdates() = runTest {
        model.showDetails(daily.id)
        runCurrent()
        assertEquals(AccountsStatus.Loading, details.status)
        assertTrue(banking.histories.isEmpty())
        val accounts = banking.lists.single()
        accounts.emit(snapshot)
        runCurrent()
        val history = banking.histories.single()
        val rows = (5 downTo 1).map { item(daily, it) }
        history.send(Success(rows))
        val key = details.account?.key
        model.showInformation(true)
        model.showDetails(daily.id)
        val changed = daily.copy(label = "Updated", bookedBalance = Money(9, TRY), updatedAt = daily.updatedAt.plusNanos(8))
        assertTrue(accounts.cancelled)
        history.send(Success(rows), listOf(changed, savings))
        runCurrent()
        assertEquals(key, details.account?.key)
        assertEquals(changed.label, details.account?.label)
        assertEquals(changed.bookedBalance, details.account?.booked)
        assertEquals(changed.updatedAt, details.updatedAt)
        assertTrue(details.showInformation)
        assertEquals(rows.map { it.bookedAt }, details.transactions.map { it.bookedAt })
        assertEquals(listOf(daily.id), banking.selected)
        assertFalse(history.cancelled)
    }

    @Test
    fun malformedMissingAndOutOfScopeSelectionsDiscloseNoDetailsOrHistory() = runTest {
        runCurrent()
        val accounts = banking.lists.single()
        accounts.emit(snapshot)
        for (id in listOf(null, AccountId("another-bank", daily.id.value))) {
            model.showDetails(id)
            assertTrue(model.matchesSelection(id))
            assertFalse(model.matchesList())
            assertEquals(AccountDetailsUiState(AccountsStatus.Missing), details)
        }
        accounts.emit(Success(listOf(daily.copy(ownerId = "another-owner"))))
        model.showDetails(daily.id)
        runCurrent()
        assertEquals(AccountsStatus.Restricted, list.status)
        assertTrue(list.accounts.isEmpty() && list.totals.isEmpty())
        assertEquals(AccountDetailsUiState(AccountsStatus.Missing), details)
        assertTrue(banking.histories.isEmpty())
    }

    @Test
    fun rapidABARejectsCancelledAndSuspendedResultsEvenWithTheSameAccountId() = runTest {
        populated()
        val first = banking.histories.single()
        val resume = CompletableDeferred<Unit>()
        grant.pause = resume
        launch { first.send(Success(listOf(item(daily, 5)))) }
        runCurrent()
        grant.pause = null
        model.showInformation(true)
        model.showDetails(savings.id)
        assertTrue(details.transactions.isEmpty())
        assertFalse(details.showInformation)
        runCurrent()
        val second = banking.histories.last()
        second.send(Success(listOf(item(savings))))
        model.showDetails(daily.id)
        runCurrent()
        assertEquals(listOf(daily.id, savings.id, daily.id), banking.selected)
        assertTrue(first.cancelled && second.cancelled)
        val latest = item(daily, 3)
        banking.histories.last().send(Success(listOf(latest)))
        resume.complete(Unit)
        runCurrent()
        first.send(Failure.Unauthorized)
        second.send(Failure.NotFound)
        assertEquals(latest.amount, details.transactions.single().amount)
        assertEquals(1, banking.lists.size)
    }

    @Test
    fun removalFromEitherStreamRequiresAFreshTapEvenWhenTheAccountReappears() = runTest {
        populated()
        for (fromHistory in listOf(false, true)) {
            val oldKey = requireNotNull(details.account).key
            val history = banking.histories.last()
            if (fromHistory) history.send(Failure.NotFound) else history.send(Success(emptyList()), listOf(savings))
            assertEquals(AccountDetailsUiState(AccountsStatus.Missing), details)
            assertNull(model.accountId(oldKey))
            // A history-first denial cannot certify the remaining currency subtotal.
            assertEquals(if (fromHistory) null else savings.bookedBalance, list.totals.single().amount)
            assertEquals(savings.label, list.accounts.single().label)
            runCurrent()
            assertTrue(history.cancelled)
            banking.lists.last().emit(snapshot)
            model.showDetails(daily.id)
            model.reselect(oldKey)
            history.send(Success(listOf(item(daily))))
            runCurrent()
            assertEquals(AccountDetailsUiState(AccountsStatus.Missing), details)
            val freshKey = list.accounts.first().key
            assertNotEquals(oldKey, freshKey)
            model.reselect(freshKey)
            runCurrent()
            assertEquals(AccountsStatus.Loading, details.historyStatus)
            assertEquals(freshKey, details.account?.key)
        }
        assertEquals(3, banking.histories.size)
    }

    @Test
    fun historyFailureIsIndependentAndOnlyTheCurrentAttemptCanRetry() = runTest {
        populated()
        val first = banking.histories.single()
        first.send(Success(listOf(item(savings))))
        assertTrue(details.transactions.isEmpty())
        assertEquals(AccountsStatus.Ready, details.status)
        assertEquals(AccountsStatus.Unavailable, details.historyStatus)
        val old = state
        model.retry(old)
        model.retry(old)
        runCurrent()
        assertTrue(first.cancelled)
        assertEquals(2, banking.histories.size)
        assertEquals(AccountsStatus.Loading, details.historyStatus)
        first.send(Success(listOf(item(daily))))
        assertTrue(details.transactions.isEmpty())
        banking.histories.last().send(Failure.Timeout)
        model.retry(old)
        runCurrent()
        assertEquals(2, banking.histories.size)
        model.retry(state)
        runCurrent()
        banking.histories.last().send(Success(listOf(item(daily))))
        assertEquals(1, details.transactions.size)
        assertEquals(3, banking.histories.size)
        assertTrue(banking.lists.single().cancelled)
        assertEquals(1, banking.histories.count { !it.cancelled })
    }

    @Test
    fun transientHistoryFailureOnlyKeepsVerifiedRowsForTheSameSelection() = runTest {
        populated()
        val original = details.transactions
        val first = banking.histories.single()
        first.send(Failure.RateLimited)
        assertEquals(AccountsStatus.Ready, details.status)
        assertEquals(AccountsStatus.Stale, details.historyStatus)
        assertEquals(original, details.transactions)
        val stale = state
        model.retry(stale)
        runCurrent()
        assertTrue(first.cancelled)
        assertTrue(details.transactions.isEmpty())
        val retry = banking.histories.last()
        retry.send(Failure.Timeout)
        assertEquals(AccountsStatus.Unavailable, details.historyStatus)
        retry.send(Success(listOf(item(daily))))
        retry.send(Failure.Offline)
        assertEquals(AccountsStatus.Stale, details.historyStatus)
        retry.send(Failure.InvalidData)
        assertEquals(AccountsStatus.Unavailable, details.historyStatus)
        assertTrue(details.transactions.isEmpty())
        retry.send(Success(listOf(item(daily))))
        retry.send(Failure.Offline)
        model.showDetails(savings.id)
        model.retry(stale)
        runCurrent()
        assertTrue(details.transactions.isEmpty())
        assertEquals(listOf(daily.id, daily.id, savings.id), banking.selected)
    }

    @Test
    fun balancesAndPreviewPublishTogetherAndNeverAttachStaleHistoryToNewBalances() = runTest {
        populated()
        val preview = banking.histories.single()
        val previous = state
        val debit = item(daily, 20)
        val changed = daily.copy(
            bookedBalance = daily.bookedBalance + debit.amount,
            availableBalance = checkNotNull(daily.availableBalance) + debit.amount,
            updatedAt = daily.updatedAt.plusSeconds(1),
        )
        val credited = savings.copy(bookedBalance = savings.bookedBalance - debit.amount)
        preview.send(Success(listOf(debit)), listOf(changed, credited))
        assertEquals(previous.list.totals, list.totals)
        assertEquals(changed.bookedBalance, list.accounts.first().booked)
        assertEquals(credited.bookedBalance, list.accounts.last().booked)
        assertEquals(changed.availableBalance, details.account?.available)
        assertEquals(debit.amount, details.transactions.single().amount)
        assertFalse(model.canRender(previous))
        preview.send(Failure.Timeout, listOf(daily, savings))
        assertEquals(daily.bookedBalance, details.account?.booked)
        assertEquals(AccountsStatus.Unavailable, details.historyStatus)
        assertTrue(details.transactions.isEmpty())
        assertTrue(banking.lists.single().cancelled)
        assertFalse(preview.cancelled)
    }

    @Test
    fun transientAccountFailureDisablesStaleRowsAndClearsHistoryUntilReauthorized() = runTest {
        populated()
        val accounts = banking.lists.single()
        val key = requireNotNull(details.account).key
        banking.histories.single().emit(Failure.Offline)
        runCurrent()
        assertEquals(AccountsStatus.Stale, list.status)
        assertEquals(AccountsStatus.Stale, details.status)
        assertEquals(daily.bookedBalance, details.account?.booked)
        assertNull(model.accountId(key))
        assertTrue(details.transactions.isEmpty() && banking.histories.single().cancelled)
        val stale = state
        model.retry(stale)
        runCurrent()
        assertTrue(accounts.cancelled)
        assertEquals(AccountsStatus.Loading, details.status)
        accounts.emit(snapshot)
        assertNull(details.account)
        val current = banking.lists.last()
        current.emit(Failure.Timeout)
        assertEquals(AccountsStatus.Unavailable, details.status)
        assertTrue(list.accounts.isEmpty())
        model.retry(stale)
        runCurrent()
        assertEquals(2, banking.lists.size)
        model.retry(state)
        runCurrent()
        val latest = banking.lists.last()
        latest.emit(snapshot)
        runCurrent()
        assertEquals(AccountsStatus.Ready, details.status)
        assertEquals(2, banking.histories.size)
        banking.histories.last().send(Success(emptyList()), listOf(daily, daily))
        assertEquals(AccountsStatus.Unavailable, list.status)
        assertTrue(list.accounts.isEmpty() && list.totals.isEmpty())
        assertNull(details.account)
    }

    @Test
    fun coveredDetailsDropObserversAndKeysUntilMembershipIsFresh() = runTest {
        populated()
        val accounts = banking.lists.single()
        val history = banking.histories.single()
        val oldKey = details.transactions.single().key
        assertEquals(item(daily).id, model.transactionIdFor(oldKey))
        val pending = CompletableDeferred<Unit>()
        grant.pause = pending
        launch { history.send(Success(listOf(item(daily, 5)))) }
        runCurrent()
        model.setActive(false)
        runCurrent()
        assertTrue(accounts.cancelled && history.cancelled)
        assertFalse(model.canRender())
        assertNull(model.transactionIdFor(oldKey))
        assertEquals(AccountsUiState(), state)

        grant.pause = null
        model.setActive(true)
        model.showDetails(daily.id)
        model.setActive(true)
        runCurrent()
        assertEquals(2, banking.lists.size)
        assertEquals(AccountsStatus.Loading, details.status)
        assertEquals(1, banking.histories.size)
        banking.lists.last().emit(snapshot)
        runCurrent()
        val current = banking.histories.last()
        current.send(Success(listOf(item(daily))))
        pending.complete(Unit)
        runCurrent()
        accounts.emit(Failure.Unauthorized)
        history.send(Failure.NotFound)
        assertEquals(item(daily).amount, details.transactions.single().amount)
        assertNull(model.transactionIdFor(oldKey))
        val key = details.transactions.single().key
        assertEquals(item(daily).id, model.transactionIdFor(key))
        current.send(Failure.Timeout)
        assertNull(model.transactionIdFor(key))

        model.setActive(false)
        model.setActive(true)
        model.showDetails(daily.id)
        runCurrent()
        banking.lists.last().emit(Success(listOf(savings)))
        runCurrent()
        assertEquals(AccountsStatus.Missing, details.status)
        assertEquals(2, banking.histories.size)
    }

    @Test
    fun coveredGraphStillWatchesRevocationAndChecksExpiryBeforeResume() = runTest {
        populated()
        model.setActive(false)
        grant.revoke()
        runCurrent()
        model.setActive(true)
        assertCleared()
        val next = TestGrant()
        model = AccountsViewModel(banking, banking, next)
        model.setActive(false)
        next.current = false
        model.setActive(true)
        runCurrent()
        assertCleared()
        assertEquals(1, banking.lists.size)
    }

    @Test
    fun revocationWithoutUiCollectorsClearsBothSectionsAndRejectsLateCallbacks() = runTest {
        populated()
        val history = banking.histories.single()
        history.send(Failure.Unavailable)
        val old = state
        grant.revoke()
        assertFalse(model.canRender())
        model.retry(old)
        runCurrent()
        history.send(Success(listOf(item(daily))))
        banking.lists.single().emit(snapshot)
        model.showDetails(savings.id)
        model.retry(old)
        runCurrent()
        assertTrue(history.cancelled && banking.lists.single().cancelled)
        assertEquals(1, banking.histories.size)
        assertCleared()
    }

    @Test
    fun expiryBeforePublicationRetiresTheGraphEvenBeforeTheWatcherRuns() = runTest {
        populated()
        grant.current = false
        banking.histories.single().send(Success(listOf(item(daily, 4))))
        assertCleared()
    }

    @Test
    fun unauthorizedOnEitherSectionIsTerminalForThatGraph() = runTest {
        populated()
        banking.histories.single().send(Failure.Unauthorized)
        assertCleared()
        model = AccountsViewModel(banking, banking, TestGrant())
        runCurrent()
        assertTrue(model.matchesList())
        assertEquals(AccountsUiState(), state)
        banking.lists.last().emit(Failure.Unauthorized)
        assertCleared()
    }

    private suspend fun TestScope.populated() {
        runCurrent()
        banking.lists.single().emit(snapshot)
        model.showDetails(daily.id)
        runCurrent()
        banking.histories.single().send(Success(listOf(item(daily))))
    }

    private fun assertCleared() {
        assertFalse(model.canRender())
        assertEquals(AccountListUiState(AccountsStatus.Invalidated), list)
        assertEquals(AccountDetailsUiState(AccountsStatus.Invalidated), details)
    }
}
