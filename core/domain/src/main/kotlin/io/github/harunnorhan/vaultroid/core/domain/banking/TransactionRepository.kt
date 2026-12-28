package io.github.harunnorhan.vaultroid.core.domain.banking

import kotlinx.coroutines.flow.Flow

/**
 * Reads for one authenticated owner and provider. Implementations must verify account access
 * before each read and emission, isolate provider and owner data, and never fall back from
 * Sandbox to Demo. On a session change, cancel old work and discard late results.
 *
 * Return or emit [BankingResult.Failure] for expected failures and propagate coroutine cancellation.
 * Use NotFound for missing records and records outside the owner's scope.
 */
interface TransactionRepository {
    /**
     * Emits independent, read-only snapshots of at most [limit] transactions for [accountId].
     * Order by booking time descending, with undated transactions last. Break ties, including
     * among undated transactions, by the unmodified transaction ID value in ascending string
     * order. Apply the limit after ordering. An authorized empty history yields an empty list.
     *
     * @throws IllegalArgumentException if [limit] is not positive.
     */
    fun observeTransactions(accountId: AccountId, limit: Int): Flow<BankingResult<List<Transaction>>>

    /** Look up the transaction only within the bank and account identified by [id]. */
    suspend fun getTransaction(id: TransactionId): BankingResult<Transaction>
}
