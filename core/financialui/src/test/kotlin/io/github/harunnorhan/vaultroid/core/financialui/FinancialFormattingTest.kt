package io.github.harunnorhan.vaultroid.core.financialui

import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode
import io.github.harunnorhan.vaultroid.core.domain.banking.Money
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FinancialFormattingTest {
    private val turkish = Locale.forLanguageTag("tr-TR")

    @Test
    fun exponentComesFromDomainWhileSeparatorsFollowLocale() {
        assertEquals("10,500", formatMoney(Money(10_500, CurrencyCode.JPY), Locale.US))
        assertEquals("10,500.00", formatMoney(Money(1_050_000, CurrencyCode.TRY), Locale.US))
        assertEquals("10.500,00", formatMoney(Money(1_050_000, CurrencyCode.TRY), turkish))
        assertEquals("0,01", formatMoney(Money(1, CurrencyCode.EUR), turkish))
        assertEquals("0.001", formatMoney(Money(1, CurrencyCode.KWD), Locale.US))
        assertEquals("2.000", formatMoney(Money(2_000, CurrencyCode.KWD), Locale.US))
    }

    @Test
    fun signedAmountsRemainExactAcrossTheWholeMinorUnitRange() {
        fun formatted(value: Long) = formatMoney(Money(value, CurrencyCode.USD), Locale.US, signed = true)
        assertEquals("+92,233,720,368,547,758.07", formatted(Long.MAX_VALUE))
        assertEquals("-92,233,720,368,547,758.08", formatted(Long.MIN_VALUE))
        assertEquals("0.00", formatted(0))
        assertEquals("+0.01", formatted(1))
        assertEquals("-0.01", formatted(-1))
    }

    @Test
    fun bookingTimeUsesTheRequestedLocaleAndZoneWithDayRollover() {
        val time = Instant.parse("2026-11-30T22:45:00.123456789Z")
        val istanbul = ZoneId.of("Europe/Istanbul")
        val inUtc = formatBookingTime(time, Locale.US, ZoneOffset.UTC)
        val local = formatBookingTime(time, Locale.US, istanbul)
        val translated = formatBookingTime(time, turkish, istanbul)
        assertTrue(inUtc.contains("Nov 30") && inUtc.contains("10:45"))
        assertTrue(local.contains("Dec 1") && local.contains("1:45"))
        assertNotEquals(local, translated)
        assertTrue(translated.contains("01:45"))
        assertEquals(Instant.MAX.toString(), formatBookingTime(Instant.MAX, Locale.US, istanbul))
    }

    @Test
    fun detailPrecisionAndOffsetDistinguishBothSidesOfAnOverlap() {
        val zone = ZoneId.of("America/New_York")
        val first = Instant.parse("2026-11-01T05:30:01.000000001Z")
        val second = first.plusSeconds(3600)
        assertEquals(formatHistoryTime(first, Locale.US, zone), formatHistoryTime(second, Locale.US, zone))
        assertTrue(formatBookingDetails(first, Locale.US, zone).endsWith("01:30:01.000000001 UTC-04:00"))
        assertTrue(formatBookingDetails(second, Locale.US, zone).endsWith("01:30:01.000000001 UTC-05:00"))
        assertTrue(formatBookingDetails(first, turkish, zone).contains("01:30:01,000000001"))
        assertTrue(formatBookingDetails(Instant.EPOCH, Locale.US, ZoneOffset.UTC).endsWith("00:00:00 UTC"))
        assertEquals(Instant.MIN.toString(), formatBookingDetails(Instant.MIN, Locale.US, zone))
        assertEquals(Instant.MAX.toString(), formatHistoryTime(Instant.MAX, Locale.US, zone))
    }
}
