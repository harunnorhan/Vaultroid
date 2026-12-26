package io.github.harunnorhan.vaultroid.feature.auth

import androidx.annotation.MainThread
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.harunnorhan.vaultroid.core.domain.auth.AuthRepository
import io.github.harunnorhan.vaultroid.core.domain.auth.AuthResult
import io.github.harunnorhan.vaultroid.core.domain.auth.SignInValidator
import javax.inject.Inject
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@HiltViewModel
class SignInViewModel @Inject constructor(private val repository: AuthRepository) : ViewModel() {
    private val mutableState = MutableStateFlow(SignInUiState())
    val state: StateFlow<SignInUiState> = mutableState.asStateFlow()
    private var submission: Job? = null

    @MainThread
    fun inputChanged() {
        val current = state.value
        if (!current.isSubmitting && current.session == null) {
            mutableState.value = SignInUiState(resetCount = current.resetCount)
        }
    }

    @MainThread
    fun submit(identifier: String, password: String) {
        val current = state.value
        if (current.isSubmitting || current.session != null) return
        val validated = SignInUiState(
            identifierError = SignInValidator.identifierError(identifier),
            passwordMissing = SignInValidator.isPasswordMissing(password),
            resetCount = current.resetCount,
        )
        if (validated.identifierError != null || validated.passwordMissing) {
            mutableState.value = validated
            return
        }

        val pending = validated.copy(isSubmitting = true)
        mutableState.value = pending
        // Register the job before it runs, even when the offline repository returns immediately.
        val attempt = viewModelScope.launch(start = CoroutineStart.LAZY) {
            val result = repository.signIn(identifier, password)
            ensureActive()
            val next = when (result) {
                is AuthResult.Success -> validated.copy(session = DemoSession(result.identity))
                AuthResult.InvalidCredentials -> validated.copy(invalidCredentials = true)
            }
            mutableState.compareAndSet(pending, next)
        }
        submission = attempt
        attempt.invokeOnCompletion { cause ->
            if (submission === attempt) submission = null
            if (cause != null) {
                // An abandoned attempt cannot clear a later one with a different reset count.
                mutableState.compareAndSet(pending, SignInUiState(resetCount = pending.resetCount + 1))
            }
        }
        attempt.start()
    }

    @MainThread
    fun abandon() {
        // Successful navigation also disposes the public form.
        if (state.value.session == null) revoke()
    }

    @MainThread
    fun revoke() {
        mutableState.value = SignInUiState(resetCount = state.value.resetCount + 1)
        submission?.cancel()
    }

    override fun onCleared() {
        revoke()
    }
}
