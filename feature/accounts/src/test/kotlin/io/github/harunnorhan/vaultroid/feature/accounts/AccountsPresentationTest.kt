package io.github.harunnorhan.vaultroid.feature.accounts

import io.github.harunnorhan.vaultroid.core.domain.banking.AccountId
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode.JPY
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode.TRY
import io.github.harunnorhan.vaultroid.core.domain.banking.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountsPresentationTest {
    @Test
    fun ordersByCompositeIdentityAndKeepsBookedTotalsSeparateEvenWithMatchingLabels() {
        val foreign = savings.copy(
            id = AccountId("bank-A", "shared "), label = daily.label, currency = JPY, bookedBalance = Money(-30, JPY),
        )
        val accounts = listOf(savings, foreign, daily)
        val keys = mapOf(daily.id to 4L, savings.id to 2L, foreign.id to 9L)
        val list = accountList(accounts, JPY, keys::getValue)
        assertEquals(listOf(4L, 9L, 2L), list.accounts.map { it.key })
        assertEquals(listOf(Money(198, TRY), Money(-30, JPY)), list.totals.map { it.amount })
        assertEquals(JPY, list.emphasized)
        assertNull(list.accounts.last().available)
        assertEquals(list, accountList(accounts.reversed(), JPY, keys::getValue))
        assertNull(accountList(listOf(daily), JPY, keys::getValue).emphasized)
    }

    @Test
    fun previewAcceptsOnlyUniqueBoundedRowsFromTheRequestedBankAndAccount() {
        val rows = (5 downTo 1).map { item(daily, it) }
        assertTrue(rows.isValidPreview(daily.id))
        assertFalse((rows + item(daily, 6)).isValidPreview(daily.id))
        assertFalse(rows.take(1).plus(rows.first()).isValidPreview(daily.id))
        assertFalse(listOf(item(savings)).isValidPreview(daily.id))
    }
}
