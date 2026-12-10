package io.github.harunnorhan.vaultroid.startup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

internal sealed interface StartupState {
    data object Loading : StartupState
    data object SignedOut : StartupState
    data class Onboarding(val isSaving: Boolean = false, val saveFailed: Boolean = false) : StartupState
    data class ReadError(val isRetrying: Boolean = false) : StartupState
}

@HiltViewModel
internal class StartupViewModel @Inject constructor(private val repository: OnboardingRepository) : ViewModel() {
    private val mutableState = MutableStateFlow<StartupState>(StartupState.Loading)
    val state: StateFlow<StartupState> = mutableState.asStateFlow()

    init {
        readCompletion()
    }

    fun retryStartup() {
        if (!mutableState.compareAndSet(StartupState.ReadError(), StartupState.ReadError(isRetrying = true))) return
        readCompletion()
    }

    fun completeOnboarding() {
        val current = mutableState.value as? StartupState.Onboarding ?: return
        val saving = StartupState.Onboarding(isSaving = true)
        if (current.isSaving || !mutableState.compareAndSet(current, saving)) return

        viewModelScope.launch {
            try {
                repository.complete()
                ensureActive()
                mutableState.value = StartupState.SignedOut
            } catch (_: IOException) {
                ensureActive()
                mutableState.value = StartupState.Onboarding(saveFailed = true)
            } finally {
                mutableState.compareAndSet(saving, StartupState.Onboarding())
            }
        }
    }

    private fun readCompletion() {
        // Bound the wait separately from the storage read so a slow cancellation cannot keep the splash up.
        val read = viewModelScope.async(start = CoroutineStart.LAZY) { repository.isComplete() }
        viewModelScope.launch {
            try {
                mutableState.value = when (withTimeoutOrNull(READ_TIMEOUT_MILLIS) { read.await() }) {
                    true -> StartupState.SignedOut
                    false -> StartupState.Onboarding()
                    null -> StartupState.ReadError()
                }
            } catch (_: IOException) {
                ensureActive()
                mutableState.value = StartupState.ReadError()
            } catch (cancelled: CancellationException) {
                if (isActive) mutableState.value = StartupState.ReadError()
                throw cancelled
            } finally {
                read.cancel()
            }
        }
    }

    private companion object {
        const val READ_TIMEOUT_MILLIS = 5_000L
    }
}
