package io.github.harunnorhan.vaultroid.core.financialui

import io.github.harunnorhan.vaultroid.core.domain.banking.Money
import java.math.RoundingMode
import java.text.NumberFormat
import java.time.DateTimeException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.DecimalStyle
import java.time.format.FormatStyle
import java.time.temporal.ChronoField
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

fun formatBookingTime(instant: Instant, locale: Locale, zone: ZoneId): String =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        .withLocale(locale).formatBooking(instant, zone)

internal fun formatHistoryTime(instant: Instant, locale: Locale, zone: ZoneId): String =
    DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale).formatBooking(instant, zone)

/** Retain the supplied precision and distinguish identical local times on a daylight-saving overlap. */
fun formatBookingDetails(instant: Instant, locale: Locale, zone: ZoneId): String =
    DateTimeFormatterBuilder()
        .appendLocalized(FormatStyle.MEDIUM, null)
        .appendLiteral("  ")
        .appendPattern("HH:mm:ss")
        .appendFraction(ChronoField.NANO_OF_SECOND, 0, 9, true)
        .appendLiteral(" UTC")
        .appendOffset("+HH:MM:ss", "")
        .toFormatter(locale).withDecimalStyle(DecimalStyle.of(locale))
        .formatBooking(instant, zone)

private fun DateTimeFormatter.formatBooking(instant: Instant, zone: ZoneId) = try {
    withZone(zone).format(instant)
} catch (_: DateTimeException) {
    // Instants at the extremes of the repository's range have no local calendar representation.
    instant.toString()
}
