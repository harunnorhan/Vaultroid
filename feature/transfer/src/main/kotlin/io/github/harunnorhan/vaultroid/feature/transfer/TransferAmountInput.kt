package io.github.harunnorhan.vaultroid.feature.transfer

import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode
import io.github.harunnorhan.vaultroid.core.domain.banking.Money
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferFailure
import java.math.BigDecimal
import java.text.DecimalFormatSymbols
import java.util.Locale

/** Normalized ASCII spelling survives locale changes, including an unfinished fraction. */
internal class TransferAmountInput private constructor(
    val digits: String,
    val error: TransferFailure?,
) {
    constructor() : this("", null)

    fun append(key: Char, locale: Locale, currency: CurrencyCode): TransferAmountInput {
        // Never reinterpret "-25" or "1,234" as an actionable suffix after rejecting a key.
        if (error != null) return this
        val symbols = DecimalFormatSymbols.getInstance(locale)
        val localDigit = key - symbols.zeroDigit
        val normalized = when {
            key in '0'..'9' -> key
            localDigit in 0..9 -> '0' + localDigit
            key != symbols.decimalSeparator || '.' in digits -> return reject(TransferFailure.InvalidAmount)
            currency.exponent == 0 -> return reject(TransferFailure.UnsupportedPrecision)
            else -> '.'
        }
        val next = if (normalized == '.' && digits.isEmpty()) "0." else digits + normalized
        if (next.substringBefore('.').length > MAX_INTEGRAL) return reject(TransferFailure.ArithmeticOverflow)
        if (next.substringAfter('.', "").length > currency.exponent) return reject(TransferFailure.UnsupportedPrecision)
        return TransferAmountInput(next, null)
    }

    fun delete() = TransferAmountInput(if (error != null) digits else digits.dropLast(1), null)

    // A rejected keystroke cannot leave a previous amount actionable.
    private fun reject(reason: TransferFailure) = TransferAmountInput(digits, reason)

    fun amount(currency: CurrencyCode): Money? {
        if (error != null || digits.isEmpty() || digits.endsWith('.')) return null
        if (digits.substringAfter('.', "").length > currency.exponent) return null
        return try {
            Money.fromDecimal(BigDecimal(digits), currency)
        } catch (_: ArithmeticException) {
            null
        }
    }

    companion object {
        private const val MAX_INTEGRAL = 19

        fun localize(digits: String, locale: Locale): String {
            val symbols = DecimalFormatSymbols.getInstance(locale)
            return buildString {
                digits.forEach { append(if (it == '.') symbols.decimalSeparator else symbols.zeroDigit + (it - '0')) }
            }
        }
    }
}
