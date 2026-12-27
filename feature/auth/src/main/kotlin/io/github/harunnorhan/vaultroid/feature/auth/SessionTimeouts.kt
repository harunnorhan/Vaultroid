package io.github.harunnorhan.vaultroid.feature.auth

// Elapsed realtime in milliseconds. Background time also counts towards inactivity.
internal class SessionTimeouts(grantedAt: Long) {
    private var inactivityDeadline = grantedAt + INACTIVITY_MILLIS
    private var backgroundDeadline: Long? = null

    val nextDeadline: Long
        get() = minOf(inactivityDeadline, backgroundDeadline ?: Long.MAX_VALUE)

    fun interact(now: Long) {
        inactivityDeadline = now + INACTIVITY_MILLIS
    }

    fun background(now: Long) {
        if (backgroundDeadline == null) backgroundDeadline = now + BACKGROUND_MILLIS
    }

    fun foreground() {
        backgroundDeadline = null
    }

    fun expiredAt(now: Long): LockReason? = when {
        now < nextDeadline -> null
        nextDeadline == inactivityDeadline -> LockReason.Inactivity
        else -> LockReason.Background
    }

    private companion object {
        const val INACTIVITY_MILLIS = 5 * 60 * 1_000L
        const val BACKGROUND_MILLIS = 30_000L
    }
}
