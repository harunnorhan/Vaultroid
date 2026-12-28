package io.github.harunnorhan.vaultroid.core.database

import io.github.harunnorhan.vaultroid.core.database.BankingSessionAccess.Grant
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Failure
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

internal suspend fun Grant.checkAccess() {
    if (!isCurrent()) throw CancellationException("Banking session ended")
    currentCoroutineContext().ensureActive()
}

internal class BankingReadGuard(
    private val access: BankingSessionAccess,
    private val prepare: suspend (Grant) -> Unit,
) {
    suspend fun <T> read(query: suspend (Grant) -> BankingResult<T>): BankingResult<T> =
        observe({ flowOf(Unit) }, query).first()

    fun <T> observe(
        changes: () -> Flow<Unit>,
        query: suspend (Grant) -> BankingResult<T>,
    ): Flow<BankingResult<T>> {
        // Bind at request time, including when collection starts after a same-owner reauthentication.
        val grant = access.capture() ?: return flowOf(Failure.Unauthorized)
        return flow {
            if (!grant.isCurrent() || grant.ownerId.isBlank()) {
                emit(Failure.Unauthorized)
                return@flow
            }
            if (grant.provider != DemoBankingStore.PROVIDER) {
                emit(Failure.NotConfigured)
                return@flow
            }
            coroutineScope {
                val watcher = launch(start = CoroutineStart.UNDISPATCHED) {
                    grant.awaitInvalidation()
                    this@coroutineScope.cancel("Banking session ended")
                }
                try {
                    grant.checkAccess()
                    prepare(grant)
                    grant.checkAccess()
                    changes().collect {
                        grant.checkAccess()
                        val result = query(grant)
                        grant.checkAccess()
                        // Deliver directly in the collector's context. Never queue or replay a protected value.
                        emit(result)
                    }
                } finally {
                    watcher.cancel()
                }
            }
        }.catch { cause ->
            val failure = cause.bankingFailure()
            grant.checkAccess()
            emit(failure)
        }
    }
}
