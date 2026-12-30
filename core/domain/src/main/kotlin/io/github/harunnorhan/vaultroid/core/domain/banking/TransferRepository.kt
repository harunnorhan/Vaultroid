package io.github.harunnorhan.vaultroid.core.domain.banking

enum class ConfirmationMode { New, ResumePrepared }

/**
 * Bound to one original grant. Only an explicit visible review may call confirm.
 * A New request that finds an existing preparation returns it without executing.
 * ResumePrepared can never create a record. Reconcile lost delivery through operation().
 */
interface TransferRepository {
    suspend fun confirm(command: TransferCommand, mode: ConfirmationMode): BankingResult<TransferDecision>
    suspend fun operation(id: TransferOperationId): BankingResult<TransferOperation>

    /** Exclusive cursor in descending creation instant and operation ID order. */
    suspend fun operations(
        after: TransferOperationId? = null,
        limit: Int = 20,
    ): BankingResult<List<TransferOperation>>
}
