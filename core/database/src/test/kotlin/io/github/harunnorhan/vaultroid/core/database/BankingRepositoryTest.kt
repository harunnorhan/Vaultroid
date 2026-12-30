package io.github.harunnorhan.vaultroid.core.database

import io.github.harunnorhan.vaultroid.core.database.repository.RoomAccountRepository
import io.github.harunnorhan.vaultroid.core.database.repository.RoomTransactionRepository
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountId
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Failure
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionHistoryCursor
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionHistoryQuery
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionId
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BankingRepositoryTest {
    private val account = AccountId("bank", "account")
    private val transaction = TransactionId(account, "entry")
    private var current: TestGrant? = null
    private var failure: Exception = IllegalStateException("Unexpected storage access")
    private val guard = BankingReadGuard({ current }) {}
    private val accounts = RoomAccountRepository(guard) { throw failure }
    private val transactions = RoomTransactionRepository(guard) { throw failure }

    @Test
    fun signedOutExpiredAndUnconfiguredRequestsNeverReachStorage() = runTest {
        assertAllReads(Failure.Unauthorized)
        current = TestGrant().apply { expired = true }
        assertAllReads(Failure.Unauthorized)
        current = TestGrant(ownerId = " ")
        assertAllReads(Failure.Unauthorized)
        current = TestGrant(provider = "sandbox")
        assertAllReads(Failure.NotConfigured)
    }

    @Test
    fun nonPositiveLimitsAreRejectedAtCallTime() {
        for (limit in listOf(Int.MIN_VALUE, -1, 0)) {
            assertThrows(IllegalArgumentException::class.java) { transactions.observeTransactions(account, limit) }
        }
    }

    @Test
    fun historyRequestsRejectOutOfBoundsSizesAndCrossQueryCursorsBeforeStorage() {
        val query = TransactionHistoryQuery()
        current = TestGrant()
        for (size in listOf(Int.MIN_VALUE, 0, 51, Int.MAX_VALUE)) {
            assertThrows(IllegalArgumentException::class.java) {
                runTest { transactions.getHistoryPage(query, pageSize = size) }
            }
        }
        val cursor = TransactionHistoryCursor(query, null, transaction)
        assertThrows(IllegalArgumentException::class.java) {
            runTest { transactions.getHistoryPage(TransactionHistoryQuery(accountId = account), cursor) }
        }
    }

    @Test
    fun changeSignalIsPinnedAtCreationEvenForSameOwnerReauthentication() = runTest {
        val original = TestGrant()
        current = original
        val flow = transactions.observeHistoryChanges()
        original.ended.complete(Unit)
        current = TestGrant()
        assertEquals(Failure.Unauthorized, flow.first())
    }

    @Test
    fun expectedStorageFailuresStayTyped() = runTest {
        current = TestGrant()
        failure = InvalidBankingData()
        assertAllReads(Failure.InvalidData)
        failure = IOException()
        assertAllReads(Failure.Unavailable)
    }

    @Test
    fun cancellationAndUnexpectedExceptionsEscapeUnchanged() = runTest {
        current = TestGrant()
        for (cause in listOf(CancellationException(), IllegalStateException(), IllegalArgumentException())) {
            failure = cause
            try {
                accounts.getAccount(account)
                error("Expected an exception")
            } catch (caught: Exception) {
                // Coroutine stack recovery may copy the exception and retain the original as its cause.
                assertEquals(cause::class, caught::class)
                assertTrue(generateSequence<Throwable>(caught) { it.cause }.any { it === cause })
            }
        }
    }

    private suspend fun assertAllReads(expected: Failure) {
        assertEquals(expected, accounts.observeAccounts().first())
        assertEquals(expected, accounts.getAccount(account))
        assertEquals(expected, transactions.observeTransactions(account, 2).first())
        assertEquals(expected, transactions.getTransaction(transaction))
        assertEquals(expected, transactions.observeHistoryChanges().first())
        assertEquals(expected, transactions.getHistoryPage(TransactionHistoryQuery()))
    }
}
