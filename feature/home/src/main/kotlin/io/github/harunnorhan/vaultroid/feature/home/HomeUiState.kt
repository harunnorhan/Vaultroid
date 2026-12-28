package io.github.harunnorhan.vaultroid.feature.home

import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode
import io.github.harunnorhan.vaultroid.core.domain.banking.Money
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionCategory
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionDirection
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionStatus
import java.time.Instant

/** Ready with no rows is a confirmed empty result. A partial history can also have rows while loading. */
enum class SectionState { Loading, Ready, Unavailable, Stale, Restricted, Invalidated }

data class HomeUiState(
    val accounts: List<AccountRow> = emptyList(),
    val totals: List<BalanceTotal> = emptyList(),
    val transactions: List<TransactionRow> = emptyList(),
    val accountState: SectionState = SectionState.Loading,
    val historyState: SectionState = SectionState.Loading,
    val amountsVisible: Boolean = true,
    // Two failed attempts can have identical visible content but require different retry callbacks.
    internal val retryVersion: Long = 0L,
) {
    override fun toString() = "HomeUiState(redacted)"
}

/** Row keys are grant-local ordinals. No provider identifiers enter the Compose saveable-state registry. */
data class AccountRow(val key: Long, val label: String, val booked: Money, val available: Money?) {
    override fun toString() = "AccountRow(redacted)"
}

/** A null amount means the booked sum overflows the currency's minor-unit representation. */
data class BalanceTotal(val currency: CurrencyCode, val amount: Money?)

data class TransactionRow(
    val key: Long,
    val amount: Money,
    val category: TransactionCategory,
    val status: TransactionStatus,
    val merchant: String?,
    val bookedAt: Instant?,
    val direction: TransactionDirection,
) {
    override fun toString() = "TransactionRow(redacted)"
}
