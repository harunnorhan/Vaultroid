package io.github.harunnorhan.vaultroid.core.financialui

import io.github.harunnorhan.vaultroid.core.domain.banking.Account

/** Read-only access to one particular authorization, never a renewable session. */
interface FinancialGrant {
    /** Synchronous identity check for rendering, including during outgoing transitions. */
    fun isActive(): Boolean
    suspend fun isCurrent(): Boolean
    suspend fun awaitInvalidation()
    fun owns(account: Account): Boolean
}
