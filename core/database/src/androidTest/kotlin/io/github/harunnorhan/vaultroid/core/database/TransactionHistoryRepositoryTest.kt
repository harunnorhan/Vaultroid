package io.github.harunnorhan.vaultroid.core.database

import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.harunnorhan.vaultroid.core.database.dao.HISTORY_ACCOUNT_BATCH
import io.github.harunnorhan.vaultroid.core.database.entity.AccountEntity
import io.github.harunnorhan.vaultroid.core.database.entity.TransactionEntity
import io.github.harunnorhan.vaultroid.core.database.mapper.encodeIdentity
import io.github.harunnorhan.vaultroid.core.database.mapper.encodeTransactionId
import io.github.harunnorhan.vaultroid.core.database.mapper.toDomain
import io.github.harunnorhan.vaultroid.core.database.repository.RoomTransactionRepository
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountId
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Failure
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Success
import io.github.harunnorhan.vaultroid.core.domain.banking.Transaction
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionCategory
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionDirection
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionHistoryCursor
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionHistoryPage
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionHistoryQuery
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionHistoryScope.Pinned
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionRepository
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionStatus
import io.github.harunnorhan.vaultroid.core.domain.banking.transactionHistoryOrder
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.produceIn
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith

internal const val HISTORY_OWNER = "~synthetic\u0000"

internal fun historyAccount(bank: String, account: String) = AccountEntity(
    "demo", encodeIdentity(HISTORY_OWNER), encodeIdentity(bank), encodeIdentity(account),
    "Fixture", "TRY", 100L, null, 0L, 1L,
)

internal fun AccountEntity.entry(id: String, seconds: Long? = 1L, nanos: Long = 0) = TransactionEntity(
    provider, ownerId, bankId, accountId, encodeTransactionId(id), -1L, currency, "Purchase",
    if (seconds == null) "Pending" else "Booked",
    "Fixture", null, seconds, seconds?.let { nanos },
)

internal fun VaultroidDatabase.testHistory(
    current: () -> Boolean = { true },
): TransactionRepository {
    val grant = object : BankingSessionAccess.Grant {
        override val provider = DemoBankingStore.PROVIDER
        override val ownerId = HISTORY_OWNER
        override suspend fun isCurrent() = current()
        override suspend fun awaitInvalidation(): Unit = awaitCancellation()
    }
    return RoomTransactionRepository(BankingReadGuard({ grant }) {}, this::transactions)
}

internal fun BankingResult<TransactionHistoryPage>.page(): TransactionHistoryPage =
    (this as? Success)?.value ?: error("Expected an authorized page")

@RunWith(AndroidJUnit4::class)
class TransactionHistoryRepositoryTest {
    private val db = Room.inMemoryDatabaseBuilder(
        InstrumentationRegistry.getInstrumentation().targetContext, VaultroidDatabase::class.java,
    ).build()
    private val history = db.testHistory()
    private val all = TransactionHistoryQuery()
    private val account = historyAccount("one", "shared")
    private val pinned = TransactionHistoryQuery(Pinned(account.toDomain().id))

    @After
    fun close() = db.close()

    @Test
    fun boundedWalkRetainsEveryIdentityAcrossDatedAndUndatedTies() = runBlocking {
        val accounts = listOf(
            account, historyAccount("one", "two"), historyAccount("~", "shared"),
            historyAccount("\u0000", "a"), historyAccount("\uD800", "a"), historyAccount("\uE000", "a"),
        )
        db.accounts().insertAll(accounts)
        val entries = accounts.flatMap { row ->
            listOf(
                row.entry("z", 5, 2), row.entry("a", 5, 1), row.entry("\uD800\uDC00", 5, 1),
                row.entry("\uE000", 5, 1), row.entry("a\u0000", 5, 1), row.entry("\uFEFF", -10),
                row.entry("\uDC00", null), row.entry("a ", null), row.entry("\u0000", null),
            )
        }
        db.transactions().insertAll(entries.reversed())
        val expected = entries.map { it.toDomain() }.sortedWith(transactionHistoryOrder)
        for (limit in listOf(1, 3, 30, 50)) assertWalk(all, expected, limit)
        val scoped = expected.filter { it.id.accountId == account.toDomain().id }
        assertWalk(pinned, scoped, 3)
        assertEquals(scoped.take(3), (history.getHistoryPage(pinned, pageSize = 3)).page().transactions)
    }

