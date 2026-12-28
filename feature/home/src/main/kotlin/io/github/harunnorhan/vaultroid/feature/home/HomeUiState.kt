package io.github.harunnorhan.vaultroid.feature.home

import io.github.harunnorhan.vaultroid.core.financialui.AccountRow
import io.github.harunnorhan.vaultroid.core.financialui.BalanceTotal
import io.github.harunnorhan.vaultroid.core.financialui.TransactionRow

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
