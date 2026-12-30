package io.github.harunnorhan.vaultroid.feature.transactions

import io.github.harunnorhan.vaultroid.core.domain.banking.AccountId
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionCategory
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionDirection
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionHistoryQuery
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionHistoryScope
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionId
import java.time.DateTimeException
import java.time.LocalDate
import java.time.ZoneId

/** Missing arguments on a restricted destination must never resolve to the unrestricted list. */
data class TransactionsDestination(
    val history: Boolean,
    val fixed: Boolean = false,
    val accountId: AccountId? = null,
    val details: Boolean = false,
    val transactionId: TransactionId? = null,
) {
    internal val validScope get() = fixed == (accountId != null) && (history || details)
    internal val validSelection get() = details && transactionId != null &&
        (!fixed || transactionId.accountId == accountId)

    override fun toString() = "TransactionsDestination(redacted)"
}

private fun String.foldAscii() = buildString(length) {
    for (c in this@foldAscii) append(if (c in 'A'..'Z') c.lowercaseChar() else c)
}

internal fun HistoryFilters.toQuery(
    destination: TransactionsDestination,
    selected: AccountId?,
    search: String,
    labels: Map<TransactionCategory, String>,
    zone: ZoneId,
    today: LocalDate = LocalDate.now(zone),
): TransactionHistoryQuery? {
    if (!destination.validScope || !destination.history || direction == TransactionDirection.Neutral) return null
    if (accountKey != null && selected == null) return null
    if (destination.fixed && selected != null && selected != destination.accountId) return null
    val normalized = TransactionHistoryQuery.normalizeSearch(search) ?: return null
    val dates = try {
        when (preset) {
            DatePreset.All -> null
            DatePreset.LastSevenDays -> today.minusDays(6) to today
            DatePreset.LastMonth -> today.withDayOfMonth(1).let { it.minusMonths(1) to it.minusDays(1) }
            DatePreset.Custom -> (start ?: return null) to (end ?: return null)
        }?.let { (first, last) ->
            if (first > last) return null
            val from = first.atStartOfDay(zone).toInstant()
            val until = last.plusDays(1).atStartOfDay(zone).toInstant()
            if (from >= until) return null
            from to until
        }
    } catch (_: DateTimeException) {
        return null
    }
    val term = normalized.foldAscii()
    return TransactionHistoryQuery(
        scope = destination.accountId?.let(TransactionHistoryScope::Pinned) ?: TransactionHistoryScope.All,
        accountId = selected, direction = direction, category = category, status = status,
        fromInclusive = dates?.first, untilExclusive = dates?.second, search = normalized,
        matchingCategories = if (term.isEmpty()) emptySet() else labels.filterValues { term in it.foldAscii() }.keys,
    )
}

// Pages except the last have exactly PAGE_SIZE items. Publishing an append shares the immutable
// old chunks. The graph deliberately retains visited rows for Back and scrolling.
internal const val PAGE_SIZE = 30

internal class HistoryItems private constructor(
    private val pages: List<List<HistoryItem>>,
    override val size: Int,
) : AbstractList<HistoryItem>() {
    constructor() : this(emptyList(), 0)

    override fun get(index: Int): HistoryItem {
        if (index !in indices) throw IndexOutOfBoundsException()
        return pages[index / PAGE_SIZE][index % PAGE_SIZE]
    }

    fun append(rows: List<HistoryItem>) = HistoryItems(pages + listOf(rows.toList()), size + rows.size)

    override fun toString() = "HistoryItems(redacted)"
}
