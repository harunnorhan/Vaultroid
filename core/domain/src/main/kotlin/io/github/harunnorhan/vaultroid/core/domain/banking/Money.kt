package io.github.harunnorhan.vaultroid.core.domain.banking

import java.math.BigDecimal

/**
 * A signed amount in the smallest unit of [currency]. Arithmetic throws [ArithmeticException]
 * on overflow. Binary arithmetic and ordering require matching currencies.
 */
data class Money(
    val minorUnits: Long,
    val currency: CurrencyCode,
) {
    fun toDecimal(): BigDecimal = BigDecimal.valueOf(minorUnits, currency.exponent)

    operator fun plus(other: Money): Money {
        requireSameCurrency(other)
        return Money(Math.addExact(minorUnits, other.minorUnits), currency)
    }

    operator fun minus(other: Money): Money {
        requireSameCurrency(other)
        return Money(Math.subtractExact(minorUnits, other.minorUnits), currency)
    }

    operator fun unaryMinus(): Money = Money(Math.negateExact(minorUnits), currency)

    operator fun compareTo(other: Money): Int {
        requireSameCurrency(other)
        return minorUnits.compareTo(other.minorUnits)
    }

    private fun requireSameCurrency(other: Money) {
        require(currency == other.currency) { "Currencies must match" }
    }

    override fun toString(): String = "Money(redacted)"

    companion object {
        /**
         * Allows redundant trailing zeros. Throws [ArithmeticException] for fractional minor
         * units or values outside the signed Long range. No rounding is performed.
         */
        fun fromDecimal(amount: BigDecimal, currency: CurrencyCode): Money =
            Money(amount.scaleByPowerOfTen(currency.exponent).longValueExact(), currency)

        fun zero(currency: CurrencyCode): Money = Money(0L, currency)
    }
}
