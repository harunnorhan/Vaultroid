package io.github.harunnorhan.vaultroid.feature.home

import io.github.harunnorhan.vaultroid.core.domain.banking.Transaction

internal const val RECENT_LIMIT = 5

// Extend the per-account repository ordering to a total order without normalizing opaque IDs.
private val recentOrder = compareByDescending<Transaction> { it.bookedAt }
    .thenBy { it.id.value }
    .thenBy { it.id.accountId.bankId }
    .thenBy { it.id.accountId.value }

internal fun recentTransactions(candidates: List<Transaction>): List<Transaction> =
    candidates.sortedWith(recentOrder).take(RECENT_LIMIT)
