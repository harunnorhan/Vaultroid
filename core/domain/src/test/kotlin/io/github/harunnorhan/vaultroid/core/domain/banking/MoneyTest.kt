package io.github.harunnorhan.vaultroid.core.domain.banking

import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode.EUR
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode.JPY
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode.KWD
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode.USD
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class MoneyTest {
    private val min = Money(Long.MIN_VALUE, EUR)
    private val max = Money(Long.MAX_VALUE, EUR)
    private val one = Money(1, EUR)
    private val minusOne = Money(-1, EUR)
    private val zero = Money.zero(EUR)

    @Test
    fun convertsSignedAmountsAtTheCurrencyScaleWithoutRounding() {
        val cases = mapOf(
            Money(123, JPY) to "123",
            Money(-123, EUR) to "-1.23",
            Money.zero(USD) to "0.00",
            Money(123, KWD) to "0.123",
        )
        cases.forEach { (money, decimal) ->
            assertEquals(BigDecimal(decimal), money.toDecimal())
            assertEquals(money, Money.fromDecimal(BigDecimal(decimal), money.currency))
        }
    }

    @Test
    fun acceptsRedundantZerosButRejectsFractionalMinorUnits() {
        assertEquals(Money(123, EUR), Money.fromDecimal(BigDecimal("1.230"), EUR))
        assertEquals(Money(1, JPY), Money.fromDecimal(BigDecimal("1.00"), JPY))
        mapOf(JPY to "0.1", EUR to "-1.231", KWD to "0.0001").forEach { (currency, decimal) ->
            assertThrows(ArithmeticException::class.java) { Money.fromDecimal(BigDecimal(decimal), currency) }
        }
    }

    @Test
    fun bothLongBoundariesRoundTripInEverySupportedCurrency() {
        CurrencyCode.entries.forEach { currency ->
            listOf(Long.MIN_VALUE, Long.MAX_VALUE).forEach { units ->
                val money = Money(units, currency)
                assertEquals(money, Money.fromDecimal(money.toDecimal(), currency))
            }
        }
    }

    @Test
    fun rejectsDecimalsOneMinorUnitOutsideEitherLongBoundary() {
        listOf("-92233720368547758.09", "92233720368547758.08").forEach { decimal ->
            assertThrows(ArithmeticException::class.java) { Money.fromDecimal(BigDecimal(decimal), EUR) }
        }
    }

    @Test
    fun signedArithmeticIsExactEvenWhenSubtractingTheMinimumValue() {
        assertEquals(minusOne, -one)
        assertEquals(zero, one + minusOne)
        assertEquals(zero, -zero)
        assertEquals(minusOne, min + max)
        assertEquals(min, -max + minusOne)
        assertEquals(zero, min - min)
        assertEquals(max, minusOne - min)
        assertEquals(min, -max - one)
    }

    @Test
    fun rejectsOverflowAndUnderflowInsteadOfWrapping() {
        assertThrows(ArithmeticException::class.java) { max + one }
        assertThrows(ArithmeticException::class.java) { min + minusOne }
        assertThrows(ArithmeticException::class.java) { max - minusOne }
        assertThrows(ArithmeticException::class.java) { min - one }
        assertThrows(ArithmeticException::class.java) { -min }
    }

    @Test
    fun comparesSameCurrencyValuesWithoutOverflow() {
        assertTrue(min < max)
        assertTrue(max > min)
        assertEquals(0, one.compareTo(Money(1, EUR)))
    }

    @Test
    fun distinctCurrenciesAreUnequalAndCannotBeCombinedOrOrdered() {
        val usd = Money(1, USD)
        assertNotEquals(one, usd)
        assertThrows(IllegalArgumentException::class.java) { one + usd }
        assertThrows(IllegalArgumentException::class.java) { one - usd }
        assertThrows(IllegalArgumentException::class.java) { one.compareTo(usd) }
    }

    @Test
    fun diagnosticsOmitAmounts() {
        val money = Money(842731, EUR)
        val mismatch = assertThrows(IllegalArgumentException::class.java) { money + Money.zero(USD) }
        val precision = assertThrows(ArithmeticException::class.java) {
            Money.fromDecimal(BigDecimal("8427.311"), EUR)
        }
        listOf(money.toString(), mismatch.message.orEmpty(), precision.message.orEmpty()).forEach { text ->
            assertFalse(text.contains("842731"))
            assertFalse(text.contains("8427.31"))
        }
    }
}
