package io.github.harunnorhan.vaultroid.feature.auth

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.harunnorhan.vaultroid.core.domain.auth.AuthRepository
import io.github.harunnorhan.vaultroid.core.domain.auth.AuthResult
import io.github.harunnorhan.vaultroid.core.domain.auth.DemoIdentity
import io.github.harunnorhan.vaultroid.core.domain.auth.SignInValidator.IdentifierError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SignInViewModelTest {
    private val identity = DemoIdentity("test-subject")
    private val success = AuthResult.Success(identity)
    private val repository = FakeRepository { success }
    private val models = mutableListOf<SignInViewModel>()
    private val grants = mutableListOf<DemoIdentity>()
    private val releases = mutableListOf<Pair<DemoIdentity, Boolean>>()
    private val reader = DemoSessionReader({ grants.add(it) }, { owner, logout -> releases.add(owner to logout) })

    @Before
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    @After
    fun tearDown() {
        models.forEach { it.viewModelScope.cancel() }
        Dispatchers.resetMain()
    }

    private fun TestScope.newModel(clock: () -> Long = { testScheduler.currentTime }) =
        SignInViewModel(repository, clock).also { models.add(it) }

    private fun SignInViewModel.session() = (state.value.session as SessionState.Authenticated).session

    private fun SignInViewModel.lockedState() = state.value.session as SessionState.Locked

    private fun TestScope.signedInModel(): SignInViewModel {
        val model = newModel()
        model.submitSample()
        runCurrent()
        return model
    }

    @Test
    fun financialAdmissionRequiresLiveForegroundGrantAndDoesNotExtendInactivity() = runTest {
        var elapsed = 0L
        val model = SignInViewModel(repository, reader) { elapsed }.also(models::add)
        model.submitSample()
        runCurrent()
        val grant = model.session()
        assertTrue(reader.canWrite(grant))
        model.background()
        assertTrue(reader.isCurrent(grant))
        assertFalse(reader.canWrite(grant))
        elapsed = 29_999L
        model.foreground()
        elapsed = 299_999L
        assertTrue(reader.canWrite(grant))
        elapsed++
        assertFalse(reader.canRender(grant))
        assertFalse(reader.canWrite(grant))
        assertEquals(LockReason.Inactivity, model.lockedState().reason)
        model.submitSample()
        runCurrent()
        assertTrue(reader.canWrite(model.session()))
        assertFalse(reader.canWrite(grant))
        model.background()
        elapsed += 30_000L
        assertFalse(reader.canWrite(model.session()))
        assertEquals(LockReason.Background, model.lockedState().reason)
    }

    @Test
    fun invalidFieldsPreventSubmissionAndEditingClearsErrors() = runTest {
        val model = newModel()
        model.submit("  ", "")
        assertEquals(SignInUiState(IdentifierError.Required, passwordMissing = true), model.state.value)
        model.submit("malformed", "sample")
        assertEquals(SignInUiState(IdentifierError.InvalidFormat), model.state.value)
        model.inputChanged()
        runCurrent()
        assertEquals(SignInUiState(), model.state.value)
        assertEquals(0, repository.calls)
    }

    @Test
    fun repeatSubmissionsAreIgnoredBeforeDispatchWhilePendingAndAfterSuccess() = runTest {
        val response = CompletableDeferred<AuthResult>()
        repository.respond = { response.await() }
        val model = newModel()
        model.submitSample()
        model.submitSample()
        runCurrent()
        model.inputChanged()
        model.submitSample()
        assertEquals(SignInUiState(isSubmitting = true), model.state.value)
        response.complete(success)
        runCurrent()
        val session = model.session()
        assertEquals(identity, session.identity)
        assertFalse(model.state.value.isSubmitting)
        model.abandon()
        model.submitSample()
        runCurrent()
        assertSame(session, model.session())
        assertEquals(1, repository.calls)
    }

    @Test
    fun invalidCredentialsKeepAccessClosedAndAllowRetry() = runTest {
        val model = newModel()
        repository.respond = { AuthResult.InvalidCredentials }
        model.submitSample()
        runCurrent()
        assertEquals(SignInUiState(invalidCredentials = true), model.state.value)
        repository.respond = { success }
        model.inputChanged()
        assertEquals(SignInUiState(), model.state.value)
        model.submitSample()
        runCurrent()
        assertEquals(identity, model.session().identity)
        assertEquals(2, repository.calls)
    }

    @Test
    fun cancellationRemainsCancellationAndResetsTheForm() = runTest {
        lateinit var attempt: Job
        repository.respond = {
            attempt = currentCoroutineContext().job
            throw CancellationException()
        }
        val model = newModel()
        model.submitSample()
        runCurrent()
        assertTrue(attempt.isCancelled)
        assertEquals(SignInUiState(resetCount = 1), model.state.value)
    }

    @Test
    fun abandonmentBeforeDispatchCancelsWithoutCallingTheRepository() = runTest {
        val model = newModel()
        model.submitSample()
        model.abandon()
        runCurrent()
        assertEquals(0, repository.calls)
        assertEquals(SignInUiState(resetCount = 1), model.state.value)
    }

    @Test
    fun revokedAttemptCannotGrantAccessOrResetALaterAttempt() = runTest {
        val expired = CompletableDeferred<Unit>()
        val retry = CompletableDeferred<AuthResult>()
        repository.respond = {
            try {
                awaitCancellation()
            } catch (_: CancellationException) {
                withContext(NonCancellable) { expired.await() }
                success
            }
        }
        val model = newModel()
        try {
            model.submitSample()
            runCurrent()
            model.revoke()
            assertEquals(SignInUiState(resetCount = 1), model.state.value)
            repository.respond = { retry.await() }
            model.submitSample()
            runCurrent()
            expired.complete(Unit)
            runCurrent()
            assertEquals(SignInUiState(isSubmitting = true, resetCount = 1), model.state.value)
            retry.complete(AuthResult.InvalidCredentials)
            runCurrent()
            assertEquals(SignInUiState(invalidCredentials = true, resetCount = 1), model.state.value)
        } finally {
            expired.complete(Unit)
            model.viewModelScope.cancel()
            runCurrent()
        }
    }

    @Test
    fun eachGrantStartsANewNavigationGenerationAndNoOtherViewModelInheritsIt() = runTest {
        val model = newModel()
        model.submitSample()
        runCurrent()
        val first = model.session()
        assertSame(SessionState.SignedOut, newModel().state.value.session)
        model.revoke()
        assertSame(SessionState.SignedOut, model.state.value.session)
        model.submitSample()
        runCurrent()
        val second = model.session()
        assertEquals(first.identity, second.identity)
        assertNotEquals(first.generation, second.generation)
    }

    @Test
    fun bankingChecksEnforceElapsedDeadlinesWithoutExtendingTheSession() = runTest {
        var elapsed = 0L
        assertNull(reader.capture())
        val model = SignInViewModel(repository, reader) { elapsed }.also(models::add)
        assertNull(reader.capture())
        model.submitSample()
        runCurrent()
        val first = model.session()
        assertSame(first, reader.capture())
        val invalidation = async { reader.awaitInvalidation(first) }
        elapsed = 299_999
        assertTrue(reader.isCurrent(first))
        assertFalse(invalidation.isCompleted)
        elapsed++
        assertFalse(reader.isCurrent(first))
        invalidation.await()
        assertEquals(LockReason.Inactivity, model.lockedState().reason)
        assertNull(reader.capture())
        assertTrue(releases.isEmpty())

        model.submitSample()
        runCurrent()
        val unlocked = model.session()
        assertNotSame(first, unlocked)
        assertFalse(reader.isCurrent(first))
        assertTrue(reader.isCurrent(unlocked))
        reader.awaitInvalidation(first)
        assertEquals(listOf(identity), grants)
        model.background()
        elapsed += 30_000
        assertFalse(reader.isCurrent(unlocked))
        assertEquals(LockReason.Background, model.lockedState().reason)
        model.revoke()
        model.revoke()
        assertEquals(listOf(identity to true), releases)
    }

    @Test
    fun logoutInvalidatesOldReadersEvenWhenTheSameIdentitySignsInAgain() = runTest {
        val model = SignInViewModel(repository, reader) { testScheduler.currentTime }.also(models::add)
        repository.respond = { AuthResult.InvalidCredentials }
        model.submitSample()
        runCurrent()
        assertNull(reader.capture())
        assertTrue(grants.isEmpty())
        repository.respond = { success }
        model.submitSample()
        runCurrent()
        val original = model.session()
        model.revoke()
        model.submitSample()
        runCurrent()
        reader.awaitInvalidation(original)
        assertFalse(reader.isCurrent(original))
        assertTrue(reader.isCurrent(model.session()))
        assertEquals(listOf(identity, identity), grants)
        assertEquals(listOf(identity to true), releases)
    }

    @Test
    fun permanentFinishDetachesTheSourceAndReleasesWithoutLogout() = runTest {
        val store = ViewModelStore()
        val factory = viewModelFactory {
            initializer { SignInViewModel(repository, reader) { testScheduler.currentTime } }
        }
        val model = ViewModelProvider.create(store, factory)[SignInViewModel::class]
        model.submitSample()
        runCurrent()
        val original = model.session()
        val invalidation = async { reader.awaitInvalidation(original) }
        runCurrent()
        assertFalse(invalidation.isCompleted)
        store.clear()
        invalidation.await()
        assertNull(reader.capture())
        assertFalse(reader.isCurrent(original))
        assertEquals(listOf(identity to false), releases)
    }

    @Test
    fun interactionExtendsTheCurrentDeadlineWithoutPublishingNewUiState() = runTest {
        val model = signedInModel()
        val signedIn = model.state.value
        advanceTimeBy(299_999)
        assertTrue(model.interact(model.session().generation))
        assertSame(signedIn, model.state.value)
        advanceTimeBy(299_999)
        runCurrent()
        assertSame(signedIn, model.state.value)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(LockReason.Inactivity, model.lockedState().reason)
    }

    @Test
    fun lateInputCannotReviveAccessBeforeTheTimerRuns() = runTest {
        val model = signedInModel()
        val generation = model.session().generation
        advanceTimeBy(300_000)
        assertFalse(model.interact(generation))
        assertEquals(LockReason.Inactivity, model.lockedState().reason)
        val locked = model.state.value
        runCurrent()
        assertSame(locked, model.state.value)
    }

    @Test
    fun foregroundChecksAndShortBackgroundVisitsNeverRestartInactivity() = runTest {
        val model = signedInModel()
        val session = model.session()
        advanceTimeBy(100_000)
        model.foreground()
        model.background()
        advanceTimeBy(29_999)
        assertFalse(model.interact(session.generation))
        model.foreground()
        advanceTimeBy(170_000)
        assertSame(session, model.session())
        model.background()
        advanceTimeBy(1)
        model.foreground()
        assertEquals(LockReason.Inactivity, model.lockedState().reason)
    }

    @Test
    fun foregroundAndDrawReconcileElapsedTimeWhenTheSchedulerWasSuspended() = runTest {
        var elapsed = 0L
        val model = newModel { elapsed }
        model.submitSample()
        runCurrent()
        model.background()
        elapsed = 29_999
        model.background()
        elapsed = 30_000
        model.foreground()
        assertEquals(LockReason.Background, model.lockedState().reason)
        model.submitSample()
        runCurrent()
        elapsed += 300_000
        model.checkExpiry()
        assertEquals(LockReason.Inactivity, model.lockedState().reason)
    }

    @Test
    fun shortSleepRearmsTheRemainingInactivityDelayOnReturn() = runTest {
        var slept = 0L
        val model = newModel { testScheduler.currentTime + slept }
        model.submitSample()
        runCurrent()
        advanceTimeBy(290_000)
        model.background()
        runCurrent()
        slept = 9_999
        model.foreground()
        assertTrue(model.state.value.session is SessionState.Authenticated)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(LockReason.Inactivity, model.lockedState().reason)
    }

    @Test
    fun oldGenerationCannotExtendOrExpireANewGrant() = runTest {
        val model = signedInModel()
        val old = model.session().generation
        model.background()
        advanceTimeBy(20_000)
        model.revoke()
        model.foreground()
        model.submitSample()
        runCurrent()
        val fresh = model.session()
        advanceTimeBy(299_999)
        assertFalse(model.interact(old))
        assertSame(fresh, model.session())
        advanceTimeBy(1)
        runCurrent()
        assertEquals(LockReason.Inactivity, model.lockedState().reason)
    }

    @Test
    fun unlockRequiresMatchingIdentityAndCreatesANewGeneration() = runTest {
        val model = signedInModel()
        val original = model.session()
        model.background()
        advanceTimeBy(30_000)
        runCurrent()
        val locked = model.lockedState()
        assertEquals(LockReason.Background, locked.reason)
        model.submitSample()
        runCurrent()
        assertEquals(1, repository.calls)
        model.foreground()
        model.submit("", "")
        assertTrue(model.state.value.passwordMissing)
        assertSame(locked, model.lockedState())
        for (rejection in listOf(AuthResult.InvalidCredentials, AuthResult.Success(DemoIdentity("other")))) {
            repository.respond = { rejection }
            model.submitSample()
            runCurrent()
            assertTrue(model.state.value.invalidCredentials)
            assertSame(locked, model.lockedState())
            model.inputChanged()
            assertFalse(model.state.value.invalidCredentials)
            assertSame(locked, model.lockedState())
        }
        repository.respond = { success }
        val epoch = model.state.value.resetCount
        model.submitSample()
        model.submitSample()
        assertTrue(model.state.value.isSubmitting)
        runCurrent()
        model.abandon(epoch)
        assertEquals(4, repository.calls)
        assertEquals(original.identity, model.session().identity)
        assertNotEquals(original.generation, model.session().generation)
        assertEquals(epoch, model.state.value.resetCount)
    }

    @Test
    fun cancellationAbandonmentAndStopKeepTheLockAndInvalidateFormCallbacks() = runTest {
        val model = signedInModel()
        advanceTimeBy(300_000)
        runCurrent()
        val locked = model.lockedState()
        val old = model.state.value.resetCount
        repository.respond = { throw CancellationException() }
        model.submitSample()
        runCurrent()
        assertEquals(SignInUiState(resetCount = old + 1, session = locked), model.state.value)
        repository.respond = { awaitCancellation() }
        model.submitSample()
        runCurrent()
        model.abandon()
        assertEquals(SignInUiState(resetCount = old + 2, session = locked), model.state.value)
        model.submitSample()
        runCurrent()
        model.background()
        model.foreground()
        assertEquals(SignInUiState(resetCount = old + 3, session = locked), model.state.value)
        model.submit("", "")
        val validationError = model.state.value
        model.abandon(old)
        model.inputChanged(old)
        model.submitSample(old)
        runCurrent()
        assertSame(validationError, model.state.value)
    }

    @Test
    fun logoutRejectsAnUncooperativeUnlockAndItsStaleForm() = runTest {
        val model = signedInModel()
        advanceTimeBy(300_000)
        runCurrent()
        val old = model.state.value.resetCount
        val release = CompletableDeferred<Unit>()
        repository.respond = {
            withContext(NonCancellable) { release.await() }
            success
        }
        try {
            model.submitSample()
            runCurrent()
            model.revoke()
            model.submitSample(old)
            release.complete(Unit)
            runCurrent()
            assertEquals(SignInUiState(resetCount = old + 1), model.state.value)
            assertEquals(2, repository.calls)
        } finally {
            release.complete(Unit)
        }
    }

    private fun SignInViewModel.submitSample(epoch: Long = state.value.resetCount) =
        submit("sample@example.invalid", "sample", epoch)

    private class FakeRepository(var respond: suspend () -> AuthResult) : AuthRepository {
        var calls = 0
            private set

        override suspend fun signIn(identifier: String, password: String): AuthResult {
            calls++
            return respond()
        }
    }
}
