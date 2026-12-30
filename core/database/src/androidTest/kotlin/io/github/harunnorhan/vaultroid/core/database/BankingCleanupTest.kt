package io.github.harunnorhan.vaultroid.core.database

import android.database.sqlite.SQLiteAccessPermException
import android.database.sqlite.SQLiteReadOnlyDatabaseException
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.harunnorhan.vaultroid.core.database.demo.DemoBankingFixtures
import io.github.harunnorhan.vaultroid.core.database.mapper.toEntity
import io.github.harunnorhan.vaultroid.core.domain.auth.DemoIdentity
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Failure
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Success
import io.github.harunnorhan.vaultroid.core.domain.banking.ConfirmationMode
import io.github.harunnorhan.vaultroid.core.domain.banking.Money
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferCommand
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferOperation
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferOperationId
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferStatus
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BankingCleanupTest {
    private val database = Room.inMemoryDatabaseBuilder(
        InstrumentationRegistry.getInstrumentation().targetContext,
        VaultroidDatabase::class.java,
    ).addCallback(TransferIntegrity).build()
    private val identity = DemoIdentity("demo-reviewer")
    private val fixtures = DemoBankingFixtures(identity.subjectId)
    private val everyday = fixtures.accounts.first()

    @After
    fun close() = database.close()

    @Test
    fun lockCancelsObserversAndUnlockNeedsFreshReadsOfTheRetainedSnapshot() = runBlocking {
        withTimeout(10_000) {
            val store = DemoBankingStore(lazyOf(database), this)
            val session = Session(store)
            val old = session.transactions.observeTransactions(everyday.id, 1)
            val started = CompletableDeferred<Unit>()
            val observer = launch {
                old.collect {
                    assertEquals(Success(listOf(fixtures.transactions[1])), it)
                    started.complete(Unit)
                }
            }
            started.await()
            session.release(logout = false)
            observer.join()
            assertTrue(observer.isCancelled)
            assertEquals(Failure.Unauthorized, session.accounts.getAccount(everyday.id))
            assertTrue(database.accounts().exists("demo", identity.subjectId))
            val unlocked = Session(store)
            assertEquals(Failure.Unauthorized, old.first())
            assertEquals(Success(everyday), unlocked.accounts.getAccount(everyday.id))
            unlocked.release(logout = false)
        }
    }

    @Test
    fun logoutRemovesOnlyThisPartitionAndFreshAuthenticationRestoresTheOriginalFixtures() = runBlocking {
        withTimeout(10_000) {
            val store = DemoBankingStore(lazyOf(database), this)
            val session = Session(store)
            val before = session.accounts.observeAccounts().first()
            val history = session.transactions.observeTransactions(everyday.id, 10).first()
            assertTrue(before is Success<*>)
            assertTrue(history is Success<*>)
            changeBalance()
            val others = listOf("demo" to "other", "other" to identity.subjectId)
            for ((provider, owner) in others) {
                database.accounts().insertAll(listOf(everyday.copy(ownerId = owner).toEntity(provider)))
                database.transactions().insertAll(listOf(fixtures.transactions.first().toEntity(provider, owner)))
            }

            session.release(logout = true)
            assertEquals(Failure.Unauthorized, session.transactions.getTransaction(fixtures.transactions.first().id))
            awaitCleanup()
            for ((provider, owner) in others) {
                assertTrue(database.accounts().exists(provider, owner))
                assertTrue(database.transactions().exists(provider, owner))
            }
            val fresh = Session(store)
            assertEquals(before, fresh.accounts.observeAccounts().first())
            assertEquals(history, fresh.transactions.observeTransactions(everyday.id, 10).first())
            fresh.release(logout = false)
        }
    }

    @Test
    fun logoutDefersResetUntilTheLastConsumerOfTheSamePartitionReleasesIt() = runBlocking {
        withTimeout(10_000) {
            val store = DemoBankingStore(lazyOf(database), this)
            val first = Session(store)
            val second = Session(store)
            assertEquals(Success(everyday), first.accounts.getAccount(everyday.id))
            changeBalance()
            first.release(logout = true)
            val changed = everyday.copy(bookedBalance = everyday.bookedBalance.copy(minorUnits = -95))
            assertEquals(Success(changed), second.accounts.getAccount(everyday.id))
            second.release(logout = false)
            awaitCleanup()
        }
    }

    private fun command() = TransferCommand(
        TransferOperationId.random(), everyday.id, fixtures.accounts[1].id, Money(25000L, everyday.currency),
    )

    @Test
    fun closingGenerationAllowsExistingReadersButBlocksTransfersAndNewConsumers() = runBlocking {
        withTimeout(10_000) {
            val store = DemoBankingStore(lazyOf(database), this)
            val first = Session(store)
            val peer = Session(store)
            assertFalse(store.isLedgerOpen(first.grant))
            assertEquals(LedgerAccess.Ready, store.openLedger(first.grant, false))
            assertTrue(store.isLedgerOpen(first.grant))
            val request = command()
            val transfers = store.transfers(first.grant)
            val result = transfers.confirm(request, ConfirmationMode.New) as Success
            assertEquals(TransferStatus.Succeeded, (result.value as TransferOperation).status)
            first.release(true)
            val next = Session(store)
            assertFalse(store.isLedgerOpen(first.grant))
            assertFalse(store.isLedgerOpen(peer.grant))
            assertFalse(store.isLedgerOpen(next.grant))
            assertEquals(LedgerAccess.Unavailable, store.openLedger(next.grant, true))
            assertEquals(Failure.Unauthorized, transfers.confirm(request, ConfirmationMode.New))
            assertEquals(Failure.Forbidden, store.transfers(peer.grant).confirm(command(), ConfirmationMode.New))
            assertEquals(Success(result.value), store.transfers(peer.grant).operation(request.operationId))
            assertTrue(database.resets().ticket("demo", identity.subjectId) != null)
            peer.release(false)
            assertEquals(LedgerAccess.Ready, store.openLedger(next.grant, false))
            assertEquals(Success(everyday), next.accounts.getAccount(everyday.id))
            assertEquals(Failure.NotFound, store.transfers(next.grant).operation(request.operationId))
            assertEquals(null, database.resets().ticket("demo", identity.subjectId))
            next.release(false)
        }
    }

    @Test
    fun fileReopenRequiresDecisionAndFailedDeletionKeepsMarkerUntilNextOpen() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "reset-${UUID.randomUUID()}.db"
        suspend fun openTestLedger(block: suspend (VaultroidDatabase) -> Unit) {
            val db = VaultroidDatabase.open(context, name)
            try {
                block(db)
            } finally {
                db.close()
            }
        }
        val request = command()
        val owner = identity.subjectId
        openTestLedger { db ->
            val store = DemoBankingStore(lazyOf(db), this)
            val first = Session(store)
            assertEquals(LedgerAccess.Ready, store.openLedger(first.grant, false))
            val saved = store.transfers(first.grant).confirm(request, ConfirmationMode.New) as Success
            assertEquals(TransferStatus.Succeeded, (saved.value as TransferOperation).status)
            first.release(false)
        }
        openTestLedger { db ->
            val store = DemoBankingStore(lazyOf(db), this)
            val fresh = Session(store)
            assertEquals(LedgerAccess.DecisionRequired, store.openLedger(fresh.grant, false))
            assertEquals(Failure.Unavailable, fresh.accounts.getAccount(everyday.id))
            assertEquals(LedgerAccess.Ready, store.openLedger(fresh.grant, true))
            val reloaded = store.transfers(fresh.grant).operation(request.operationId) as Success
            assertEquals(TransferStatus.Succeeded, reloaded.value.status)
            db.openHelper.writableDatabase.execSQL(
                "CREATE TEMP TRIGGER fail_reset BEFORE DELETE ON accounts BEGIN SELECT RAISE(ABORT, 'test'); END",
            )
            fresh.release(true)
            coroutineContext[kotlinx.coroutines.Job]!!.children.toList().forEach { it.join() }
            assertTrue(db.resets().ticket("demo", owner) != null)
            assertTrue(db.operations().exists("demo", owner))
            val blocked = Session(store)
            assertEquals(LedgerAccess.Unavailable, store.openLedger(blocked.grant, true))
            // Close with a durable marker, just as a process could stop before a retry.
        }
        openTestLedger { db ->
            val store = DemoBankingStore(lazyOf(db), this)
            val last = Session(store)
            assertEquals(LedgerAccess.Ready, store.openLedger(last.grant, false))
            assertFalse(db.operations().exists("demo", owner))
            assertEquals(null, db.resets().ticket("demo", owner))
            assertEquals(Success(everyday), last.accounts.getAccount(everyday.id))
            last.release(false)
        }
    }

    @Test
    fun readOnlyOrDeniedMarkerStorageKeepsTheNextGenerationBlocked() = runBlocking {
        for (failure in listOf(SQLiteReadOnlyDatabaseException(), SQLiteAccessPermException())) {
            val original = LedgerGrant()
            val next = LedgerGrant()
            var readOnly = true
            var deleted = false
            val partitions = DemoPartitions(this, { _, ticket ->
                if (readOnly) throw failure
                ticket
            }) { _, _ -> deleted = true }
            val owner = original.ownerId
            partitions.acquire(owner, original)
            partitions.access(original, {}) {}
            partitions.release(owner, original, logout = true)
            partitions.acquire(owner, next)
            coroutineContext[kotlinx.coroutines.Job]!!.children.toList().forEach { it.join() }
            val guard = BankingReadGuard({ next }) { partitions.access(next, {}) {} }
            assertEquals(Failure.Unavailable, guard.read<Unit> { error("Access before reset") })
            assertFalse(partitions.writable(original))
            assertFalse(partitions.writable(next))
            assertFalse(deleted)
            readOnly = false
            partitions.access(next, { check(deleted) }) {}
            assertTrue(partitions.writable(next))
        }
    }

    private fun changeBalance() {
        database.openHelper.writableDatabase.execSQL("UPDATE accounts SET bookedMinor = -95 WHERE accountId = 'everyday'")
    }

    private suspend fun awaitCleanup() {
        database.accounts().changes().first { !database.accounts().exists("demo", identity.subjectId) }
        assertFalse(database.transactions().exists("demo", identity.subjectId))
    }

    private inner class Session(private val store: DemoBankingStore) : BankingSessionAccess {
        private val revoked = CompletableDeferred<Unit>()
        val grant = object : BankingSessionAccess.WriteGrant {
            override suspend fun canWrite() = isCurrent()
            override val ownerId = identity.subjectId
            override val provider = DemoBankingStore.PROVIDER
            override suspend fun isCurrent() = !revoked.isCompleted
            override suspend fun awaitInvalidation() = revoked.await()
        }

        init {
            store.onGranted(identity, grant)
        }

        val accounts = store.accounts(this)
        val transactions = store.transactions(this)

        override fun capture(): BankingSessionAccess.Grant? = grant.takeUnless { revoked.isCompleted }

        fun release(logout: Boolean) {
            revoked.complete(Unit)
            store.onReleased(identity, grant, logout)
        }
    }
}
