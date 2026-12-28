package io.github.harunnorhan.vaultroid.core.domain.banking

import kotlinx.coroutines.flow.Flow

/**
 * Reads for one authenticated owner and provider. Implementations must check authorization
 * before each read and emission, isolate provider and owner data, and never fall back from
 * Sandbox to Demo. On a session change, cancel old work and discard late results.
 *
 * Return or emit [BankingResult.Failure] for expected failures. Propagate coroutine cancellation.
 */
interface AccountRepository {
    /** Emits independent, read-only snapshots. An authorized owner with no accounts receives an empty list. */
    fun observeAccounts(): Flow<BankingResult<List<Account>>>

    /** An ID grants no access. Return NotFound for both missing accounts and those outside the owner's scope. */
    suspend fun getAccount(id: AccountId): BankingResult<Account>
}
