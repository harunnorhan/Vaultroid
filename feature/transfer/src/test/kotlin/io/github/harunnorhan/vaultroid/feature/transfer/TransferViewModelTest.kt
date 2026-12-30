package io.github.harunnorhan.vaultroid.feature.transfer

import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Failure
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Success
import io.github.harunnorhan.vaultroid.core.domain.banking.ConfirmationMode
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferFailure
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferOperation
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferStatus
import java.time.Instant
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TransferViewModelTest {
    private val fixture = TransferTestFixtures()
    private lateinit var model: TransferViewModel
    private val state get() = model.state.value
    private val draft get() = state as TransferUiState.Draft
    private val review get() = state as TransferUiState.Review

    @Before
    fun setup() {
        Dispatchers.setMain(StandardTestDispatcher())
        model = TransferViewModel(fixture, fixture, fixture)
    }

    @After
    fun tearDown() {
        model.deactivate()
        Dispatchers.resetMain()
    }

    private fun type(amount: String) = amount.forEach { model.edit(TransferAction.Input(it, Locale.US), draft) }

    private fun TestScope.enter(amount: String = "100.25") {
        model.show(TransferDestination.Draft)
        runCurrent()
        model.edit(TransferAction.SelectSource(draft.sources.first().key), draft)
        model.edit(TransferAction.SelectDestination(draft.destinations.single().key), draft)
        type(amount)
    }

    private fun TestScope.openReview() {
        enter()
        assertTrue(model.review(draft))
        model.show(TransferDestination.Review)
        runCurrent()
    }

    @Test
    fun membershipPreselectionAndCurrencyFilteringFailClosed() = runTest {
        model.show(TransferDestination.FromAccount(fixture.destination.id))
        runCurrent()
        assertEquals(TransferFailure.UnknownAvailableBalance, draft.problem)
        assertEquals("Second", draft.source?.label)
        assertTrue(draft.destinations.isEmpty())
        model.edit(TransferAction.SelectSource(null), draft)
        assertEquals(listOf("First", "Reserve"), draft.sources.map { it.label })
        model.edit(TransferAction.SelectSource(draft.sources.last().key), draft)
        assertTrue(draft.destinations.isEmpty())
        val foreign = fixture.other.copy(ownerId = "another")
        fixture.data.value = Success(listOf(fixture.source, foreign))
        runCurrent()
        assertEquals(TransferUiState.Missing, state)
        model.show(TransferDestination.FromAccount(null))
        runCurrent()
        assertEquals(TransferUiState.Missing, state)
        assertTrue(fixture.sent.isEmpty())
    }

    @Test
    fun invalidOrUnavailableValuesCannotAdvance() = runTest {
        enter("0")
        assertEquals(TransferFailure.InvalidAmount, draft.problem)
        assertFalse(model.review(draft))
        type("150")
        assertEquals(TransferFailure.InsufficientAvailableFunds, draft.problem)
        type("0")
        assertEquals(TransferFailure.InsufficientBookedFunds, draft.problem)
        fixture.data.value = Failure.Unavailable
        runCurrent()
        assertEquals(TransferUiState.Unavailable, state)
        fixture.data.value = Success(emptyList())
        model.retry()
        runCurrent()
        assertTrue(draft.sources.isEmpty())
        assertFalse(draft.ready)
    }

    @Test
    fun editingAndConcealingInvalidateOldReviewsAndRapidConfirmationIsSingleUse() = runTest {
        openReview()
        assertTrue(fixture.sent.isEmpty())
        assertEquals(0, fixture.observers)
        val old = review
        model.show(TransferDestination.Draft)
        runCurrent()
        assertEquals(1, fixture.observers)
        model.edit(TransferAction.Delete, draft)
        type("7")
        assertTrue(model.review(draft))
        model.show(TransferDestination.Review)
        assertNotEquals(old.summary.amount, review.summary.amount)
        assertNull(model.confirm(old, true))
        val hidden = review
        model.invalidateConfirmation()
        assertNull(model.confirm(hidden, true))
        assertNull(model.confirm(review, false))
        val live = review
        val id = requireNotNull(model.confirm(live, true))
        assertEquals(TransferUiState.Submitting, state)
        assertNull(model.confirm(live, true))
        model.show(TransferDestination.Result(id))
        model.show(TransferDestination.Result(id))
        runCurrent()
        assertEquals(ConfirmationMode.New, fixture.sent.single().second)
        val command = fixture.sent.single().first
        assertEquals(id, command.operationId)
        assertEquals(10_027L, command.amount.minorUnits)
        assertEquals(TransferUiState.Success(command.amount), state)
    }

    @Test
    fun lostResultDeliveryRequiresLookupAndVerifiedHistoricalReceipt() = runTest {
        openReview()
        fixture.write = {
            fixture.rows += fixture.success(it)
            throw CancellationException("Lost delivery")
        }
        val id = requireNotNull(model.confirm(review, true))
        model.show(TransferDestination.Result(id))
        runCurrent()
        assertEquals(TransferUiState.Uncertain, state)
        model.retry()
        runCurrent()
        assertTrue(state is TransferUiState.Success)
        fixture.data.value = Success(listOf(fixture.source.copy(label = "New label")))
        model.show(TransferDestination.Receipt(id))
        runCurrent()
        val receipt = state as TransferUiState.Receipt
        assertEquals("First", receipt.summary.source)
        assertEquals(Instant.ofEpochSecond(2, 45), receipt.completedAt)
        assertEquals(listOf(id, id), fixture.requests)
        assertEquals(1, fixture.sent.size)
    }

    @Test
    fun noAutomaticReplayOfRestoredReviewOrPreparedResult() = runTest {
        model.show(TransferDestination.Review)
        runCurrent()
        assertEquals(TransferUiState.Missing, state)
        val request = fixture.request()
        fixture.rows += TransferOperation(request, Instant.EPOCH, TransferStatus.Prepared)
        val id = request.operationId
        model.show(TransferDestination.Receipt(id))
        runCurrent()
        assertEquals(TransferUiState.Missing, state)
        model.show(TransferDestination.Result(id))
        runCurrent()
        assertEquals(TransferUiState.Prepared, state)
        model.show(TransferDestination.Recovery(id))
        runCurrent()
        assertTrue(review.prepared)
        assertTrue(fixture.sent.isEmpty())
        val old = review
        model.show(TransferDestination.Activity)
        runCurrent()
        model.show(TransferDestination.Recovery(id))
        runCurrent()
        assertNull(model.confirm(old, true))
        model.confirm(review, true)
        model.show(TransferDestination.Result(id))
        runCurrent()
        assertEquals(request to ConfirmationMode.ResumePrepared, fixture.sent.single())
    }

    @Test
    fun missingAfterUncertainOutcomeNeverCreatesReplacement() = runTest {
        openReview()
        fixture.write = { Failure.Timeout }
        val id = requireNotNull(model.confirm(review, true))
        model.show(TransferDestination.Result(id))
        runCurrent()
        repeat(2) {
            assertEquals(TransferUiState.Uncertain, state)
            model.retry()
            runCurrent()
        }
        assertEquals(listOf(id, id), fixture.requests)
        assertEquals(1, fixture.sent.size)
    }

    @Test
    fun preparedRejectionHasNoReceiptAndNoRetryMutation() = runTest {
        openReview()
        val reason = TransferFailure.InsufficientAvailableFunds
        fixture.write = {
            val record = TransferOperation(it, Instant.EPOCH, TransferStatus.Rejected, Instant.ofEpochSecond(1), reason)
            fixture.rows += record
            Success(record)
        }
        val id = requireNotNull(model.confirm(review, true))
        model.show(TransferDestination.Result(id))
        runCurrent()
        assertEquals(TransferUiState.Rejected(reason), state)
        model.retry()
        model.show(TransferDestination.Receipt(id))
        runCurrent()
        assertEquals(TransferUiState.Missing, state)
        assertEquals(1, fixture.sent.size)
    }

    @Test
    fun activityKeepsOnlyCurrentPageKeysAndRevalidatesEverySelection() = runTest {
        repeat(24) { fixture.rows += fixture.success(fixture.request()) }
        model.show(TransferDestination.Activity)
        runCurrent()
        val first = state as TransferUiState.Activity
        assertTrue(first.more && !first.previous)
        val key = first.items.first().key
        assertEquals(fixture.rows.first().command.operationId, model.operationId(key))
        model.page(next = true)
        runCurrent()
        val last = state as TransferUiState.Activity
        assertEquals(4, last.items.size)
        assertTrue(!last.more && last.previous)
        assertNull(model.operationId(key))
        val id = model.operationId(last.items.first().key)
        fixture.rows.clear()
        model.show(TransferDestination.Recovery(id))
        runCurrent()
        assertEquals(TransferUiState.Missing, state)
    }

    @Test
    fun grantExpiryPreventsAdmissionBeforeInvalidationWatcherRuns() = runTest {
        openReview()
        fixture.current = false
        model.confirm(review, true)
        runCurrent()
        assertTrue(fixture.sent.isEmpty())
        assertEquals(TransferUiState.Invalidated, state)
    }

    @Test
    fun obsoleteNonCancellableDeliveryDoesNotPublishFinancialState() = runTest {
        openReview()
        val finish = CompletableDeferred<Unit>()
        fixture.write = { withContext(NonCancellable) { finish.await(); Success(fixture.success(it)) } }
        val old = review
        val id = requireNotNull(model.confirm(old, true))
        model.show(TransferDestination.Result(id))
        runCurrent()
        fixture.invalidation.complete(Unit)
        runCurrent()
        assertEquals(TransferUiState.Invalidated, state)
        finish.complete(Unit)
        runCurrent()
        assertEquals(TransferUiState.Invalidated, state)
        assertNull(model.confirm(old, true))
        assertNull(model.operationId())
    }
}
