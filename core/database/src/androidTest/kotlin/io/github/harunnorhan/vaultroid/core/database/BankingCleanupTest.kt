package io.github.harunnorhan.vaultroid.core.database

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.harunnorhan.vaultroid.core.database.demo.DemoBankingFixtures
import io.github.harunnorhan.vaultroid.core.database.mapper.toEntity
import io.github.harunnorhan.vaultroid.core.domain.auth.DemoIdentity
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Failure
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Success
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
    ).build()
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

    private fun changeBalance() {
        database.openHelper.writableDatabase.execSQL("UPDATE accounts SET bookedMinor = -95 WHERE accountId = 'everyday'")
    }

    private suspend fun awaitCleanup() {
        database.accounts().changes().first { !database.accounts().exists("demo", identity.subjectId) }
        assertFalse(database.transactions().exists("demo", identity.subjectId))
    }

    private inner class Session(private val store: DemoBankingStore) : BankingSessionAccess {
        private val revoked = CompletableDeferred<Unit>()
        private val grant = object : BankingSessionAccess.Grant {
            override val ownerId = identity.subjectId
            override val provider = DemoBankingStore.PROVIDER
            override suspend fun isCurrent() = !revoked.isCompleted
            override suspend fun awaitInvalidation() = revoked.await()
        }

        init {
            store.onGranted(identity)
        }

        val accounts = store.accounts(this)
        val transactions = store.transactions(this)

        override fun capture(): BankingSessionAccess.Grant? = grant.takeUnless { revoked.isCompleted }

        fun release(logout: Boolean) {
            revoked.complete(Unit)
            store.onReleased(identity, logout)
        }
    }
}
