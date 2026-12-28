package io.github.harunnorhan.vaultroid.core.database

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.harunnorhan.vaultroid.core.database.dao.HISTORY_QUERY
import io.github.harunnorhan.vaultroid.core.database.entity.AccountEntity
import io.github.harunnorhan.vaultroid.core.database.entity.TransactionEntity
import io.github.harunnorhan.vaultroid.core.database.mapper.encodeIdentity
import io.github.harunnorhan.vaultroid.core.database.mapper.encodeTransactionId
import io.github.harunnorhan.vaultroid.core.database.mapper.toDomain
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.produceIn
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BankingDaoTest {
    private val database = Room.inMemoryDatabaseBuilder(
        InstrumentationRegistry.getInstrumentation().targetContext,
        VaultroidDatabase::class.java,
    ).build()
    private val accounts = database.accounts()
    private val transactions = database.transactions()
    private val account = AccountEntity("demo", "owner", "bank", "one", "First", "TRY", 100L, null, 0L, 1L)

    @After
    fun close() = database.close()

    @Test
    fun compositeKeysAndForeignKeysRejectDuplicatesAndCrossPartitionReferences() = runBlocking {
        accounts.insertAll(listOf(account))
        expect<SQLiteConstraintException> { accounts.insertAll(listOf(account.copy(bookedMinor = 200L))) }
        val row = transaction("entry")
        transactions.insertAll(listOf(row))
        expect<SQLiteConstraintException> { transactions.insertAll(listOf(row.copy(amountMinor = 42L))) }
        listOf(
            row.copy(provider = "other"),
            row.copy(ownerId = "other"),
            row.copy(bankId = "other"),
            row.copy(accountId = "other"),
        ).forEach { orphan ->
            expect<SQLiteConstraintException> { transactions.insertAll(listOf(orphan)) }
        }
        assertEquals(100L, accounts.list("demo", "owner").single().bookedMinor)
        assertEquals(row.amountMinor, snapshot(2).single().transaction?.amountMinor)
    }

    @Test
    fun repeatedIdsRemainIsolatedAcrossAllKeysAndDeleteOnlyCascadesWithinThePartition() = runBlocking {
        val partitions = listOf(
            account, account.copy(ownerId = "second"), account.copy(provider = "other"),
            account.copy(bankId = "second"), account.copy(accountId = "two"),
        )
        accounts.insertAll(partitions)
        transactions.insertAll(partitions.mapIndexed { index, a ->
            transaction("same", a).copy(amountMinor = index.toLong())
        })
        assertEquals(
            listOf(account, account.copy(accountId = "two"), account.copy(bankId = "second")),
            accounts.list("demo", "owner"),
        )
        partitions.forEachIndexed { index, a ->
            assertEquals(index.toLong(), lookup(a, "same")?.amountMinor)
            assertEquals(index.toLong(), snapshot(5, a).single().transaction?.amountMinor)
        }
        assertNull(lookup(account, "absent"))
        assertEquals(3, accounts.deletePartition("demo", "owner"))
        assertEquals(0, accounts.deletePartition("demo", "owner"))
        assertFalse(accounts.exists("demo", "owner"))
        assertFalse(transactions.exists("demo", "owner"))
        assertNull(lookup(account, "same"))
        assertEquals(1L, lookup(partitions[1], "same")?.amountMinor)
        assertEquals(2L, lookup(partitions[2], "same")?.amountMinor)
    }

    @Test
    fun invalidationsDistinguishMissingEmptyPopulatedAndDeletedAccounts() = runBlocking {
        withTimeout(10_000) {
            val owners = accounts.changes().map { accounts.exists("demo", "owner") }.distinctUntilChanged().produceIn(this)
            val history = transactions.changes().map {
                snapshot(1).map { it.transaction?.amountMinor }
            }.distinctUntilChanged().produceIn(this)
            try {
                assertFalse(owners.receive())
                assertTrue(history.receive().isEmpty())
                accounts.insertAll(listOf(account))
                assertTrue(owners.receive())
                assertNull(history.receive().single())
                transactions.insertAll(listOf(transaction("a")))
                assertEquals(-25L, history.receive().single())
                accounts.deletePartition("demo", "owner")
                assertFalse(owners.receive())
                assertTrue(history.receive().isEmpty())
            } finally {
                owners.cancel()
                history.cancel()
            }
        }
    }

    @Test
    fun nanosecondsAndRawUtf16IdsOrderBothDatedAndUndatedTiesBeforeTheLimit() = runBlocking {
        accounts.insertAll(listOf(account))
        val supplementary = "\uD800\uDC00"
        val privateUse = "\uE000"
        transactions.insertAll(
            listOf(
                transaction("b").pending(),
                transaction(privateUse),
                transaction("a").pending(),
                transaction("older").copy(bookedSeconds = -1L),
                transaction(supplementary),
                transaction("newer").copy(bookedNanos = 2L),
            ),
        )
        val expected = listOf("newer", supplementary, privateUse, "older", "a", "b")
        for (limit in 1..expected.size + 1) {
            val ids = snapshot(limit).map { requireNotNull(it.transaction).toDomain().id.value }
            assertEquals(expected.take(limit), ids)
        }
        expect<IllegalArgumentException> { snapshot(0) }
        expect<IllegalArgumentException> { snapshot(-1) }
    }

    @Test
    fun actualBoundedHistoryQueryUsesTheScopedIndexWithoutATemporarySort() {
        val plan = database.openHelper.readableDatabase.query(
            "EXPLAIN QUERY PLAN $HISTORY_QUERY",
            arrayOf<Any>(account.provider, account.ownerId, account.bankId, account.accountId, 3),
        ).use { cursor ->
            val column = cursor.getColumnIndexOrThrow("detail")
            buildList { while (cursor.moveToNext()) add(cursor.getString(column)) }
        }
        assertTrue(plan.any { "index_transactions_history" in it })
        assertFalse(plan.any { "TEMP B-TREE" in it })
    }

    @Test
    fun opaqueIdentifiersAndReferencesRoundTripThroughAndroidSqlite() = runBlocking {
        val owner = "~\u0000ö"
        val bank = " bank\uD800"
        val number = "\uDC00-01 "
        val reference = "\uFEFFe\u0301"
        val id = "\uFEFF\u0000\uD800"
        val stored = account.copy(
            ownerId = encodeIdentity(owner),
            bankId = encodeIdentity(bank),
            accountId = encodeIdentity(number),
        )
        accounts.insertAll(listOf(stored))
        transactions.insertAll(listOf(transaction(id, stored).copy(providerReference = encodeIdentity(reference))))
        val value = requireNotNull(
            accounts.find(stored.provider, stored.ownerId, stored.bankId, stored.accountId),
        ).toDomain()
        val entry = requireNotNull(lookup(stored, id)).toDomain()
        assertEquals(owner, value.ownerId)
        assertEquals(bank, value.id.bankId)
        assertEquals(number, value.id.value)
        assertEquals(value.id, entry.id.accountId)
        assertEquals(id, entry.id.value)
        assertEquals(reference, entry.providerReference)
    }

    @Test
    fun corruptStorageIsRejectedBeforeLossyConversionOrUse() = runBlocking {
        accounts.insertAll(listOf(account))
        transactions.insertAll(listOf(transaction("entry")))
        val sql = database.openHelper.writableDatabase
        sql.execSQL("UPDATE accounts SET bookedMinor = 1.25")
        expect<InvalidBankingData> { accounts.list("demo", "owner") }
        sql.execSQL("UPDATE accounts SET bookedMinor = X'00'")
        expect<InvalidBankingData> { accounts.find("demo", "owner", "bank", "one") }
        sql.execSQL("UPDATE transactions SET amountMinor = 'invalid'")
        expect<InvalidBankingData> { snapshot(1) }
        expect<InvalidBankingData> { lookup(account, "entry") }
        sql.execSQL("UPDATE transactions SET amountMinor = X'00'")
        expect<InvalidBankingData> { snapshot(1) }
        sql.execSQL("UPDATE transactions SET amountMinor = 1, bookedNanos = NULL")
        expect<InvalidBankingData> { requireNotNull(snapshot(1).single().transaction).toDomain() }
        sql.execSQL("UPDATE transactions SET bookedNanos = 0, transactionId = X'01'")
        expect<InvalidBankingData> { requireNotNull(snapshot(1).single().transaction).toDomain() }
    }

    private fun transaction(id: String, a: AccountEntity = account) = TransactionEntity(
        a.provider, a.ownerId, a.bankId, a.accountId, encodeTransactionId(id),
        -25L, a.currency, "Purchase", "Booked", null, null, 0L, 1L,
    )

    private fun TransactionEntity.pending() = copy(status = "Pending", bookedSeconds = null, bookedNanos = null)

    private suspend fun lookup(a: AccountEntity, id: String) =
        transactions.find(a.provider, a.ownerId, a.bankId, a.accountId, encodeTransactionId(id))

    private suspend fun snapshot(limit: Int, a: AccountEntity = account) =
        transactions.snapshot(a.provider, a.ownerId, a.bankId, a.accountId, limit)

    private inline fun <reified T : Exception> expect(block: () -> Unit) {
        try {
            block()
            fail("Expected ${T::class.simpleName}")
        } catch (exception: Exception) {
            if (exception !is T) throw exception
        }
    }
}
