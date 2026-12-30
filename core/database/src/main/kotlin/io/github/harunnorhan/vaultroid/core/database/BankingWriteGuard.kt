package io.github.harunnorhan.vaultroid.core.database

import io.github.harunnorhan.vaultroid.core.database.BankingSessionAccess.WriteGrant
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Failure
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

private class WriteDenied : Exception()

/** Call inside the transaction before the first mutation and again at its last suspension point. */
internal suspend fun WriteGrant.admit() {
    checkAccess()
    if (!canWrite()) throw WriteDenied()
    currentCoroutineContext().ensureActive()
}

/** Both recovery reads and confirmations wait behind the same committed ledger boundary. */
internal class BankingWriteGuard(
    private val grant: WriteGrant,
    private val writer: suspend (suspend () -> Unit) -> Unit = { it() },
) {
    suspend fun <T> read(block: suspend (WriteGrant) -> T) = run(false, block)
    suspend fun <T> write(block: suspend (WriteGrant) -> T) = run(true, block)

    private suspend fun <T> run(mutate: Boolean, block: suspend (WriteGrant) -> T): BankingResult<T> {
        if (grant.ownerId.isBlank() || !grant.isCurrent()) return Failure.Unauthorized
        if (grant.provider != DemoBankingStore.PROVIDER) return Failure.NotConfigured
        return coroutineScope {
            val watcher = launch(start = CoroutineStart.UNDISPATCHED) {
                grant.awaitInvalidation()
                this@coroutineScope.cancel("Banking session ended")
            }
            try {
                if (mutate) grant.admit() else grant.checkAccess()
                var recorded: BankingResult<T>? = null
                writer {
                    if (mutate) grant.admit() else grant.checkAccess()
                    recorded = BankingResult.Success(block(grant))
                }
                if (mutate) grant.admit() else grant.checkAccess()
                checkNotNull(recorded)
            } catch (failure: Exception) {
                val result = if (failure is WriteDenied) Failure.Forbidden else failure.bankingFailure()
                grant.checkAccess()
                result
            } finally {
                watcher.cancel()
            }
        }
    }
}
