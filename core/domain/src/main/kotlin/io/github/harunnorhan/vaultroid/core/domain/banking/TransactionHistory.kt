package io.github.harunnorhan.vaultroid.core.domain.banking

import java.time.Instant
import java.util.Collections

/** Ties use the original UTF-16 strings, including the decoded account components. */
val transactionHistoryOrder: Comparator<Transaction> =
    compareByDescending<Transaction> { it.bookedAt }
        .thenBy { it.id.value }
        .thenBy { it.id.accountId.bankId }
        .thenBy { it.id.accountId.value }

sealed interface TransactionHistoryScope {
    data object All : TransactionHistoryScope
    data class Pinned(val accountId: AccountId) : TransactionHistoryScope
}

/**
 * The destination owns [scope]. An optional account filter can narrow but never widen that scope.
 * Dates are whole-second boundaries for the selected local dates, expressed as UTC instants.
 * Search matches a literal merchant substring or any category whose displayed label matched.
 */
class TransactionHistoryQuery(
    val scope: TransactionHistoryScope = TransactionHistoryScope.All,
    val accountId: AccountId? = null,
    val direction: TransactionDirection? = null,
    val category: TransactionCategory? = null,
    val status: TransactionStatus? = null,
    val fromInclusive: Instant? = null,
    val untilExclusive: Instant? = null,
    search: String = "",
    matchingCategories: Set<TransactionCategory> = emptySet(),
) {
    val search = requireNotNull(normalizeSearch(search)) { "Invalid transaction search" }
    val matchingCategories: Set<TransactionCategory> = Collections.unmodifiableSet(matchingCategories.toSet())
    val effectiveAccountId: AccountId? = (scope as? TransactionHistoryScope.Pinned)?.accountId ?: accountId

    init {
        require(accountId == null || accountId == effectiveAccountId)
        require(direction != TransactionDirection.Neutral)
        require(fromInclusive == null || fromInclusive.nano == 0)
        require(untilExclusive == null || untilExclusive.nano == 0)
        require(fromInclusive == null || untilExclusive == null || fromInclusive < untilExclusive)
        require(this.search.isNotEmpty() || matchingCategories.isEmpty())
    }

    override fun equals(other: Any?): Boolean = other is TransactionHistoryQuery &&
        scope == other.scope && accountId == other.accountId && direction == other.direction &&
        category == other.category && status == other.status && fromInclusive == other.fromInclusive &&
        untilExclusive == other.untilExclusive && search == other.search && matchingCategories == other.matchingCategories

    override fun hashCode(): Int = arrayOf(
        scope, accountId, direction, category, status, fromInclusive, untilExclusive, search, matchingCategories,
    ).contentHashCode()

    override fun toString() = "TransactionHistoryQuery(redacted)"

    companion object {
        const val MAX_SEARCH_CODE_POINTS = 100

        /** Reject isolated surrogates and NUL before a platform SQLite binding can change the search. */
        fun normalizeSearch(input: String): String? {
            val text = input.trim()
            var count = 0
            var index = 0
            while (index < text.length) {
                val codePoint = text.codePointAt(index)
                if (codePoint == 0 || codePoint in 0xD800..0xDFFF || ++count > MAX_SEARCH_CODE_POINTS) return null
                index += Character.charCount(codePoint)
            }
            return text
        }
    }
}

/** Position of the last returned transaction, never the lookahead row. A cursor cannot grant access. */
data class TransactionHistoryCursor(
    val query: TransactionHistoryQuery,
    val bookedAt: Instant?,
    val id: TransactionId,
) {
    init {
        require(query.effectiveAccountId == null || query.effectiveAccountId == id.accountId)
        require(query.fromInclusive == null || (bookedAt != null && bookedAt >= query.fromInclusive))
        require(query.untilExclusive == null || (bookedAt != null && bookedAt < query.untilExclusive))
    }

    override fun toString() = "TransactionHistoryCursor(redacted)"
}

/** The first page includes authorized scope membership for account labels and the filter picker. */
class TransactionHistoryPage(
    transactions: List<Transaction>,
    val next: TransactionHistoryCursor?,
    accounts: List<Account> = emptyList(),
) {
    val transactions: List<Transaction> = Collections.unmodifiableList(transactions.toList())
    val accounts: List<Account> = Collections.unmodifiableList(accounts.toList())

    override fun toString() = "TransactionHistoryPage(redacted)"
}
