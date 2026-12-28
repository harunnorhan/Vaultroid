package io.github.harunnorhan.vaultroid.core.financialui

import io.github.harunnorhan.vaultroid.core.domain.banking.Money
import java.math.RoundingMode
import java.text.NumberFormat
import java.time.DateTimeException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** The UI supplies the adjacent ISO code. Keep the signed value intact, including Long.MIN_VALUE. */
fun formatMoney(money: Money, locale: Locale, signed: Boolean = false): String {
    val formatter = NumberFormat.getNumberInstance(locale).apply {
        minimumFractionDigits = money.currency.exponent
        maximumFractionDigits = money.currency.exponent
        roundingMode = RoundingMode.UNNECESSARY
    }
    val digits = formatter.format(money.toDecimal())
    return if (signed && money.minorUnits > 0L) "+$digits" else digits
}

fun formatBookingTime(instant: Instant, locale: Locale, zone: ZoneId): String = try {
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        .withLocale(locale)
        .withZone(zone)
        .format(instant)
} catch (_: DateTimeException) {
    // Instants at the extremes of the repository's range have no local calendar representation.
    instant.toString()
}
