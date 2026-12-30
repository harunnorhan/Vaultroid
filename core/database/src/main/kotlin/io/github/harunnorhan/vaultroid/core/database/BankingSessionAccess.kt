package io.github.harunnorhan.vaultroid.core.database

/** Captures one grant. Consumer identity tracks the retained activity across a lock and unlock. */
fun interface BankingSessionAccess {
    fun capture(): Grant?

    interface Grant {
        val provider: String
        val ownerId: String
        val consumer: Any get() = this
        suspend fun isCurrent(): Boolean
        suspend fun awaitInvalidation()
    }

    interface WriteGrant : Grant {
        /** Non-renewing foreground and deadline check against the original session. */
        suspend fun canWrite(): Boolean
    }
}
