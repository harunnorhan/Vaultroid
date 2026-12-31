package io.github.harunnorhan.vaultroid.core.database

import android.content.Context
import androidx.room.withTransaction
import io.github.harunnorhan.vaultroid.core.database.BankingSessionAccess.Grant
import io.github.harunnorhan.vaultroid.core.database.BankingSessionAccess.WriteGrant
import io.github.harunnorhan.vaultroid.core.database.demo.DemoCardFixtures
import io.github.harunnorhan.vaultroid.core.database.demo.DemoDataInitializer
import io.github.harunnorhan.vaultroid.core.database.entity.DemoResetEntity
import io.github.harunnorhan.vaultroid.core.database.mapper.encodeIdentity
import io.github.harunnorhan.vaultroid.core.database.repository.RoomAccountRepository
import io.github.harunnorhan.vaultroid.core.database.repository.RoomCardRepository
import io.github.harunnorhan.vaultroid.core.database.repository.RoomTransactionRepository
import io.github.harunnorhan.vaultroid.core.database.repository.RoomTransferRepository
import io.github.harunnorhan.vaultroid.core.database.repository.readCards
import io.github.harunnorhan.vaultroid.core.database.repository.verifyTransferIntegrity
import io.github.harunnorhan.vaultroid.core.domain.auth.DemoIdentity
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountRepository
import io.github.harunnorhan.vaultroid.core.domain.banking.CardRepository
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionRepository
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferRepository
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

enum class LedgerAccess { Ready, DecisionRequired, Unavailable }

/** Process-wide Room storage. Login and logout notifications never wait for disk or a writer. */
class DemoBankingStore internal constructor(
    private val database: Lazy<VaultroidDatabase>,
    cleanupScope: CoroutineScope,
) {
    constructor(context: Context) : this(
        lazy { VaultroidDatabase.open(context.applicationContext) },
        CoroutineScope(SupervisorJob() + Dispatchers.IO),
    )

    private val partitions = DemoPartitions(cleanupScope, ::markReset, ::deleteMarked)

    fun onGranted(identity: DemoIdentity, consumer: Any) = partitions.acquire(identity.subjectId, consumer)
    fun onReleased(identity: DemoIdentity, consumer: Any, logout: Boolean) =
        partitions.release(identity.subjectId, consumer, logout)

    fun accounts(access: BankingSessionAccess): AccountRepository =
        RoomAccountRepository(BankingReadGuard(access, ::prepare)) { database.value.accounts() }

    fun transactions(access: BankingSessionAccess): TransactionRepository =
        RoomTransactionRepository(BankingReadGuard(access, ::prepare)) { database.value.transactions() }

    fun cards(original: WriteGrant): CardRepository =
        RoomCardRepository(BankingReadGuard({ original }, ::prepare), writer(original)) { database.value }

    fun transfers(original: WriteGrant): TransferRepository =
        RoomTransferRepository(writer(original)) { database.value }

    private fun writer(original: WriteGrant): BankingWriteGuard {
        val grant = object : WriteGrant by original {
            override suspend fun canWrite() = original.canWrite() && partitions.writable(original)
        }
        return BankingWriteGuard(grant) { block ->
            withContext(Dispatchers.IO) {
                partitions.access(grant, ::initialize) { block() }
            }
        }
    }

    /** In-memory readiness only. The caller must still verify its live grant before rendering. */
    fun isLedgerOpen(grant: Grant): Boolean = grant.provider == PROVIDER && partitions.writable(grant)

    /** A cold process cannot distinguish an ordinary crash from logout before marker commit. */
    suspend fun openLedger(grant: Grant, continuePrevious: Boolean): LedgerAccess {
        if (grant.provider != PROVIDER || grant.ownerId.isBlank() || !grant.isCurrent()) return LedgerAccess.Unavailable
        return try {
            withContext(Dispatchers.IO) {
                partitions.access(grant, { initialize(it, continuePrevious) }) {}
            }
            grant.checkAccess()
            LedgerAccess.Ready
        } catch (_: DecisionRequired) {
            grant.checkAccess()
            LedgerAccess.DecisionRequired
        } catch (failure: Exception) {
            failure.bankingFailure()
            grant.checkAccess()
            LedgerAccess.Unavailable
        }
    }

    private suspend fun prepare(grant: Grant) = withContext(Dispatchers.IO) {
        partitions.access(grant, ::initialize) {}
    }

    private suspend fun initialize(grant: Grant) = initialize(grant, false)

    private suspend fun initialize(grant: Grant, continuePrevious: Boolean) {
        val db = database.value
        val owner = encodeIdentity(grant.ownerId)
        db.resets().ticket(PROVIDER, owner)?.let { deleteMarked(grant.ownerId, it) }
        grant.checkAccess()
        db.withTransaction {
            db.verifyTransferIntegrity(PROVIDER, owner)
            val cards = db.readCards(PROVIDER, owner)
            if (cards.isNotEmpty() && cards.size != DemoCardFixtures.cards.size) throw InvalidBankingData()
            // A card returned to Active still represents activity before a possible interrupted logout.
            val changed = cards.any { it.revision != 0L }
            if (!continuePrevious && (changed || db.operations().exists(PROVIDER, owner))) throw DecisionRequired()
            DemoDataInitializer(db).initialize(grant)
        }
    }

    // Persist intent separately. A rollback of deletion must leave a durable retry ticket.
    private suspend fun markReset(rawOwner: String, ticket: String): String {
        val db = database.value
        val owner = encodeIdentity(rawOwner)
        return db.withTransaction {
            db.resets().ticket(PROVIDER, owner) ?: ticket.also {
                db.resets().insert(DemoResetEntity(PROVIDER, owner, ticket))
            }
        }
    }

    private suspend fun deleteMarked(rawOwner: String, ticket: String) {
        val db = database.value
        val owner = encodeIdentity(rawOwner)
        db.withTransaction {
            if (db.resets().ticket(PROVIDER, owner) != ticket) throw InvalidBankingData()
            db.operations().deletePartition(PROVIDER, owner)
            db.cards().deleteMarked(PROVIDER, owner, ticket)
            db.accounts().deletePartition(PROVIDER, owner)
            if (db.operations().exists(PROVIDER, owner) || db.cards().exists(PROVIDER, owner) ||
                db.accounts().exists(PROVIDER, owner) || db.transactions().exists(PROVIDER, owner) ||
                db.resets().delete(PROVIDER, owner, ticket) != 1
            ) throw InvalidBankingData()
        }
    }

    companion object {
        const val PROVIDER = "demo"
    }

    private class DecisionRequired : IOException()
}

