package io.github.harunnorhan.vaultroid.core.database

import android.os.SystemClock
import android.util.Log
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.harunnorhan.vaultroid.core.database.mapper.toDomain
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Failure
import io.github.harunnorhan.vaultroid.core.domain.banking.Transaction
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionCategory
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionDirection
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionHistoryCursor
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionHistoryQuery
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionHistoryScope.Pinned
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionStatus
import io.github.harunnorhan.vaultroid.core.domain.banking.transactionHistoryOrder
import java.time.Instant
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TransactionHistoryDaoTest {
    // Only replay generated queries against this isolated synthetic database. Never log bind values.
    private class Read(val sql: String, val args: Array<Any?>)
    private val reads = CopyOnWriteArrayList<Read>()
    @Volatile private var recording = false
    private val db = Room.inMemoryDatabaseBuilder(
        InstrumentationRegistry.getInstrumentation().targetContext, VaultroidDatabase::class.java,
    ).setQueryCallback(Dispatchers.Unconfined) { sql, args ->
        if (recording && "INDEXED BY index_transactions_history" in sql) {
            reads.add(Read(sql, args.toTypedArray()))
        }
    }.build()
    private val history = db.testHistory()
    private val all = TransactionHistoryQuery()
    private val plans = mutableSetOf<String>()

    @After
    fun close() = db.close()

    @Test
    fun corruptLookaheadAndAccountStorageRejectTheWholePageBeforePublication() = runBlocking {
        val account = historyAccount("one", "one")
        db.accounts().insertAll(listOf(account))
        db.transactions().insertAll(listOf(account.entry("a", 2), account.entry("b", 1)))
        val sql = db.openHelper.writableDatabase
        for (change in listOf(
            "amountMinor = X'01'", "amountMinor = 1.5", "amountMinor = 1, bookedNanos = NULL",
            "bookedNanos = 1000000000", "bookedNanos = 0, providerReference = '~invalid'",
            "providerReference = NULL, transactionId = X'01'",
        )) {
            sql.execSQL("UPDATE transactions SET $change WHERE bookedSeconds = 1")
            assertEquals(Failure.InvalidData, history.getHistoryPage(all, pageSize = 1))
        }
        sql.execSQL("DELETE FROM transactions WHERE bookedSeconds = 1")
        sql.execSQL("UPDATE accounts SET bookedMinor = X'00'")
        assertEquals(Failure.InvalidData, history.getHistoryPage(all))
        assertEquals(Failure.InvalidData, history.getHistoryPage(TransactionHistoryQuery(Pinned(account.toDomain().id))))
    }

    @Test
    fun actualRangePlansUseScopedIndexAndBoundCandidateRowsOnLargeHistory() = runBlocking {
        val accounts = List(4) { historyAccount("bank-$it", "shared") }
        db.accounts().insertAll(accounts)
        val records = accounts.flatMap { account ->
            List(512) { index ->
                val seconds = if (index < 492) (index / 3).toLong() else null
                account.entry("entry-$index", seconds, (index % 2).toLong()).copy(
                    merchant = if (index % 31 == 0) "Focus %_" else "Fixture",
                )
            }
        }
        db.transactions().insertAll(records)
        val expected = records.map { it.toDomain() }.sortedWith(transactionHistoryOrder)
        val account = accounts.first()
        val id = account.toDomain().id
        val single = expected.filter { it.id.accountId == id }
        val start = SystemClock.elapsedRealtimeNanos()
        val preview = db.transactions().snapshot(account.provider, account.ownerId, account.bankId, account.accountId, 30)
        val elapsed = SystemClock.elapsedRealtimeNanos() - start
        assertEquals(single.take(30), preview.map { requireNotNull(it.transaction).toDomain() })
        Log.i("HistoryEvidence", "isolated rows=2048 accounts=4 page=30 scoped preview ns=$elapsed")

        verifyPage("single", TransactionHistoryQuery(Pinned(id)), single, 0, 1)
        verifyPage("first", all, expected, 0, 4)
        verifyPage("deep", all, expected, 1500, 4)
        verifyPage("dated-to-undated", all, expected, 1950, 4)
        verifyPage("undated", all, expected, 1972, 4)
        val filter = TransactionHistoryQuery(
            direction = TransactionDirection.Outgoing, category = TransactionCategory.Purchase,
            status = TransactionStatus.Booked, search = "focus %_",
            fromInclusive = Instant.EPOCH, untilExclusive = Instant.ofEpochSecond(164),
        )
        val filtered = expected.filter { it.merchant == "Focus %_" && it.bookedAt != null }
        verifyPage("combined", filter, filtered, 0, 4)
        verifyPage("combined-append", filter, filtered, 30, 4)
        assertEquals(setOf("first", "tie", "older", "undated"), plans)
    }

    private suspend fun verifyPage(
        name: String,
        query: TransactionHistoryQuery,
        expected: List<Transaction>,
        offset: Int,
        accountCount: Int,
    ) {
        val cursor = expected.getOrNull(offset - 1)?.let { TransactionHistoryCursor(query, it.bookedAt, it.id) }
        reads.clear()
        recording = true
        val start = SystemClock.elapsedRealtimeNanos()
        val result = try {
            history.getHistoryPage(query, cursor)
        } finally {
            recording = false
        }
        val elapsed = SystemClock.elapsedRealtimeNanos() - start
        val page = result.page()
        assertEquals(expected.drop(offset).take(30), page.transactions)
        assertEquals(offset + 30 < expected.size, page.next != null)

        var starts = 0
        var remaining = 0
        var candidates = 0
        val sql = db.openHelper.readableDatabase
        for (read in reads) {
            val kind = when {
                "t.bookedSeconds IS NULL" in read.sql -> "undated"
                "t.bookedSeconds IS ?" in read.sql -> "tie"
                "t.bookedSeconds <= ?" in read.sql -> "older"
                else -> "first"
            }
            val plan = sql.query("EXPLAIN QUERY PLAN " + read.sql, read.args).use { rows ->
                val detail = rows.getColumnIndexOrThrow("detail")
                buildList { while (rows.moveToNext()) add(rows.getString(detail)) }
            }
            assertTrue(plan.any { "index_transactions_history" in it })
            assertFalse(plan.any { "TEMP B-TREE" in it })
            assertFalse(read.sql.contains("OFFSET", ignoreCase = true))
            if (plans.add(kind)) Log.i("HistoryEvidence", "$kind plan=" + plan.joinToString())
            if (kind == "first" || kind == "tie") {
                starts++
                remaining = 31
            }
            val requested = (read.args.last() as Number).toInt()
            assertEquals(remaining, requested)
            val count = sql.query(read.sql, read.args).use { it.count }
            assertTrue(count in 0..requested)
            remaining -= count
            candidates += count
        }
        assertEquals(accountCount, starts)
        val bound = accountCount * 31
        assertTrue(candidates <= bound)
        Log.i(
            "HistoryEvidence",
            "$name ns=$elapsed queries=" + reads.size + " candidates=$candidates/$bound rows=" + page.transactions.size,
        )
    }
}
