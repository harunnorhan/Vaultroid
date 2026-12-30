package io.github.harunnorhan.vaultroid.core.database

import io.github.harunnorhan.vaultroid.core.database.mapper.fingerprint
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountId
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode.TRY
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode.USD
import io.github.harunnorhan.vaultroid.core.domain.banking.Money
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferCommand
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferOperationId
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TransferFingerprintTest {
    private val command = TransferCommand(
        TransferOperationId.random(), AccountId("bank", "one\uD800"), AccountId("bank", "two"), Money(25_000, TRY),
    )

    @Test
    fun v1BindsExactUtf16CodeUnitsAndUsesTheOperationIdOnlyAsLookupKey() {
        val digest = command.fingerprint("demo", "owner\u0000")
        val expected = "0189a9465d35dfe67c267001543873c753234ddb5333461f209d71e7043d163524"
        assertTrue(digest.contentEquals(expected.chunked(2).map { it.toInt(16).toByte() }.toByteArray()))
        val next = command.copy(operationId = TransferOperationId.random())
        assertTrue(digest.contentEquals(next.fingerprint("demo", "owner\u0000")))
    }

    @Test
    fun changingScopeEitherCompositeIdentityAmountOrCurrencyChangesTheRequest() {
        val digest = command.fingerprint("demo", "owner")
        assertFalse(digest.contentEquals(command.fingerprint("dem", "oowner")))
        assertFalse(digest.contentEquals(command.fingerprint("demo", "owner ")))
        for (other in listOf(
            command.copy(source = AccountId("banko", "ne\uD800")),
            command.copy(source = AccountId("bank", "one\uD801")),
            command.copy(destination = AccountId("other", "two")),
            command.copy(destination = AccountId("bank", "Two")),
            command.copy(amount = Money(25_000, USD)),
            command.copy(amount = Money(Long.MAX_VALUE, TRY)),
        )) assertFalse(digest.contentEquals(other.fingerprint("demo", "owner")))
    }
}