    @Test
    fun membershipBatchesExcludeOtherProvidersAndOwnersAndDistinguishMissingFromEmpty() = runBlocking {
        val foreign = historyAccount("outside", "shared").copy(ownerId = "other")
        val otherProvider = account.copy(provider = "elsewhere")
        val accounts = List(HISTORY_ACCOUNT_BATCH + 3) { historyAccount("one", "member-$it") } + account
        db.accounts().insertAll(accounts + foreign + otherProvider)
        db.transactions().insertAll(listOf(otherProvider.entry("shared"), foreign.entry("shared")))
        assertEquals(Failure.NotFound, history.getHistoryPage(TransactionHistoryQuery(Pinned(foreign.toDomain().id))))
        assertEquals(Failure.NotFound, history.getHistoryPage(TransactionHistoryQuery(accountId = AccountId("one", "absent"))))
        val empty = history.getHistoryPage(pinned).page()
        assertTrue(empty.transactions.isEmpty())
        assertEquals(listOf(account.toDomain()), empty.accounts)
        assertNull(empty.next)
        val entries = accounts.map { it.entry("shared") }
        db.transactions().insertAll(entries)
        assertWalk(all, entries.map { it.toDomain() }.sortedWith(transactionHistoryOrder), 30)
        val narrowed = history.getHistoryPage(TransactionHistoryQuery(accountId = account.toDomain().id)).page()
        assertEquals(accounts.map { it.toDomain() }.toSet(), narrowed.accounts.toSet())
        assertEquals(listOf(account.entry("shared").toDomain()), narrowed.transactions)
    }

    @Test
    fun literalMerchantAndLocalizedCategorySearchPrecedeLimitsAndCombineWithFilters() = runBlocking {
        db.accounts().insertAll(listOf(account))
        val newer = List(60) { account.entry("recent-$it", 12) }
        val merchant = "É  Market %_\\'"
        val match = account.entry("match", 10).copy(merchant = merchant, amountMinor = Long.MIN_VALUE)
        val final = account.entry("final", 10, 999_999_999).copy(merchant = merchant)
        val transfer = account.entry("transfer", 10, 5).copy(category = "Transfer", merchant = null, amountMinor = 2)
        val neutral = account.entry("neutral", 10, 5).copy(amountMinor = 0)
        val other = account.entry("other", null).copy(category = "Future", status = "New", merchant = null)
        val pending = account.entry("pending", null).copy(merchant = merchant)
        val start = account.entry("start", 9, 999_999_999).copy(merchant = merchant)
        val end = account.entry("end", 11).copy(merchant = merchant)
        val literal = account.entry("literal", 8).copy(merchant = "Shop [abc] * ? []")
        db.transactions().insertAll(newer + listOf(match, final, transfer, neutral, other, pending, start, end, literal))
        val combined = TransactionHistoryQuery(
            accountId = account.toDomain().id, direction = TransactionDirection.Outgoing,
            category = TransactionCategory.Purchase, status = TransactionStatus.Booked,
            fromInclusive = Instant.ofEpochSecond(10), untilExclusive = Instant.ofEpochSecond(11),
            search = "  É  mARkeT %_\\' ",
        )
        assertWalk(combined, listOf(final.toDomain(), match.toDomain()), 1)
        assertWalk(TransactionHistoryQuery(search = "%_\\'"), listOf(end, final, match, start, pending).map { it.toDomain() }, 2)
        for (text in listOf("*", "?", "[", "]", "[AbC] * ? []")) {
            assertWalk(TransactionHistoryQuery(search = text), listOf(literal.toDomain()), 1)
        }
        for ((index, text) in listOf("é  market", "É market", "E\u0301", "match", "' OR 1=1 --", "[a]").withIndex()) {
            val page = history.getHistoryPage(TransactionHistoryQuery(search = text), pageSize = 1).page()
            assertTrue("Negative search case $index", page.transactions.isEmpty())
            assertNull(page.next)
        }
        assertWalk(
            TransactionHistoryQuery(search = "category label", matchingCategories = setOf(TransactionCategory.Transfer)),
            listOf(transfer.toDomain()), 1,
        )
        assertWalk(
            TransactionHistoryQuery(category = TransactionCategory.Unknown, status = TransactionStatus.Unknown),
            listOf(other.toDomain()), 1,
        )
        assertWalk(TransactionHistoryQuery(direction = TransactionDirection.Incoming), listOf(transfer.toDomain()), 1)
        assertWalk(TransactionHistoryQuery(status = TransactionStatus.Pending), listOf(pending.toDomain()), 1)
        val withZero = TransactionHistoryQuery(fromInclusive = Instant.ofEpochSecond(10), untilExclusive = Instant.ofEpochSecond(11))
        assertWalk(withZero, listOf(final, neutral, transfer, match).map { it.toDomain() }, 2)
    }

