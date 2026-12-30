package io.github.harunnorhan.vaultroid.navigation

import io.github.harunnorhan.vaultroid.core.domain.banking.AccountId
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TransactionRoutesTest {
    @Test
    fun historyAndDetailsShareTheCanonicalCompositeAccountEncoding() {
        for (value in listOf("null", " +/a?%#&=", "\u0000", "\uFEFFa", "\uD800", "\uDFFF", "🪙", "~")) {
            val id = TransactionId(AccountId("bank/$value", value), value)
            val history = AccountTransactionHistory(id.accountId)
            val details = TransactionDetails(id)
            assertEquals(id.accountId, history.accountId())
            assertEquals(id, details.transactionId())
            assertEquals(AccountDetails(id.accountId).bank, history.bank)
            assertEquals(history.bank, details.bank)
            assertEquals(history.account, details.account)
            assertNotEquals(details, TransactionDetails(TransactionId(AccountId("other", value), value)))
            for (part in listOf(details.bank, details.account, details.transaction)) {
                assertTrue(part.matches(Regex("_[a-zA-Z0-9_-]+")))
                assertFalse(details.toString().contains(part))
                assertFalse(history.toString().contains(part))
            }
        }
    }

    @Test
    fun malformedBlankPaddedAndNonCanonicalComponentsFailClosed() {
        val history = AccountTransactionHistory(AccountId("a", "b"))
        val details = TransactionDetails(TransactionId(AccountId("a", "b"), "c"))
        for (part in listOf("", "null", "__!", "_", "_ACA", "_AQ", "_AGE=", "_AGF", "AGE")) {
            assertNull(history.copy(bank = part).accountId())
            assertNull(history.copy(account = part).accountId())
            assertNull(details.copy(bank = part).transactionId())
            assertNull(details.copy(account = part).transactionId())
            assertNull(details.copy(transaction = part).transactionId())
        }
    }
}
