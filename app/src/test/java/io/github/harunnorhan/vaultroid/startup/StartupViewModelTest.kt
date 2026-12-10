package io.github.harunnorhan.vaultroid.startup

import androidx.lifecycle.viewModelScope
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StartupViewModelTest {
    @Before
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun waitsForThePersistedDecisionBeforeOpeningSignedOut() = runTest {
        val decision = CompletableDeferred<Boolean>()
        val viewModel = StartupViewModel(FakeOnboardingRepository(read = { decision.await() }))

        runCurrent()
        assertEquals(StartupState.Loading, viewModel.state.value)

        decision.complete(true)
        runCurrent()
        assertEquals(StartupState.SignedOut, viewModel.state.value)
    }

    @Test
    fun opensOnboardingWhenCompletionIsAbsent() = runTest {
        val viewModel = StartupViewModel(FakeOnboardingRepository())

        runCurrent()

        assertEquals(StartupState.Onboarding(), viewModel.state.value)
    }

    @Test
    fun failedReadCanBeRetriedWithoutGuessingADestination() = runTest {
        val retryResult = CompletableDeferred<Boolean>()
        val repository = FakeOnboardingRepository(read = { throw IOException("Unreadable preferences") })
        val viewModel = StartupViewModel(repository)
        runCurrent()
        assertEquals(StartupState.ReadError(), viewModel.state.value)

        repository.read = { retryResult.await() }
        viewModel.retryStartup()
        runCurrent()
        assertEquals(StartupState.ReadError(isRetrying = true), viewModel.state.value)

        retryResult.complete(false)
        runCurrent()
        assertEquals(StartupState.Onboarding(), viewModel.state.value)
    }

    @Test
    fun deadlineReleasesLoadingAndAnExpiredReadCannotReplaceTheRetryResult() = runTest {
        var readCancelled = false
        val finishExpiredRead = CompletableDeferred<Unit>()
        val repository = FakeOnboardingRepository(read = {
            try {
                awaitCancellation()
            } catch (_: CancellationException) {
                readCancelled = true
                withContext(NonCancellable) { finishExpiredRead.await() }
                true
            }
        })
        val viewModel = StartupViewModel(repository)

        try {
            runCurrent()
            advanceTimeBy(4_999)
            runCurrent()
            assertEquals(StartupState.Loading, viewModel.state.value)

            advanceTimeBy(1)
            runCurrent()
            assertEquals(StartupState.ReadError(), viewModel.state.value)
            assertTrue(readCancelled)

            repository.read = { false }
            viewModel.retryStartup()
            runCurrent()
            assertEquals(StartupState.Onboarding(), viewModel.state.value)

            finishExpiredRead.complete(Unit)
            runCurrent()
            assertEquals(StartupState.Onboarding(), viewModel.state.value)
        } finally {
            finishExpiredRead.complete(Unit)
            viewModel.viewModelScope.cancel()
            runCurrent()
        }
    }

    @Test
    fun completionIsDeduplicatedAndWaitsForTheWrite() = runTest {
        val finishWrite = CompletableDeferred<Unit>()
        val repository = FakeOnboardingRepository(write = { finishWrite.await() })
        val viewModel = StartupViewModel(repository)
        runCurrent()

        viewModel.completeOnboarding()
        viewModel.completeOnboarding()
        runCurrent()
        assertEquals(StartupState.Onboarding(isSaving = true), viewModel.state.value)
        assertEquals(1, repository.writeCount)

        finishWrite.complete(Unit)
        runCurrent()
        assertEquals(StartupState.SignedOut, viewModel.state.value)

        viewModel.completeOnboarding()
        runCurrent()
        assertEquals(1, repository.writeCount)
    }

    @Test
    fun aFailedWriteStaysOnOnboardingAndCanBeRetried() = runTest {
        val repository = FakeOnboardingRepository(write = { throw IOException("Unable to write preferences") })
        val viewModel = StartupViewModel(repository)
        runCurrent()

        viewModel.completeOnboarding()
        runCurrent()
        assertEquals(StartupState.Onboarding(saveFailed = true), viewModel.state.value)

        repository.write = {}
        viewModel.completeOnboarding()
        runCurrent()
        assertEquals(StartupState.SignedOut, viewModel.state.value)
        assertEquals(2, repository.writeCount)
    }

    @Test
    fun cancellingTheViewModelCancelsTheWriteWithoutReportingFailureOrSuccess() = runTest {
        var writeCancelled = false
        val repository = FakeOnboardingRepository(write = {
            try {
                awaitCancellation()
            } finally {
                writeCancelled = true
            }
        })
        val viewModel = StartupViewModel(repository)
        runCurrent()
        viewModel.completeOnboarding()
        runCurrent()
        assertEquals(StartupState.Onboarding(isSaving = true), viewModel.state.value)

        viewModel.viewModelScope.cancel()
        runCurrent()

        assertTrue(writeCancelled)
        assertEquals(StartupState.Onboarding(), viewModel.state.value)
    }

    private class FakeOnboardingRepository(
        var read: suspend () -> Boolean = { false },
        var write: suspend () -> Unit = {},
    ) : OnboardingRepository {
        var writeCount = 0
            private set

        override suspend fun isComplete(): Boolean = read()

        override suspend fun complete() {
            writeCount++
            write()
        }
    }
}
