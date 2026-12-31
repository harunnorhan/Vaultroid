package io.github.harunnorhan.vaultroid.feature.cards

import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Failure
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Success
import io.github.harunnorhan.vaultroid.core.domain.banking.CardId
import io.github.harunnorhan.vaultroid.core.domain.banking.CardStatus
import io.github.harunnorhan.vaultroid.core.domain.banking.CardStatusDecision
import io.github.harunnorhan.vaultroid.core.domain.banking.CardStatusDecision.Outcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CardsViewModelTest {
    private val store = CardsStore()
    private val grant = CardsGrant()
    private lateinit var model: CardsViewModel
    private val state get() = model.state.value

    @Before
    fun setup() {
        Dispatchers.setMain(StandardTestDispatcher())
        model = CardsViewModel(store, grant)
    }

    @After
    fun teardown() {
        grant.ended.complete(Unit)
        model.pause()
        Dispatchers.resetMain()
    }

    @Test
    fun oneObservationRetainsSelectionAcrossDetailsAndRevalidatesAfterPause() = runTest {
        model.show(false, null)
        assertEquals(CardsContent.Loading, state.content)
        runCurrent()
        assertEquals(1, store.updates.subscriptionCount.value)
        assertEquals(physical.maskedAlias, state.selected?.alias)
        model.select(state, state.cards.last().key)
        model.show(true, virtual.id)
        model.show(false, null)
        assertEquals(virtual.label, state.selected?.label)
        assertEquals(1, store.updates.subscriptionCount.value)
        model.pause()
        runCurrent()
        assertTrue(state.cards.isEmpty())
        assertEquals(0, store.updates.subscriptionCount.value)
        model.show(false, null)
        runCurrent()
        assertEquals(virtual.label, state.selected?.label)
        assertEquals("CardUi(redacted)", state.selected.toString())
        assertFalse(state.toString().contains(virtual.displaySuffix))
        model.show(true, null)
        assertEquals(CardsContent.Missing, state.content)
        assertNull(state.selected)
        model.show(true, CardId("not-owned"))
        runCurrent()
        assertEquals(CardsContent.Missing, state.content)
        model.request(state)
        assertEquals(CardAction.Idle, state.action)
    }

    @Test
    fun selectionRoundTripCancelNavigationAndRevisionChangeInvalidateCallbacks() = runTest {
        model.show(false, null)
        runCurrent()
        model.request(state)
        val first = state
        model.select(state, state.cards.last().key)
        model.select(state, state.cards.first().key)
        model.request(state)
        model.confirm(first)
        val second = state
        model.cancel(second)
        model.request(state)
        model.confirm(second)
        val third = state
        model.show(true, physical.id)
        model.confirm(third)
        model.request(state)
        val fourth = state
        store.updates.emit(Success(listOf(frozen, virtual)))
        runCurrent()
        model.confirm(fourth)
        runCurrent()
        assertEquals(CardAction.Changed, state.action)
        assertEquals(0, store.calls)
        assertEquals(CardStatus.Frozen, state.selected?.status)
    }

    @Test
    fun consumeBeforeDispatchAndIgnoreDelayedObservation() = runTest {
        model.show(false, null)
        runCurrent()
        val delivered = CompletableDeferred<Unit>()
        store.change = { id, target, revision ->
            assertEquals(physical.id, id)
            assertEquals(CardStatus.Frozen, target)
            assertEquals(0L, revision)
            delivered.await()
            Success(CardStatusDecision(frozen, Outcome.Applied))
        }
        model.request(state)
        val reviewed = state
        repeat(3) { model.confirm(reviewed) }
        runCurrent()
        assertEquals(1, store.calls)
        assertEquals(CardAction.Submitting, state.action)
        assertEquals(CardStatus.Active, state.selected?.status)
        delivered.complete(Unit)
        runCurrent()
        assertEquals(CardAction.Applied, state.action)
        store.updates.emit(store.snapshot)
        runCurrent()
        assertEquals(CardStatus.Frozen, state.selected?.status)
        model.request(state)
        assertEquals(CardStatus.Active, (state.action as CardAction.Confirming).target)
    }

    @Test
    fun delayedResultCannotReplaceANewerObservation() = runTest {
        model.show(false, null)
        runCurrent()
        val delivered = CompletableDeferred<Unit>()
        store.change = { _, _, _ ->
            delivered.await()
            Success(CardStatusDecision(frozen, Outcome.Applied))
        }
        model.request(state)
        model.confirm(state)
        runCurrent()
        store.updates.emit(Success(listOf(physical.copy(revision = 2), virtual)))
        runCurrent()
        delivered.complete(Unit)
        runCurrent()
        assertEquals(CardStatus.Active, state.selected?.status)
        assertEquals(CardAction.Changed, state.action)
    }

    @Test
    fun unresolvedDeliveryAllowsOnlyReadOnlyReconciliation() = runTest {
        model.show(false, null)
        runCurrent()
        store.change = { _, _, _ -> Failure.Forbidden }
        store.lookup = Failure.Unavailable
        model.request(state)
        model.confirm(state)
        runCurrent()
        assertEquals(CardAction.Unresolved, state.action)
        model.select(state, state.cards.last().key)
        assertEquals(physical.label, state.selected?.label)
        assertEquals(CardAction.Unresolved, state.action)
        model.request(state)
        model.confirm(state)
        store.lookup = Success(frozen)
        model.retry(state)
        runCurrent()
        assertEquals(1, store.calls)
        assertEquals(2, store.reads)
        assertEquals(CardStatus.Frozen, state.selected?.status)
        assertEquals(CardAction.Changed, state.action)
    }

    @Test
    fun lostDeliveryAndUnchangedStatusNeverReportAnAppliedMutation() = runTest {
        model.show(false, null)
        runCurrent()
        store.change = { _, _, _ -> throw CancellationException("Lost delivery") }
        store.lookup = Success(physical)
        model.request(state)
        model.confirm(state)
        runCurrent()
        assertEquals(CardAction.Failed, state.action)
        assertEquals(1, store.reads)
        store.change = { _, _, _ -> Success(CardStatusDecision(physical.copy(revision = 2), Outcome.StaleRevision)) }
        model.request(state)
        model.confirm(state)
        runCurrent()
        assertEquals(CardAction.Changed, state.action)
        assertEquals(CardStatus.Active, state.selected?.status)
    }

    @Test
    fun emptyStorageUnavailableAndUnsupportedCapabilitiesAreDistinct() = runTest {
        model.show(false, null)
        store.snapshot = Failure.Unavailable
        runCurrent()
        assertEquals(CardsContent.Error, state.content)
        store.snapshot = Success(emptyList())
        model.retry(state)
        runCurrent()
        assertEquals(CardsContent.Empty, state.content)
        store.updates.emit(Success(listOf(physical.copy(revision = null))))
        runCurrent()
        assertFalse(requireNotNull(state.selected).canChangeStatus)
        model.request(state)
        assertEquals(CardAction.Idle, state.action)
        store.updates.emit(Success(listOf(physical.copy(account = physical.account.copy(ownerId = "other")))))
        runCurrent()
        assertEquals(CardsContent.Unavailable, state.content)
        assertTrue(state.cards.isEmpty())
    }

    @Test
    fun independentRevocationDropsProtectedDataAndLateMutation() = runTest {
        model.show(false, null)
        runCurrent()
        val blocked = CompletableDeferred<Unit>()
        store.change = { _, _, _ ->
            blocked.await()
            Success(CardStatusDecision(frozen, Outcome.Applied))
        }
        model.request(state)
        model.confirm(state)
        runCurrent()
        grant.ended.complete(Unit)
        assertFalse(model.canRender(state))
        runCurrent()
        blocked.complete(Unit)
        model.show(false, null)
        runCurrent()
        assertEquals(CardsContent.Invalidated, state.content)
        assertTrue(state.cards.isEmpty())
        assertEquals(0, store.reads)
        assertEquals(0, store.updates.subscriptionCount.value)
    }
}
