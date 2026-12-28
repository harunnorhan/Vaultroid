package io.github.harunnorhan.vaultroid.core.database

/** Read-only bridge to the activity's authentication owner. Captures one grant, never a renewable session. */
fun interface BankingSessionAccess {
    fun capture(): Grant?

    interface Grant {
        val provider: String
        val ownerId: String
        suspend fun isCurrent(): Boolean
        suspend fun awaitInvalidation()
    }
}
