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
     * All authorized accounts and up to [limit] newest transactions per requested account in
     * one snapshot. A null [accountId] requests every window. A missing selection yields no
     * window, while a member with no history has a successful empty window. Limit is 1..50.
     */
    fun observePreview(accountId: AccountId? = null, limit: Int = 5): Flow<BankingResult<BankingPreview>>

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

    /**
     * Signals initial readiness and subsequent account or transaction invalidations for this grant.
     * Discard prior pages, cursors and pending reads on each signal. Never reuse them on a new grant.
     */
    fun observeHistoryChanges(): Flow<BankingResult<Unit>>

    /**
     * Reads one bounded snapshot. Order by booking instant descending (undated last), then raw
     * transaction, bank and account strings ascending. A cursor is exclusive and query-specific.
     * Separate pages are not a database snapshot. A missing or inaccessible account is NotFound.
     *
     * @throws IllegalArgumentException for a mismatched cursor or a page size outside 1..50.
     */
    suspend fun getHistoryPage(
        query: TransactionHistoryQuery,
        after: TransactionHistoryCursor? = null,
        pageSize: Int = 30,
    ): BankingResult<TransactionHistoryPage>
}
