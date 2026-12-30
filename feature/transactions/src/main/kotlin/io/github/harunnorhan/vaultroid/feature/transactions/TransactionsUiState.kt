package io.github.harunnorhan.vaultroid.feature.transactions

import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionCategory
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionDirection
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionStatus
import io.github.harunnorhan.vaultroid.core.financialui.TransactionRow
import java.time.LocalDate
import java.time.ZoneId

enum class HistoryStatus { Loading, Content, Empty, NoMatches, Unavailable, Restricted, Invalidated }
enum class AppendStatus { Idle, Loading, Failed, EndReached }
enum class DetailStatus { Unselected, Loading, Ready, Missing, Unavailable, Restricted, Invalidated }
enum class DatePreset { All, LastSevenDays, LastMonth, Custom }

data class HistoryAccountOption(val key: Long, val label: String, val currency: CurrencyCode) {
    override fun toString() = "HistoryAccountOption(redacted)"
}

data class HistoryFilters(
    val accountKey: Long? = null,
    val direction: TransactionDirection? = null,
    val category: TransactionCategory? = null,
    val status: TransactionStatus? = null,
    val preset: DatePreset = DatePreset.All,
    val start: LocalDate? = null,
    val end: LocalDate? = null,
) {
    override fun toString() = "HistoryFilters(redacted)"
}

data class HistoryItem(val row: TransactionRow, val account: HistoryAccountOption) {
    override fun toString() = "HistoryItem(redacted)"
}

data class TransactionHistoryUiState(
    val status: HistoryStatus = HistoryStatus.Loading,
    val items: List<HistoryItem> = emptyList(),
    val append: AppendStatus = AppendStatus.Idle,
    val accounts: List<HistoryAccountOption> = emptyList(),
    val fixed: Boolean = false,
    val search: String = "",
    val invalidSearch: Boolean = false,
    val filters: HistoryFilters = HistoryFilters(),
    val draft: HistoryFilters? = null,
    val zone: ZoneId = ZoneId.systemDefault(),
    val generation: Long = 0,
) {
    override fun toString() = "TransactionHistoryUiState(redacted)"
}

data class TransactionDetailsUiState(
    val status: DetailStatus = DetailStatus.Unselected,
    val item: HistoryItem? = null,
) {
    override fun toString() = "TransactionDetailsUiState(redacted)"
}

data class TransactionsUiState(
    val history: TransactionHistoryUiState = TransactionHistoryUiState(),
    val details: TransactionDetailsUiState = TransactionDetailsUiState(),
    val showDetails: Boolean = false,
    val direct: Boolean = false,
    val revision: Long = 0,
) {
    override fun toString() = "TransactionsUiState(redacted)"
}

sealed interface TransactionsAction {
    data object Back : TransactionsAction
    data object ToggleAmounts : TransactionsAction
    data class Select(val key: Long) : TransactionsAction
    data class Search(val value: String) : TransactionsAction {
        override fun toString() = "Search(redacted)"
    }
    data object SubmitSearch : TransactionsAction
    data object OpenFilters : TransactionsAction
    data class EditDraft(val filters: HistoryFilters) : TransactionsAction
    data object Apply : TransactionsAction
    data class Filter(val filters: HistoryFilters) : TransactionsAction
    data object Reset : TransactionsAction
    data object Retry : TransactionsAction
    data object RetryDetails : TransactionsAction
    data object Append : TransactionsAction
    data object RetryAppend : TransactionsAction
}
