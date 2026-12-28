package io.github.harunnorhan.vaultroid.core.database

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.harunnorhan.vaultroid.core.database.demo.DemoBankingFixtures
import io.github.harunnorhan.vaultroid.core.database.demo.DemoDataInitializer
import io.github.harunnorhan.vaultroid.core.database.mapper.toDomain
import io.github.harunnorhan.vaultroid.core.database.mapper.toEntity
import io.github.harunnorhan.vaultroid.core.database.repository.RoomAccountRepository
import io.github.harunnorhan.vaultroid.core.database.repository.RoomTransactionRepository
import io.github.harunnorhan.vaultroid.core.domain.banking.Account
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Failure
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Success
import io.github.harunnorhan.vaultroid.core.domain.banking.Transaction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DemoDataInitializerTest {
    private val database = Room.inMemoryDatabaseBuilder(
        InstrumentationRegistry.getInstrumentation().targetContext,
        VaultroidDatabase::class.java,
    ).build()
    private val initializer = DemoDataInitializer(database)
    private val grant = TestGrant()
    private val fixtures = DemoBankingFixtures(grant.ownerId)
    private val guard = BankingReadGuard({ grant }, initializer::initialize)
    private val accounts = RoomAccountRepository(guard, database::accounts)
    private val transactions = RoomTransactionRepository(guard, database::transactions)

    @After
    fun close() = database.close()

    @Test
    fun concurrentInitializersCommitOneCompleteSnapshotAndPreserveLaterChanges() = runBlocking {
        List(8) {
            async(Dispatchers.IO) { DemoDataInitializer(database).initialize(grant) }
        }.awaitAll()
        val rows = database.accounts().list(grant.provider, grant.ownerId)
        assertEquals(fixtures.accounts.toSet(), rows.map { it.toDomain() }.toSet())
        val history = rows.flatMap { row ->
            database.transactions().snapshot(row.provider, row.ownerId, row.bankId, row.accountId, 20)
        }.map { requireNotNull(it.transaction).toDomain() }
        assertEquals(9, history.size)
        assertEquals(fixtures.transactions.toSet(), history.toSet())

        database.openHelper.writableDatabase.execSQL("UPDATE accounts SET bookedMinor = -95 WHERE accountId = 'everyday'")
        initializer.initialize(grant)
        val changed = fixtures.accounts.first()
        val expected = changed.copy(bookedBalance = changed.bookedBalance.copy(minorUnits = -95))
        assertEquals(Success(expected), accounts.getAccount(changed.id))
        assertEquals(Success(fixtures.transactions.first()), transactions.getTransaction(fixtures.transactions.first().id))
        val newest = fixtures.transactions.slice(1..2)
        assertEquals(Success(newest), transactions.observeTransactions(changed.id, 2).first())
    }

    @Test
    fun revocationAfterBothInsertsRollsBackAndAllowsAFreshInitialization() = runBlocking {
        var sawInsertedHistory = false
        val expiring = TestGrant {
            sawInsertedHistory = database.transactions().exists(grant.provider, grant.ownerId)
            !sawInsertedHistory
        }
        try {
            initializer.initialize(expiring)
            fail("Initialization should have been cancelled")
        } catch (_: CancellationException) {
            assertTrue(sawInsertedHistory)
        }
        assertFalse(database.accounts().exists(grant.provider, grant.ownerId))
        assertFalse(database.transactions().exists(grant.provider, grant.ownerId))
        assertEquals(Success(fixtures.accounts.first()), accounts.getAccount(fixtures.accounts.first().id))
    }

    @Test
    fun authorizedEmptyOwnerAndEmptyHistoryAreDistinctFromMissingOrInaccessibleRecords() = runBlocking {
        initializer.initialize(grant)
        val other = TestGrant("empty-owner")
        val scoped = BankingReadGuard({ other }, initializer::initialize)
        val otherAccounts = RoomAccountRepository(scoped, database::accounts)
        val otherHistory = RoomTransactionRepository(scoped, database::transactions)
        val account = fixtures.accounts.first().copy(ownerId = other.ownerId)
        assertEquals(Success(emptyList<Account>()), otherAccounts.observeAccounts().first())
        assertEquals(Failure.NotFound, otherAccounts.getAccount(account.id))
        assertEquals(Failure.NotFound, otherHistory.observeTransactions(account.id, 1).first())
        database.accounts().insertAll(listOf(account.toEntity(other.provider)))
        assertEquals(Success(account), otherAccounts.getAccount(account.id))
        assertEquals(Success(emptyList<Transaction>()), otherHistory.observeTransactions(account.id, 1).first())
        assertEquals(Failure.NotFound, otherHistory.getTransaction(fixtures.transactions.first().id))
    }

    @Test
    fun invalidStoredValuesFailTheWholeSnapshotAndLookup() = runBlocking {
        initializer.initialize(grant)
        val sql = database.openHelper.writableDatabase
        sql.execSQL("UPDATE accounts SET currency = 'invalid' WHERE accountId = 'everyday'")
        sql.execSQL("UPDATE transactions SET bookedNanos = -1 WHERE amountMinor = 100000")
        val id = fixtures.accounts.first().id
        assertEquals(Failure.InvalidData, accounts.getAccount(id))
        assertEquals(Failure.InvalidData, accounts.observeAccounts().first())
        assertEquals(Failure.InvalidData, transactions.getTransaction(fixtures.transactions.first().id))
        assertEquals(Failure.InvalidData, transactions.observeTransactions(id, 4).first())
    }

    private class TestGrant(
        override val ownerId: String = "demo-reviewer",
        private val current: suspend () -> Boolean = { true },
    ) : BankingSessionAccess.Grant {
        override val provider = DemoBankingStore.PROVIDER
        override suspend fun isCurrent(): Boolean = current()
        override suspend fun awaitInvalidation(): Unit = awaitCancellation()
    }
}
