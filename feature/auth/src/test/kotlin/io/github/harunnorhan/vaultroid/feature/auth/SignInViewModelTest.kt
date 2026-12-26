package io.github.harunnorhan.vaultroid.feature.auth

import androidx.lifecycle.viewModelScope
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
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.test.StandardTestDispatcher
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
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SignInViewModelTest {
    private val identity = DemoIdentity("test-subject")
    private val success = AuthResult.Success(identity)
    private val repository = FakeRepository { success }

    @Before
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun invalidFieldsPreventSubmissionAndEditingClearsErrors() = runTest {
        val model = SignInViewModel(repository)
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
        val model = SignInViewModel(repository)
        model.submitSample()
        model.submitSample()
        runCurrent()
        model.inputChanged()
        model.submitSample()
        assertEquals(SignInUiState(isSubmitting = true), model.state.value)
        response.complete(success)
        runCurrent()
        val session = checkNotNull(model.state.value.session)
        assertEquals(identity, session.identity)
        assertFalse(model.state.value.isSubmitting)
        model.abandon()
        model.submitSample()
        runCurrent()
        assertSame(session, model.state.value.session)
        assertEquals(1, repository.calls)
    }

    @Test
    fun invalidCredentialsKeepAccessClosedAndAllowRetry() = runTest {
        val model = SignInViewModel(repository)
        repository.respond = { AuthResult.InvalidCredentials }
        model.submitSample()
        runCurrent()
        assertEquals(SignInUiState(invalidCredentials = true), model.state.value)
        repository.respond = { success }
        model.inputChanged()
        assertEquals(SignInUiState(), model.state.value)
        model.submitSample()
        runCurrent()
        assertEquals(identity, model.state.value.session?.identity)
        assertEquals(2, repository.calls)
    }

    @Test
    fun cancellationRemainsCancellationAndResetsTheForm() = runTest {
        lateinit var attempt: Job
        repository.respond = {
            attempt = currentCoroutineContext().job
            throw CancellationException()
        }
        val model = SignInViewModel(repository)
        model.submitSample()
        runCurrent()
        assertTrue(attempt.isCancelled)
        assertEquals(SignInUiState(resetCount = 1), model.state.value)
    }

    @Test
    fun abandonmentBeforeDispatchCancelsWithoutCallingTheRepository() = runTest {
        val model = SignInViewModel(repository)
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
        val model = SignInViewModel(repository)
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
        val model = SignInViewModel(repository)
        model.submitSample()
        runCurrent()
        val first = checkNotNull(model.state.value.session)
        assertNull(SignInViewModel(repository).state.value.session)
        model.revoke()
        assertNull(model.state.value.session)
        model.submitSample()
        runCurrent()
        val second = checkNotNull(model.state.value.session)
        assertEquals(first.identity, second.identity)
        assertNotEquals(first.generation, second.generation)
    }

    private fun SignInViewModel.submitSample() = submit("sample@example.invalid", "sample")

    private class FakeRepository(var respond: suspend () -> AuthResult) : AuthRepository {
        var calls = 0
            private set

        override suspend fun signIn(identifier: String, password: String): AuthResult {
            calls++
            return respond()
        }
    }
}
