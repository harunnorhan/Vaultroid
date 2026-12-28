package io.github.harunnorhan.vaultroid.navigation

import io.github.harunnorhan.vaultroid.core.domain.banking.AccountId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountRoutesTest {
    @Test
    fun everyCodeUnitRoundTripsWithoutChangingScope() {
        val values = listOf("null", " a/b?%#&+=", "\u0000", "\uFEFFabc", "\uD800", "\uDFFF", "🪙")
        for (value in values) {
            val id = AccountId(value, "bank/$value")
            val route = AccountDetails(id)
            assertEquals(id, route.accountId())
            assertNotEquals(route, AccountDetails(id.copy(bankId = "other")))
            for (part in listOf(route.bank, route.account)) {
                assertTrue(part.matches(Regex("_[a-zA-Z0-9_-]+")))
                assertFalse(route.toString().contains(part))
            }
        }
    }

    @Test
    fun malformedBlankAndAliasArgumentsFailClosed() {
        val valid = AccountDetails(AccountId("a", "b"))
        // Space, one raw byte, padding, and alternate last bits for encoded 'a'.
        for (part in listOf("", "null", "__!", "_", "_ACA", "_AQ", "_AGE=", "_AGF", "AGE")) {
            assertNull(valid.copy(bank = part).accountId())
            assertNull(valid.copy(account = part).accountId())
        }
    }
}
