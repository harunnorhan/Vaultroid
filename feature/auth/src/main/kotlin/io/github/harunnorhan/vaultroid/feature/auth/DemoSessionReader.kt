package io.github.harunnorhan.vaultroid.feature.auth

import androidx.annotation.MainThread
import io.github.harunnorhan.vaultroid.core.domain.auth.DemoIdentity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** Activity-retained read access to the Sign In owner's live state. Never caches a grant. */
class DemoSessionReader(
    internal val onGranted: (DemoIdentity) -> Unit,
    internal val onReleased: (DemoIdentity, Boolean) -> Unit,
) {
    private class Source(
        val state: StateFlow<SignInUiState>,
        val checkExpiry: () -> Unit,
        val foreground: () -> Boolean,
        val unexpired: () -> Boolean,
    )

    @Volatile private var source: Source? = null

    @MainThread
    internal fun attach(
        state: StateFlow<SignInUiState>,
        checkExpiry: () -> Unit,
        foreground: () -> Boolean,
        unexpired: () -> Boolean,
    ) {
        check(source == null) { "The activity already has a Sign In owner" }
        source = Source(state, checkExpiry, foreground, unexpired)
    }

    @MainThread
    internal fun detach(state: StateFlow<SignInUiState>) {
        if (source?.state === state) source = null
    }

    /** Pins a request to a particular grant. Always call [isCurrent] before using it. */
    fun capture(): DemoSession? = source?.state?.value?.grant

    suspend fun isCurrent(session: DemoSession): Boolean = withContext(Dispatchers.Main.immediate) {
        if (capture() !== session) return@withContext false
        source?.checkExpiry?.invoke()
        capture() === session
    }

    /** Synchronous Main-thread rendering guard. No state changes during composition. */
    @MainThread
    fun canRender(session: DemoSession) = capture() === session && source?.unexpired?.invoke() == true

    suspend fun canWrite(session: DemoSession): Boolean = withContext(Dispatchers.Main.immediate) {
        isCurrent(session) && source?.foreground?.invoke() == true && canRender(session)
    }

    suspend fun awaitInvalidation(session: DemoSession) {
        // An immediate re-grant can conflate the intervening lock or logout in StateFlow.
        source?.state?.first { it.grant !== session }
    }

    private val SignInUiState.grant: DemoSession?
        get() = (session as? SessionState.Authenticated)?.session
}
