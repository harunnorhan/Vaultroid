package io.github.harunnorhan.vaultroid.core.database.dao

// Keep filtering consistent with BankingMappers even for future stored enum names.
private const val CATEGORY =
    "CASE WHEN t.category IN ('Transfer', 'Purchase', 'Fee') THEN t.category ELSE 'Unknown' END"
private const val STATUS =
    "CASE WHEN t.status IN ('Pending', 'Booked') THEN t.status ELSE 'Unknown' END"

private const val MATCHING_TRANSACTIONS = TRANSACTION_COLUMNS + """
    FROM transactions t INDEXED BY index_transactions_history
    JOIN accounts a ON t.provider = a.provider AND t.ownerId = a.ownerId
        AND t.bankId = a.bankId AND t.accountId = a.accountId
    WHERE t.provider = :provider AND t.ownerId = :ownerId
        AND t.bankId = :bankId AND t.accountId = :accountId
        AND (:direction IS NULL OR (:direction = 'Incoming' AND t.amountMinor > 0)
            OR (:direction = 'Outgoing' AND t.amountMinor < 0))
        AND (:category IS NULL OR $CATEGORY = :category)
        AND (:status IS NULL OR $STATUS = :status)
        AND (:search = '' OR t.merchant GLOB :search
            OR $CATEGORY IN (:matchingCategories))
"""

// The query contract uses whole-second midnight boundaries. The exclusive end retains all
// sub-second values from the preceding second. Either bound excludes undated transactions.
private const val DATES = """
        AND (:start IS NULL OR t.bookedSeconds >= :start)
        AND (:endExclusive IS NULL OR t.bookedSeconds < :endExclusive)
"""

private const val PAGE_ORDER = """
    ORDER BY t.bookedSeconds DESC, t.bookedNanos DESC, t.transactionId ASC
    LIMIT :limit
"""

internal const val FIRST_RANGE = MATCHING_TRANSACTIONS + DATES + PAGE_ORDER

// IS also matches null for a cursor inside the undated tail. The range starts *at* the
// transaction ID only in accounts whose decoded key sorts after the cursor account.
internal const val TIE_RANGE = MATCHING_TRANSACTIONS + DATES + """
        AND t.bookedSeconds IS :seconds AND t.bookedNanos IS :nanos
        AND t.transactionId >= :transactionId AND (:includeEqual = 1 OR t.transactionId > :transactionId)
""" + PAGE_ORDER

// Separate bounded index walks avoid restarting at the newest transaction on every request.
// A half-null timestamp must reach the normal mapper and fail validation.
internal const val OLDER_RANGE = MATCHING_TRANSACTIONS + DATES + """
        AND t.bookedSeconds <= :seconds
        AND (t.bookedSeconds < :seconds OR t.bookedNanos < :nanos OR t.bookedNanos IS NULL)
""" + PAGE_ORDER

internal const val UNDATED_RANGE = MATCHING_TRANSACTIONS + """
        AND t.bookedSeconds IS NULL
""" + PAGE_ORDER

// Android SQLite builds may fold non-ASCII characters in lower(). Bind a case-sensitive GLOB
// with explicit ASCII alternatives. Only the two outer stars are wildcards. A closing bracket
// outside a character class is already literal.
internal fun merchantPattern(search: String): String {
    if (search.isEmpty()) return ""
    return buildString {
        append('*')
        for (c in search) {
            when (c) {
                in 'A'..'Z', in 'a'..'z' -> append('[').append(c.lowercaseChar()).append(c.uppercaseChar()).append(']')
                '*', '?', '[' -> append('[').append(c).append(']')
                else -> append(c)
            }
        }
        append('*')
    }
}