/** One active generation per owner. Consumers joining during reset wait outside the old cohort. */
internal class DemoPartitions(
    private val scope: CoroutineScope,
    private val mark: suspend (String, String) -> String,
    private val delete: suspend (String, String) -> Unit,
) {
    private class Generation {
        val readers = mutableSetOf<Any>()
        val waiting = mutableSetOf<Any>()
        var closing = false
        var ready = false
    }

    private val partitions = mutableMapOf<String, Generation>()
    private val writer = Mutex()

    fun acquire(owner: String, consumer: Any) {
        synchronized(partitions) {
            val generation = partitions.getOrPut(owner, ::Generation)
            check(if (generation.closing) generation.waiting.add(consumer) else generation.readers.add(consumer))
        }
    }

    fun release(owner: String, consumer: Any, logout: Boolean) {
        val retired = synchronized(partitions) {
            val current = partitions.getValue(owner)
            check(current.readers.remove(consumer) || current.waiting.remove(consumer))
            if (logout) current.closing = true
            if (!current.closing) return
            current
        }
        scope.launch {
            writer.withLock {
                try {
                    drain(owner, retired)
                } catch (failure: Exception) {
                    // Leave the closing generation intact. Only a subsequent request retries.
                    failure.bankingFailure()
                }
            }
        }
    }

    fun writable(grant: Grant): Boolean = synchronized(partitions) {
        partitions[grant.ownerId]?.let { it.ready && !it.closing && grant.consumer in it.readers } == true
    }

    suspend fun access(grant: Grant, initialize: suspend (Grant) -> Unit, block: suspend () -> Unit) =
        writer.withLock {
            grant.checkAccess()
            val owner = grant.ownerId
            val old = synchronized(partitions) { partitions[owner]?.takeIf { it.closing } }
            if (old != null) drain(owner, old)
            val generation = synchronized(partitions) {
                partitions[owner]?.takeIf { grant.consumer in it.readers && (!it.closing || it.ready) }
            } ?: throw IOException("Ledger reset outstanding")
            grant.checkAccess()
            if (!generation.ready) {
                initialize(grant)
                grant.checkAccess()
                synchronized(partitions) {
                    if (generation.closing || grant.consumer !in generation.readers) throw IOException("Ledger closed")
                    generation.ready = true
                }
            }
            grant.checkAccess()
            block()
        }

    // Only called with the writer held. A stale worker cannot mark or delete the replacement generation.
    private suspend fun drain(owner: String, retiring: Generation) {
        if (synchronized(partitions) { partitions[owner] !== retiring }) return
        val ticket = mark(owner, UUID.randomUUID().toString())
        if (synchronized(partitions) { retiring.readers.isNotEmpty() }) return
        delete(owner, ticket)
        synchronized(partitions) {
            partitions[owner] = Generation().also { it.readers.addAll(retiring.waiting) }
        }
    }
}
