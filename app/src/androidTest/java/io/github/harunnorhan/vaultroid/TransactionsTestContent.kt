package io.github.harunnorhan.vaultroid

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import io.github.harunnorhan.vaultroid.core.designsystem.layout.vaultroidWidth
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidTheme
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode.EUR
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode.TRY
import io.github.harunnorhan.vaultroid.core.domain.banking.Money
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionCategory
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionDirection
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionStatus
import io.github.harunnorhan.vaultroid.core.financialui.TransactionRow
import io.github.harunnorhan.vaultroid.feature.transactions.AppendStatus
import io.github.harunnorhan.vaultroid.feature.transactions.DetailStatus
import io.github.harunnorhan.vaultroid.feature.transactions.HistoryAccountOption
import io.github.harunnorhan.vaultroid.feature.transactions.HistoryItem
import io.github.harunnorhan.vaultroid.feature.transactions.HistoryStatus
import io.github.harunnorhan.vaultroid.feature.transactions.TransactionDetailsUiState
import io.github.harunnorhan.vaultroid.feature.transactions.TransactionHistoryUiState
import io.github.harunnorhan.vaultroid.feature.transactions.TransactionsAction
import io.github.harunnorhan.vaultroid.feature.transactions.TransactionsScreen
import io.github.harunnorhan.vaultroid.feature.transactions.TransactionsUiState
import java.time.Instant
import java.time.ZoneOffset

/** A presentation-only host for synthetic states. No repository, session or production activity. */
internal class TransactionsTestContent {
    private val everyday = HistoryAccountOption(1L, "Everyday", TRY)
    private val travel = HistoryAccountOption(2L, "Travel", EUR)
    val outgoing = HistoryItem(
        TransactionRow(
            11L, Money(-35_927, TRY), TransactionCategory.Purchase, TransactionStatus.Booked,
            "Cedar Market", Instant.parse("2026-11-26T14:30:08.123456789Z"), TransactionDirection.Outgoing,
        ), everyday,
    )
    val incoming = HistoryItem(
        TransactionRow(
            12L, Money(84_357, EUR), TransactionCategory.Transfer, TransactionStatus.Booked,
            null, Instant.parse("2026-11-26T10:23:21Z"), TransactionDirection.Incoming,
        ), travel,
    )
    val pending = HistoryItem(
        TransactionRow(
            13L, Money(-1_234, TRY), TransactionCategory.Purchase, TransactionStatus.Pending,
            "Elm Bakery", null, TransactionDirection.Outgoing,
        ), everyday,
    )
    val unknown = HistoryItem(
        TransactionRow(
            14L, Money(-157, TRY), TransactionCategory.Unknown, TransactionStatus.Unknown,
            null, null, TransactionDirection.Outgoing,
        ), everyday,
    )
    val content = TransactionHistoryUiState(
        status = HistoryStatus.Content, items = listOf(outgoing, incoming, pending, unknown),
        accounts = listOf(everyday, travel), append = AppendStatus.EndReached, zone = ZoneOffset.UTC,
    )
    var state by mutableStateOf(TransactionsUiState(content))
    var width by mutableStateOf(393)
    var availableWidth by mutableStateOf<Int?>(null)
    var scale by mutableStateOf(1f)
    var visible by mutableStateOf(true)
    val actions = mutableListOf<TransactionsAction>()

    fun select(item: HistoryItem) {
        state = state.copy(showDetails = true, details = TransactionDetailsUiState(DetailStatus.Ready, item))
    }

    private fun dispatch(action: TransactionsAction) {
        actions += action
        val list = state.history
        when (action) {
            is TransactionsAction.Select -> select(list.items.single { it.row.key == action.key })
            TransactionsAction.ToggleAmounts -> visible = !visible
            TransactionsAction.Back -> state = TransactionsUiState(list.copy(draft = null))
            is TransactionsAction.Search -> state = state.copy(history = list.copy(search = action.value))
            TransactionsAction.OpenFilters -> state = state.copy(history = list.copy(draft = list.filters))
            is TransactionsAction.EditDraft -> state = state.copy(history = list.copy(draft = action.filters))
            TransactionsAction.Apply -> state = state.copy(history = list.copy(filters = checkNotNull(list.draft), draft = null))
            is TransactionsAction.Filter -> state = state.copy(history = list.copy(filters = action.filters))
            TransactionsAction.Reset -> state = TransactionsUiState(content)
            else -> Unit
        }
    }

    @Composable
    fun Render() {
        TestViewport((availableWidth ?: width).dp, 960.dp, scale) {
            VaultroidTheme {
                TransactionsScreen(
                    state, vaultroidWidth(width.dp), visible, ::dispatch,
                    modifier = Modifier.testTag("transactions_host"),
                )
            }
        }
    }
}
