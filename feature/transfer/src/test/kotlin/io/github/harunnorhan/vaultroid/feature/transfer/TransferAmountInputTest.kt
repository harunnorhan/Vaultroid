package io.github.harunnorhan.vaultroid.feature.transfer

import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode.JPY
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode.KWD
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode.TRY
import io.github.harunnorhan.vaultroid.core.domain.banking.Money
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferFailure
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TransferAmountInputTest {
    private val tr = Locale.forLanguageTag("tr-TR")

    private fun type(input: String, currency: CurrencyCode = TRY, locale: Locale = Locale.US) =
        input.fold(TransferAmountInput()) { editor, key -> editor.append(key, locale, currency) }

    @Test
    fun localeDecimalsAndDigitsKeepTheirValueAcrossLocaleSwitches() {
        val value = type("123,45", locale = tr)
        assertEquals(Money(12_345, TRY), value.amount(TRY))
        assertEquals("123.45", TransferAmountInput.localize(value.digits, Locale.US))
        val arabic = Locale.forLanguageTag("ar-EG-u-nu-arab")
        val local = TransferAmountInput.localize("123.45", arabic)
        assertEquals("١٢٣٫٤٥", local)
        assertEquals(Money(12_345, TRY), type(local, locale = arabic).amount(TRY))
        assertEquals(Money(12_300, TRY), type("123", locale = arabic).amount(TRY))
        assertNull(type("١").amount(TRY))
    }

    @Test
    fun unfinishedFractionIsEditableAndNeverActionable() {
        assertNull(type("").amount(TRY))
        val pending = type(".")
        assertEquals("0.", pending.digits)
        assertNull(pending.amount(TRY))
        assertEquals(Money(50, TRY), pending.append('5', Locale.US, TRY).amount(TRY))
        assertEquals(Money.zero(TRY), pending.delete().amount(TRY))
    }

    @Test
    fun malformedKeysInvalidatePriorAmount() {
        for (key in listOf(',', '+', '-', ' ', 'e', '_', '$', '\n')) {
            assertNull(type("12$key").amount(TRY))
            assertNull(type("12${key}34").amount(TRY))
            assertNull(type("${key}34").amount(TRY))
        }
        assertNull(type("1.2.").amount(TRY))
        assertNull(type("1.", locale = tr).amount(TRY))
        val excess = type("1.000")
        assertEquals(TransferFailure.UnsupportedPrecision, excess.error)
        assertNull(excess.amount(TRY))
        assertEquals(Money(100, TRY), excess.delete().amount(TRY))
    }

    @Test
    fun exponentsAndLongLimitsAreExact() {
        assertEquals(Money(1_234, KWD), type("1.234", KWD).amount(KWD))
        assertEquals(Money(123, JPY), type("123", JPY).amount(JPY))
        assertEquals(TransferFailure.UnsupportedPrecision, type("123.", JPY).error)
        assertEquals(Money(Long.MAX_VALUE, TRY), type("92233720368547758.07").amount(TRY))
        assertNull(type("92233720368547758.08").amount(TRY))
        assertEquals(Money(Long.MAX_VALUE, JPY), type(Long.MAX_VALUE.toString(), JPY).amount(JPY))
        assertEquals(TransferFailure.ArithmeticOverflow, type("0".repeat(20)).error)
    }
}
