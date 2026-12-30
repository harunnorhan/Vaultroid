package io.github.harunnorhan.vaultroid.navigation

import io.github.harunnorhan.vaultroid.core.domain.banking.AccountId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class TransferRoutesTest {
    @Test
    fun sourceIsCanonicalAndMustEqualTheAccountThatOpenedTransfer() {
        val source = AccountId("synthetic /?#", "\uD800\u0000%")
        val route = TransferFromAccount(source)
        assertEquals(source, route.source(source))
        assertNull(route.source(null))
        assertNull(route.source(source.copy(bankId = "another")))
        assertNull(route.copy(bank = "_AGF").source(source))
        assertNull(route.copy(account = route.account + "=").source(source))
        assertFalse(route.toString().contains(route.account))
    }

    @Test
    fun operationDestinationsCarryOnlyCanonicalOpaqueIdentifiers() {
        val id = "07fc490a-32a8-43f2-b705-3db91adc932f"
        assertEquals(id, decodeOperation(id)?.value)
        for (invalid in listOf(null, "", id.uppercase(), id + " ", id.replace("-43", "-13"), id.replace("-b7", "-07"))) {
            assertNull(decodeOperation(invalid))
        }
        for (route in listOf(TransferRecovery(id), TransferResult(id), TransferReceipt(id))) {
            assertFalse(route.toString().contains(id))
        }
    }
}
