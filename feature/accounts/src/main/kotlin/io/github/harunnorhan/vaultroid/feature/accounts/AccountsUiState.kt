package io.github.harunnorhan.vaultroid.feature.accounts

import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode
import io.github.harunnorhan.vaultroid.core.financialui.AccountRow
import io.github.harunnorhan.vaultroid.core.financialui.BalanceTotal
import io.github.harunnorhan.vaultroid.core.financialui.TransactionRow
import java.time.Instant

/** Only Ready with an empty list means the repository confirmed an empty result. */
enum class AccountsStatus { Unselected, Loading, Ready, Missing, Stale, Unavailable, Restricted, Invalidated }

data class AccountListUiState(
    val status: AccountsStatus = AccountsStatus.Loading,
    val accounts: List<AccountRow> = emptyList(),
    val totals: List<BalanceTotal> = emptyList(),
    val emphasized: CurrencyCode? = null,
) {
    override fun toString() = "AccountListUiState(redacted)"
}

data class AccountDetailsUiState(
    val status: AccountsStatus = AccountsStatus.Unselected,
    val account: AccountRow? = null,
    val updatedAt: Instant? = null,
    val historyStatus: AccountsStatus = AccountsStatus.Unselected,
    val transactions: List<TransactionRow> = emptyList(),
    val showInformation: Boolean = false,
) {
    override fun toString() = "AccountDetailsUiState(redacted)"
}

data class AccountsUiState(
    val list: AccountListUiState = AccountListUiState(),
    val details: AccountDetailsUiState = AccountDetailsUiState(),
    // Equal-looking failures after a retry must not share callbacks.
    internal val retryVersion: Long = 0L,
) {
    override fun toString() = "AccountsUiState(redacted)"
}
