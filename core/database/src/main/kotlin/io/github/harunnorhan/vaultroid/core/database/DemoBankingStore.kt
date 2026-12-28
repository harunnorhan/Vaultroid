package io.github.harunnorhan.vaultroid.core.database

import android.content.Context
import io.github.harunnorhan.vaultroid.core.database.BankingSessionAccess.Grant
import io.github.harunnorhan.vaultroid.core.database.demo.DemoDataInitializer
import io.github.harunnorhan.vaultroid.core.database.mapper.encodeIdentity
import io.github.harunnorhan.vaultroid.core.database.repository.RoomAccountRepository
import io.github.harunnorhan.vaultroid.core.database.repository.RoomTransactionRepository
import io.github.harunnorhan.vaultroid.core.domain.auth.DemoIdentity
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountRepository
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Process-wide storage. Only repositories bound to the activity's read-only session access can read it. */
class DemoBankingStore internal constructor(
    private val database: Lazy<VaultroidDatabase>,
    cleanupScope: CoroutineScope,
) {
    constructor(context: Context) : this(
        lazy { VaultroidDatabase.open(context.applicationContext) },
        CoroutineScope(SupervisorJob() + Dispatchers.IO),
    )

    private val partitions = DemoPartitions(cleanupScope) { owner ->
        database.value.accounts().deletePartition(PROVIDER, encodeIdentity(owner))
    }

    fun onGranted(identity: DemoIdentity) = partitions.acquire(identity.subjectId)

    fun onReleased(identity: DemoIdentity, logout: Boolean) = partitions.release(identity.subjectId, logout)

    fun accounts(access: BankingSessionAccess): AccountRepository =
        RoomAccountRepository(BankingReadGuard(access, ::prepare)) { database.value.accounts() }

    fun transactions(access: BankingSessionAccess): TransactionRepository =
        RoomTransactionRepository(BankingReadGuard(access, ::prepare)) { database.value.transactions() }

    private suspend fun prepare(grant: Grant) = withContext(Dispatchers.IO) {
        partitions.prepare(grant) { DemoDataInitializer(database.value).initialize(grant) }
    }

    companion object {
        const val PROVIDER = "demo"
    }
}

/**
 * Main-thread lifecycle notifications never wait for I/O. A reset ticket survives a failed delete.
 * The writer mutex orders the old worker and the next authorized initialization, whichever arrives first.
 * Consumer counts protect shared fixtures only. They cannot grant access.
 */
internal class DemoPartitions(
    private val scope: CoroutineScope,
    private val delete: suspend (String) -> Unit,
) {
    private class Partition {
        var consumers = 0
        var resetWhenIdle = false
        var pending: Any? = null
        var ready = false
    }

    private val partitions = mutableMapOf<String, Partition>()
    private val writer = Mutex()

    fun acquire(owner: String) {
        synchronized(partitions) {
            partitions.getOrPut(owner, ::Partition).consumers++
        }
    }

    fun release(owner: String, logout: Boolean) {
        val ticket = synchronized(partitions) {
            val partition = partitions.getValue(owner)
            partition.resetWhenIdle = partition.resetWhenIdle || logout
            if (--partition.consumers > 0) return
            if (!partition.resetWhenIdle && partition.pending == null) {
                partitions.remove(owner)
                return
            }
            partition.ready = false
            partition.resetWhenIdle = false
            Any().also { partition.pending = it }
        }
        scope.launch {
            writer.withLock {
                val idle = synchronized(partitions) {
                    partitions[owner]?.let { it.pending === ticket && it.consumers == 0 } == true
                }
                if (idle) {
                    try {
                        reset(owner, ticket)
                    } catch (failure: Exception) {
                        // A future authorized read can retry once. Never loop, log storage details or swallow bugs.
                        failure.bankingFailure()
                    }
                }
            }
        }
    }

    suspend fun prepare(grant: Grant, initialize: suspend () -> Unit) = writer.withLock {
        grant.checkAccess()
        val owner = grant.ownerId
        val ticket = synchronized(partitions) {
            val partition = partitions[owner] ?: throw kotlinx.coroutines.CancellationException("Session released")
            if (partition.ready) return@withLock
            partition.pending
        }
        if (ticket != null) reset(owner, ticket)
        grant.checkAccess()
        initialize()
        grant.checkAccess()
        synchronized(partitions) {
            partitions[owner]?.let { if (it.pending == null) it.ready = true }
        }
    }

    private suspend fun reset(owner: String, ticket: Any) {
        delete(owner)
        synchronized(partitions) {
            val partition = partitions[owner] ?: return
            if (partition.pending === ticket) {
                partition.pending = null
                if (partition.consumers == 0) partitions.remove(owner)
            }
        }
    }
}