    @Test
    fun invalidationRestartsFromTheHeadAndRevokesDeletedSelections() = runBlocking {
        withTimeout(15_000) {
            db.accounts().insertAll(listOf(account))
            val first = account.entry("one")
            val latest = account.entry("latest", 10)
            db.transactions().insertAll(listOf(first, account.entry("two")))
            val signals = history.observeHistoryChanges().produceIn(this)
            try {
                assertEquals(Success(Unit), signals.receive())
                assertEquals(listOf(first.toDomain()), history.getHistoryPage(all, pageSize = 1).page().transactions)
                db.transactions().insertAll(listOf(latest))
                assertEquals(Success(Unit), signals.receive())
                assertEquals(listOf(latest.toDomain()), history.getHistoryPage(all, pageSize = 1).page().transactions)
                db.withTransaction { db.openHelper.writableDatabase.execSQL("DELETE FROM transactions WHERE bookedSeconds = 10") }
                assertEquals(Success(Unit), signals.receive())
                assertEquals(Failure.NotFound, history.getTransaction(latest.toDomain().id))
                assertEquals(listOf(first.toDomain()), history.getHistoryPage(all, pageSize = 1).page().transactions)
                db.accounts().deletePartition(account.provider, account.ownerId)
                assertEquals(Success(Unit), signals.receive())
                assertEquals(Failure.NotFound, history.getHistoryPage(pinned))
                assertEquals(Failure.NotFound, history.getTransaction(first.toDomain().id))
                assertTrue(history.getHistoryPage(all).page().accounts.isEmpty())
            } finally {
                signals.cancel()
            }
        }
    }

    @Test
    fun committedTransferInvalidatesExistingPagesAndKeepsPinnedFilters() = ledgerTest {
        val transactions = ledgerTransactions()
        val outgoing = TransactionHistoryQuery(
            Pinned(from), direction = TransactionDirection.Outgoing,
            category = TransactionCategory.Transfer, status = TransactionStatus.Booked,
        )
        val transfer = command()
        coroutineScope {
            val signals = transactions.observeHistoryChanges().produceIn(this)
            try {
                assertEquals(Success(Unit), signals.receive())
                val prior = transactions.getHistoryPage(all, pageSize = 1).page()
                assertTrue(prior.next != null)
                assertTrue(transactions.getHistoryPage(outgoing).page().transactions.isEmpty())
                execute(transfer)
                assertEquals(Success(Unit), signals.receive())
                val refreshed = transactions.getHistoryPage(outgoing).page()
                assertEquals(listOf(from), refreshed.accounts.map { it.id })
                assertEquals(transfer.debitId, refreshed.transactions.single().id)
                assertEquals(-transfer.amount, refreshed.transactions.single().amount)
                val incoming = transactions.getHistoryPage(TransactionHistoryQuery(Pinned(to))).page()
                assertEquals(transfer.amount, incoming.transactions.single { it.id == transfer.creditId }.amount)
                val head = transactions.getHistoryPage(all).page()
                assertEquals(11, head.transactions.size)
                assertEquals(head.transactions.sortedWith(transactionHistoryOrder), head.transactions)
            } finally {
                signals.cancel()
            }
        }
    }

    @Test
    fun revocationBetweenScopedReadsCancelsTheEntireSnapshot() = runBlocking {
        db.accounts().insertAll(listOf(account, historyAccount("other", "shared")))
        db.transactions().insertAll(listOf(account.entry("entry")))
        var checks = 0
        val revoked = db.testHistory { ++checks < 7 }
        try {
            revoked.getHistoryPage(all)
            fail("Invalidated page was returned")
        } catch (_: CancellationException) {
            assertTrue(checks >= 7)
        }
    }

    private suspend fun assertWalk(query: TransactionHistoryQuery, expected: List<Transaction>, size: Int) {
        var cursor: TransactionHistoryCursor? = null
        var offset = 0
        do {
            val page = history.getHistoryPage(query, cursor, size).page()
            if (cursor != null) assertTrue(page.accounts.isEmpty())
            assertEquals(expected.drop(offset).take(size), page.transactions)
            offset += page.transactions.size
            cursor = page.next
            assertEquals(offset < expected.size, cursor != null)
            if (cursor != null) {
                val last = expected[offset - 1]
                assertEquals(TransactionHistoryCursor(query, last.bookedAt, last.id), cursor)
            }
        } while (cursor != null)
        assertEquals(expected.size, offset)
    }
}
