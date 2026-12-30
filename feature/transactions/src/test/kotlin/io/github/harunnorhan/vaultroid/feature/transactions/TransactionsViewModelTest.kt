package io.github.harunnorhan.vaultroid.feature.transactions

import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Failure
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Success
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionCategory.Transfer
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionHistoryCursor
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionHistoryPage
import java.time.ZoneId
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TransactionsViewModelTest {
    private val backend = HistoryFixture()
    private lateinit var vm: TransactionsViewModel
    private val state get() = vm.state.value
    private val history get() = state.history

    @Before
    fun setup() {
        Dispatchers.setMain(StandardTestDispatcher())
        vm = TransactionsViewModel(backend, backend, backend)
    }

    @After
    fun tearDown() {
        vm.deactivate()
        Dispatchers.resetMain()
    }

    private fun send(action: TransactionsAction) = vm.act(action, state)

    @Test
    fun visitedRowsRemainAddressableUntilGraphDeactivation() = runTest {
        val total = 2_048
        val pages = (total + PAGE_SIZE - 1) / PAGE_SIZE
        // Generate only the requested slice. Do not retain a second copy of the traversal in the fake.
        backend.load = { query, after ->
            val start = after?.let { it.id.value.toInt() + 1 } ?: 0
            val end = minOf(start + PAGE_SIZE, total)
            val rows = (start until end).map(::entry)
            val next = if (end == total) null else TransactionHistoryCursor(query, rows.last().bookedAt, rows.last().id)
            backend.page(rows, next)
        }
        fun sample(stage: String, pagesRead: Int) {
            // The whole test JVM includes unrelated allocations. Only observable retention is asserted.
            val runtime = Runtime.getRuntime()
            runtime.gc()
            val bytes = runtime.totalMemory() - runtime.freeMemory()
            println("HistoryMemory stage=$stage pagesRead=$pagesRead retainedRows=${history.items.size} jvmUsedBytes=$bytes")
        }
        vm.show(all)
        runCurrent()
        backend.changes.emit(Success(Unit))
        for (page in 1..pages) {
            if (page > 1) send(TransactionsAction.Append)
            runCurrent()
            assertEquals(1, backend.calls.size)
            backend.calls.clear()
            assertEquals(minOf(page * PAGE_SIZE, total), history.items.size)
            if (page == 1) sample("first", page)
        }
        assertEquals(AppendStatus.EndReached, history.append)
        for (index in 0 until total) {
            assertEquals(entry(index).id, vm.transactionFor(history.items[index].row.key))
        }
        val first = history.items.first().row.key
        val last = history.items.last().row.key
        sample("end", pages)
        vm.deactivate()
        runCurrent()
        assertTrue(history.items.isEmpty())
        assertTrue(history.accounts.isEmpty())
        assertNull(vm.transactionFor(first))
        assertNull(vm.transactionFor(last))
        assertEquals(0, backend.changes.subscriptionCount.value)
        sample("deactivated", pages)
    }

    @Test
    fun initialSignalOwnsFirstLoadAndMutationDuringTypingCannotReviveAnOldQuery() = runTest {
        vm.show(all)
        vm.show(all)
        runCurrent()
        assertTrue(backend.calls.isEmpty())
        assertEquals(1, backend.changes.subscriptionCount.value)
        backend.changes.emit(Success(Unit))
        runCurrent()
        assertEquals(1, backend.calls.size)
        vm.environment(ZoneId.systemDefault(), mapOf(Transfer to "Transfer"))
        send(TransactionsAction.Search("x"))
        send(TransactionsAction.Search(" Trans "))
        backend.changes.emit(Success(Unit))
        advanceTimeBy(299)
        assertTrue(history.items.isEmpty())
        assertEquals(1, backend.calls.size)
        advanceTimeBy(1)
        runCurrent()
        assertEquals("Trans", backend.calls.last().first.search)
        assertEquals(setOf(Transfer), backend.calls.last().first.matchingCategories)
        send(TransactionsAction.Search("next"))
        send(TransactionsAction.SubmitSearch)
        runCurrent()
        assertEquals(3, backend.calls.size)
        send(TransactionsAction.Search("x".repeat(101)))
        assertTrue(history.invalidSearch)
        backend.changes.emit(Success(Unit))
        runCurrent()
        assertEquals(HistoryStatus.NoMatches, history.status)
        assertEquals(3, backend.calls.size)
        send(TransactionsAction.Search(""))
        runCurrent()
        assertEquals("", backend.calls.last().first.search)
        assertEquals(4, backend.calls.size)
    }

    @Test
    fun failedAppendKeepsTheExactCursorAndOnlyOneRetryCanWin() = runTest {
        val gate = CompletableDeferred<Unit>()
        backend.load = { query, after ->
            if (after == null) backend.first(query) else if (backend.calls.size == 2) {
                gate.await()
                Failure.Unavailable
            } else backend.page(listOf(entry(PAGE_SIZE)))
        }
        vm.show(all)
        runCurrent()
        backend.changes.emit(Success(Unit))
        runCurrent()
        val first = history.items
        send(TransactionsAction.Append)
        send(TransactionsAction.Append)
        runCurrent()
        assertEquals(AppendStatus.Loading, history.append)
        gate.complete(Unit)
        runCurrent()
        assertEquals(AppendStatus.Failed, history.append)
        assertEquals(first, history.items)
        val failure = state
        repeat(2) { vm.act(TransactionsAction.RetryAppend, failure) }
        runCurrent()
        assertEquals(3, backend.calls.size)
        assertEquals(backend.calls[1], backend.calls[2])
        assertEquals(PAGE_SIZE + 1, history.items.size)
        assertEquals(AppendStatus.EndReached, history.append)
        assertEquals(PAGE_SIZE, first.size)
    }

    @Test
    fun discardedAppendAndOldKeysCannotPublishIntoIdenticalQueryAfterReset() = runTest {
        val gate = CompletableDeferred<Unit>()
        backend.load = { query, after ->
            if (after == null) backend.first(query) else withContext(NonCancellable) {
                gate.await()
                backend.page(listOf(entry(99)))
            }
        }
        vm.show(all)
        runCurrent()
        backend.changes.emit(Success(Unit))
        runCurrent()
        val old = history.items.first().row.key
        send(TransactionsAction.Append)
        runCurrent()
        send(TransactionsAction.Filter(HistoryFilters(category = Transfer)))
        send(TransactionsAction.Reset)
        runCurrent()
        gate.complete(Unit)
        runCurrent()
        assertNull(vm.transactionFor(old))
        assertEquals(PAGE_SIZE, history.items.size)
        assertEquals(AppendStatus.Idle, history.append)
    }

    @Test
    fun transferCommitDuringAppendRestartsFilteredPinnedHistoryAndRejectsLateRows() = runTest {
        val release = CompletableDeferred<Unit>()
        backend.load = { query, cursor ->
            if (cursor == null) backend.first(query) else withContext(NonCancellable) {
                release.await()
                backend.page(listOf(entry(PAGE_SIZE)))
            }
        }
        vm.show(fixed)
        runCurrent()
        backend.changes.emit(Success(Unit))
        runCurrent()
        val filters = HistoryFilters(category = Transfer)
        send(TransactionsAction.Filter(filters))
        runCurrent()
        val prior = history.items.first().row.key
        val priorGeneration = history.generation
        send(TransactionsAction.Append)
        runCurrent()
        assertEquals(AppendStatus.Loading, history.append)
        assertTrue(backend.calls.last().second != null)

        val debit = entry(-1)
        backend.load = { _, _ -> backend.page(listOf(debit)) }
        backend.changes.emit(Success(Unit))
        runCurrent()
        release.complete(Unit)
        runCurrent()

        val (request, cursor) = backend.calls.last()
        assertEquals(account.id, request.effectiveAccountId)
        assertEquals(Transfer, request.category)
        assertEquals(filters, history.filters)
        assertTrue(history.generation > priorGeneration)
        assertNull(cursor)
        assertNull(vm.transactionFor(prior))
        assertEquals(debit.id, vm.transactionFor(history.items.single().row.key))
        assertEquals(AppendStatus.EndReached, history.append)
        assertEquals(1, backend.changes.subscriptionCount.value)
    }

    @Test
    fun initialRetryDraftCancellationAndResetPreserveMandatoryScope() = runTest {
        backend.load = { _, _ -> if (backend.calls.size == 1) Failure.Timeout else backend.page(emptyList()) }
        vm.show(fixed)
        runCurrent()
        backend.changes.emit(Success(Unit))
        runCurrent()
        assertEquals(HistoryStatus.Unavailable, history.status)
        val failed = state
        repeat(2) { vm.act(TransactionsAction.Retry, failed) }
        runCurrent()
        assertEquals(HistoryStatus.Empty, history.status)
        send(TransactionsAction.OpenFilters)
        send(TransactionsAction.EditDraft(HistoryFilters(category = Transfer)))
        vm.dismissFilters(state)
        assertNull(history.filters.category)
        assertEquals(2, backend.calls.size)
        send(TransactionsAction.OpenFilters)
        send(TransactionsAction.EditDraft(HistoryFilters(category = Transfer)))
        send(TransactionsAction.Apply)
        runCurrent()
        assertEquals(HistoryStatus.NoMatches, history.status)
        send(TransactionsAction.Reset)
        runCurrent()
        assertTrue(backend.calls.all { it.first.effectiveAccountId == account.id })
        assertEquals(HistoryStatus.Empty, history.status)
        vm.show(fixed.copy(accountId = null))
        send(TransactionsAction.Reset)
        runCurrent()
        assertEquals(4, backend.calls.size)
        assertFalse(vm.canRender(fixed, state))
    }

    @Test
    fun editingAfterAnObservationFailurePreservesRetryAndUsesTheLatestQuery() = runTest {
        vm.show(all)
        runCurrent()
        backend.changes.emit(Failure.Unavailable)
        runCurrent()
        send(TransactionsAction.Filter(HistoryFilters(category = Transfer)))
        send(TransactionsAction.Search("shop"))
        advanceTimeBy(400)
        assertEquals(HistoryStatus.Unavailable, history.status)
        assertTrue(backend.calls.isEmpty())
        send(TransactionsAction.Retry)
        runCurrent()
        backend.changes.emit(Success(Unit))
        runCurrent()
        assertEquals("shop", backend.calls.single().first.search)
        assertEquals(Transfer, backend.calls.single().first.category)
    }

    @Test
    fun accountRemovalDetectedByDetailsRetiresRowsBeforeTheRoomSignal() = runTest {
        vm.show(fixed)
        runCurrent()
        backend.changes.emit(Success(Unit))
        runCurrent()
        val key = history.items.single().row.key
        backend.accountResult = Failure.NotFound
        vm.show(fixed.copy(details = true, transactionId = entry(0).id))
        runCurrent()
        assertNull(vm.transactionFor(key))
        assertTrue(history.items.isEmpty() && history.accounts.isEmpty())
        assertEquals(DetailStatus.Missing, state.details.status)
        vm.show(fixed)
        assertEquals(HistoryStatus.Restricted, history.status)
        assertTrue(backend.selections.isEmpty())
    }

    @Test
    fun deniedAppendAlsoRevokesExpandedDetails() = runTest {
        backend.load = { query, after -> if (after == null) backend.first(query) else Failure.Forbidden }
        vm.show(fixed.copy(details = true, transactionId = entry(0).id))
        runCurrent()
        backend.changes.emit(Success(Unit))
        runCurrent()
        assertEquals(DetailStatus.Ready, state.details.status)
        send(TransactionsAction.Append)
        runCurrent()
        assertEquals(DetailStatus.Restricted, state.details.status)
        assertNull(state.details.item)
        assertTrue(history.items.isEmpty())
    }

    @Test
    fun datasetChangeClearsRemovedMembershipAndRevalidatesDetails() = runTest {
        vm.show(fixed.copy(details = true, transactionId = entry(0).id))
        runCurrent()
        backend.changes.emit(Success(Unit))
        runCurrent()
        assertEquals(history.items.single().row.key, state.details.item?.row?.key)
        backend.accountResult = Failure.NotFound
        backend.load = { _, _ -> Failure.NotFound }
        backend.changes.emit(Success(Unit))
        runCurrent()
        assertEquals(HistoryStatus.Restricted, history.status)
        assertEquals(DetailStatus.Missing, state.details.status)
        assertNull(state.details.item)
        assertTrue(history.items.isEmpty())
        assertEquals(1, backend.selections.size)
    }

    @Test
    fun sameIdentityAfterRapidReselectionRejectsLateResultsAndForeignAccounts() = runTest {
        val gate = CompletableDeferred<Unit>()
        val direct = TransactionsDestination(false, details = true, transactionId = entry(0).id)
        backend.lookup = { id ->
            if (backend.selections.size == 1) withContext(NonCancellable) {
                gate.await()
                Success(entry(0).copy(merchant = "Obsolete"))
            } else Success(entry(id.value.toInt()))
        }
        vm.show(direct)
        runCurrent()
        backend.changes.emit(Success(Unit))
        runCurrent()
        vm.show(direct.copy(transactionId = entry(1).id))
        runCurrent()
        vm.show(direct)
        runCurrent()
        gate.complete(Unit)
        runCurrent()
        assertEquals(DetailStatus.Ready, state.details.status)
        assertNull(state.details.item?.row?.merchant)
        assertTrue(backend.calls.isEmpty())
        backend.accountResult = Success(account.copy(ownerId = "other"))
        backend.changes.emit(Success(Unit))
        runCurrent()
        assertEquals(DetailStatus.Restricted, state.details.status)
        assertNull(state.details.item)
        assertEquals(3, backend.selections.size)
    }

    @Test
    fun unauthorizedOrMalformedPagesCannotBecomeEmptyOrRetainOldRows() = runTest {
        vm.show(all)
        runCurrent()
        backend.load = { _, _ ->
            Success(TransactionHistoryPage(listOf(entry(0), entry(0)), null, listOf(account)))
        }
        backend.changes.emit(Success(Unit))
        runCurrent()
        assertEquals(HistoryStatus.Unavailable, history.status)
        backend.load = { _, _ -> Failure.Unauthorized }
        send(TransactionsAction.Retry)
        runCurrent()
        assertEquals(HistoryStatus.Invalidated, history.status)
        assertTrue(history.items.isEmpty())
    }

    @Test
    fun offscreenWatcherErasesSearchAndCallbacksCannotResumeAfterRevocation() = runTest {
        vm.show(all)
        runCurrent()
        backend.changes.emit(Success(Unit))
        runCurrent()
        send(TransactionsAction.Search("private"))
        send(TransactionsAction.OpenFilters)
        val old = state
        backend.invalidation.complete(Unit)
        runCurrent()
        vm.act(TransactionsAction.SubmitSearch, old)
        vm.show(all)
        advanceTimeBy(400)
        assertEquals(HistoryStatus.Invalidated, history.status)
        assertEquals("", history.search)
        assertTrue(history.accounts.isEmpty())
        assertNull(history.draft)
        assertEquals(0, backend.changes.subscriptionCount.value)
        assertEquals(1, backend.calls.size)
    }
}
