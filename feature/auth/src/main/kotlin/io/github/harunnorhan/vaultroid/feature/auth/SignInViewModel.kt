package io.github.harunnorhan.vaultroid.feature.auth

import android.os.SystemClock
import androidx.annotation.MainThread
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.harunnorhan.vaultroid.core.domain.auth.AuthRepository
import io.github.harunnorhan.vaultroid.core.domain.auth.AuthResult
import io.github.harunnorhan.vaultroid.core.domain.auth.DemoIdentity
import io.github.harunnorhan.vaultroid.core.domain.auth.SignInValidator
import javax.inject.Inject
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@HiltViewModel
class SignInViewModel internal constructor(
    private val repository: AuthRepository,
    private val reader: DemoSessionReader,
    private val now: () -> Long,
) : ViewModel() {
    @Inject constructor(repository: AuthRepository, reader: DemoSessionReader) :
        this(repository, reader, SystemClock::elapsedRealtime)

    constructor(repository: AuthRepository, now: () -> Long = SystemClock::elapsedRealtime) :
        this(repository, DemoSessionReader({}, { _, _ -> }), now)

    private val mutableState = MutableStateFlow(SignInUiState())
    val state: StateFlow<SignInUiState> = mutableState.asStateFlow()
    private var submission: Job? = null
    private var backgrounded = false
    private var timeouts: SessionTimeouts? = null
    private var expiryJob: Job? = null

    init {
        reader.attach(state, ::checkExpiry, foreground = { !backgrounded }) {
            timeouts?.let { it.expiredAt(now()) == null } == true
        }
    }

    @MainThread
    fun inputChanged(formEpoch: Long = state.value.resetCount) {
        val current = state.value
        if (current.acceptsInput(formEpoch)) {
            mutableState.value = SignInUiState(resetCount = formEpoch, session = current.session)
        }
    }

    private fun SignInUiState.acceptsInput(epoch: Long) =
        !backgrounded && resetCount == epoch && !isSubmitting && session !is SessionState.Authenticated

    @MainThread
    fun submit(identifier: String, password: String, formEpoch: Long = state.value.resetCount) {
        val current = state.value
        if (!current.acceptsInput(formEpoch)) return
        val validated = SignInUiState(
            identifierError = SignInValidator.identifierError(identifier),
            passwordMissing = SignInValidator.isPasswordMissing(password),
            resetCount = formEpoch,
            session = current.session,
        )
        if (validated.identifierError != null || validated.passwordMissing) {
            mutableState.value = validated
            return
        }

        val pending = validated.copy(isSubmitting = true)
        // Register the job before it runs, even when the offline repository returns immediately.
        val attempt = viewModelScope.launch(start = CoroutineStart.LAZY) {
            val result = repository.signIn(identifier, password)
            ensureActive()
            if (state.value !== pending || backgrounded) return@launch
            val locked = pending.session as? SessionState.Locked
            if (result is AuthResult.Success && (locked == null || locked.identity == result.identity)) {
                grant(result.identity, formEpoch)
            } else {
                mutableState.value = validated.copy(invalidCredentials = true)
            }
        }
        submission = attempt
        mutableState.value = pending
        attempt.invokeOnCompletion { cause ->
            if (submission === attempt) submission = null
            if (cause != null) {
                // Cancellation clears this form, retaining a lock and leaving later attempts alone.
                mutableState.compareAndSet(pending, SignInUiState(resetCount = formEpoch + 1, session = pending.session))
            }
        }
        attempt.start()
    }

    private fun grant(identity: DemoIdentity, formEpoch: Long) {
        val session = SessionState.Authenticated(DemoSession(identity))
        val deadlines = SessionTimeouts(now())
        // Lock keeps the partition in use, but every unlock gets its own grant.
        if (state.value.session === SessionState.SignedOut) reader.onGranted(identity)
        timeouts = deadlines
        mutableState.value = SignInUiState(resetCount = formEpoch, session = session)
        if (timeouts === deadlines) watchExpiry(deadlines)
    }

    @MainThread
    fun interact(generation: String): Boolean {
        val time = now()
        checkExpiry(time)
        val active = state.value.session as? SessionState.Authenticated ?: return false
        if (backgrounded || active.session.generation != generation) return false
        checkNotNull(timeouts).interact(time)
        return true
    }

    @MainThread
    fun background() {
        if (backgrounded) return
        backgrounded = true
        val deadlines = timeouts ?: return abandon()
        val time = now()
        deadlines.background(time)
        checkExpiry(time)
        if (timeouts === deadlines) watchExpiry(deadlines)
    }

    @MainThread
    fun foreground() {
        checkExpiry()
        backgrounded = false
        val deadlines = timeouts ?: return
        deadlines.foreground()
        // The coroutine delay may have paused in deep sleep while elapsed realtime advanced.
        watchExpiry(deadlines)
    }

    @MainThread
    fun checkExpiry() {
        if (timeouts != null) checkExpiry(now())
    }

    private fun checkExpiry(time: Long) {
        val reason = timeouts?.expiredAt(time) ?: return
        val active = state.value.session as SessionState.Authenticated
        reset(SessionState.Locked(active.session.identity, reason))
    }

    private fun watchExpiry(deadlines: SessionTimeouts) {
        expiryJob?.cancel()
        expiryJob = viewModelScope.launch {
            // A gesture can extend inactivity without replacing the job or publishing UI state.
            while (timeouts === deadlines) {
                val time = now()
                val remaining = deadlines.nextDeadline - time
                if (remaining <= 0) {
                    checkExpiry(time)
                    return@launch
                }
                delay(remaining)
            }
        }
    }

    @MainThread
    fun abandon(formEpoch: Long = state.value.resetCount) {
        // Disposing the outgoing form after a successful grant must not revoke access.
        val current = state.value
        if (current.resetCount == formEpoch && current.session !is SessionState.Authenticated) {
            reset(current.session)
        }
    }

    @MainThread
    fun revoke() = endSession(logout = true)

    private fun endSession(logout: Boolean) {
        // Register release on Main before a signed-out state collector can start another grant.
        val identity = when (val current = state.value.session) {
            is SessionState.Authenticated -> current.session.identity
            is SessionState.Locked -> current.identity
            SessionState.SignedOut -> null
        }
        try {
            if (identity != null) reader.onReleased(identity, logout)
        } finally {
            reset(SessionState.SignedOut)
        }
    }

    private fun reset(session: SessionState) {
        val previous = submission
        submission = null
        timeouts = null
        expiryJob?.cancel()
        expiryJob = null
        mutableState.value = SignInUiState(resetCount = state.value.resetCount + 1, session = session)
        previous?.cancel()
    }

    override fun onCleared() {
        reader.detach(state)
        endSession(logout = false)
    }
}
