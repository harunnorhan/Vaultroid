package io.github.harunnorhan.vaultroid.feature.transactions

import io.github.harunnorhan.vaultroid.core.domain.banking.AccountId
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionCategory
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionDirection
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TransactionFiltersTest {
    private val zone = ZoneId.of("America/New_York")
    private val today = LocalDate.of(2024, 3, 12)
    private fun query(filters: HistoryFilters, term: String = "") =
        filters.toQuery(all, null, term, mapOf(TransactionCategory.Purchase to "Café Market"), zone, today)

    @Test
    fun inclusivityRespectsDaylightSavingAndRejectsInvalidRanges() {
        for ((date, hours) in listOf("2024-03-10" to 23L, "2024-11-03" to 25L)) {
            val day = LocalDate.parse(date)
            val filters = HistoryFilters(preset = DatePreset.Custom, start = day, end = day)
            val bounds = checkNotNull(query(filters))
            assertEquals(hours, Duration.between(bounds.fromInclusive, bounds.untilExclusive).toHours())
            assertEquals(day.atStartOfDay(zone).toInstant(), bounds.fromInclusive)
            assertNull(query(filters.copy(end = null)))
            assertNull(query(filters.copy(end = day.minusDays(1))))
            assertNull(query(filters.copy(end = LocalDate.MAX)))
        }
    }

    @Test
    fun presetsCoverPreviousCalendarMonthAndTodayWithSixPrecedingDays() {
        val month = checkNotNull(query(HistoryFilters(preset = DatePreset.LastMonth)))
        assertEquals(LocalDate.of(2024, 2, 1), month.fromInclusive?.atZone(zone)?.toLocalDate())
        assertEquals(LocalDate.of(2024, 3, 1), month.untilExclusive?.atZone(zone)?.toLocalDate())
        val week = checkNotNull(query(HistoryFilters(preset = DatePreset.LastSevenDays)))
        assertEquals(today.minusDays(6), week.fromInclusive?.atZone(zone)?.toLocalDate())
        assertEquals(today.plusDays(1), week.untilExclusive?.atZone(zone)?.toLocalDate())
    }

    @Test
    fun displayedCategoriesUseLiteralAsciiFoldingAndNoUnicodeNormalization() {
        val filters = HistoryFilters()
        assertEquals(setOf(TransactionCategory.Purchase), query(filters, "  Café MAR ")?.matchingCategories)
        for (term in listOf("CAFÉ", "Cafe\u0301", "%", "_", "é  M")) {
            assertEquals(emptySet<TransactionCategory>(), query(filters, term)?.matchingCategories)
        }
        assertNull(query(filters, "\u0000"))
        assertNull(query(filters, "\uD800"))
        assertNull(query(filters, "x".repeat(101)))
    }

    @Test
    fun changingAFilterCannotWidenAPinnedOrInvalidRoute() {
        val filters = HistoryFilters(accountKey = 5)
        assertNull(query(filters))
        assertNull(filters.toQuery(fixed, AccountId("B", "X"), "", emptyMap(), zone))
        assertNull(query(HistoryFilters(direction = TransactionDirection.Neutral)))
        assertNull(HistoryFilters().toQuery(fixed.copy(accountId = null), null, "", emptyMap(), zone))
    }
}
