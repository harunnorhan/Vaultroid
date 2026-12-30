package io.github.harunnorhan.vaultroid.feature.transactions

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import io.github.harunnorhan.vaultroid.core.designsystem.layout.vaultroidWidth
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidTheme
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode
import io.github.harunnorhan.vaultroid.core.domain.banking.Money
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionCategory
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionDirection
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionStatus
import io.github.harunnorhan.vaultroid.core.financialui.TransactionRow
import java.time.Instant
import java.time.ZoneOffset

private val everyday = HistoryAccountOption(1L, "Everyday", CurrencyCode.TRY)
private val travel = HistoryAccountOption(2L, "Travel", CurrencyCode.USD)
private val outgoing = HistoryItem(
    TransactionRow(
        3L, Money(-48_500, CurrencyCode.TRY), TransactionCategory.Purchase, TransactionStatus.Booked,
        "Corner Market", Instant.parse("2026-11-26T14:32:09.023Z"), TransactionDirection.Outgoing,
    ),
    everyday,
)
private val incoming = HistoryItem(
    TransactionRow(
        4L, Money(129_000, CurrencyCode.USD), TransactionCategory.Transfer, TransactionStatus.Booked,
        null, Instant.parse("2026-11-26T08:00:12Z"), TransactionDirection.Incoming,
    ),
    travel,
)
private val pending = HistoryItem(
    TransactionRow(
        5L, Money(-22_125, CurrencyCode.TRY), TransactionCategory.Purchase, TransactionStatus.Pending,
        "Harbor Books", null, TransactionDirection.Outgoing,
    ),
    everyday,
)
private val undated = HistoryItem(
    TransactionRow(
        6L, Money.zero(CurrencyCode.TRY), TransactionCategory.Unknown, TransactionStatus.Unknown,
        null, null, TransactionDirection.Neutral,
    ),
    everyday,
)
private val history = TransactionHistoryUiState(
    status = HistoryStatus.Content,
    items = listOf(outgoing, incoming, pending, undated),
    accounts = listOf(everyday, travel),
    append = AppendStatus.EndReached,
    zone = ZoneOffset.UTC,
)
private val filtered = history.copy(
    items = listOf(outgoing, pending),
    filters = HistoryFilters(direction = TransactionDirection.Outgoing, category = TransactionCategory.Purchase),
)

@Composable
private fun PreviewContent(
    list: TransactionHistoryUiState = history,
    selected: HistoryItem? = null,
    visible: Boolean = true,
) {
    VaultroidTheme {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
            TransactionsScreen(
                state = TransactionsUiState(
                    history = list,
                    details = selected?.let { TransactionDetailsUiState(DetailStatus.Ready, it) } ?: TransactionDetailsUiState(),
                    showDetails = selected != null,
                ),
                width = vaultroidWidth(maxWidth),
                amountsVisible = visible,
                onAction = {},
                reduceMotion = true,
            )
        }
    }
}

@Preview(name = "History", widthDp = 393, heightDp = 852)
@Preview(name = "Tablet · no selection", widthDp = 1024, heightDp = 832)
@Preview(name = "Medium · 130%", widthDp = 600, heightDp = 1024, fontScale = 1.3f)
@Preview(name = "Compact · 200%", widthDp = 320, heightDp = 960, fontScale = 2f)
@Composable
fun TransactionHistoryPreview() = PreviewContent()

@Preview(name = "Account history", widthDp = 393, heightDp = 852)
@Composable
fun ScopedHistoryPreview() = PreviewContent(history.copy(
    fixed = true, accounts = listOf(everyday), items = history.items.filter { it.account == everyday },
))

@Preview(name = "Merchant search", widthDp = 393, heightDp = 852)
@Composable
fun SearchPreview() = PreviewContent(history.copy(search = "Corner", items = listOf(outgoing)))

@Preview(name = "Filters", widthDp = 393, heightDp = 1160)
@Composable
fun FilterEditorPreview() = PreviewContent(filtered.copy(draft = filtered.filters))

@Preview(name = "Filtered history", widthDp = 393, heightDp = 852)
@Composable
fun FilteredHistoryPreview() = PreviewContent(filtered)

@Preview(name = "No matches", widthDp = 393, heightDp = 852)
@Composable
fun NoMatchesPreview() = PreviewContent(filtered.copy(
    status = HistoryStatus.NoMatches, items = emptyList(), search = "Travel",
))

@Preview(name = "Outgoing", widthDp = 393, heightDp = 852)
@Preview(name = "Tablet · selected", widthDp = 1200, heightDp = 832)
@Preview(name = "Narrow details · 200%", widthDp = 320, heightDp = 1240, fontScale = 2f)
@Composable
fun OutgoingPreview() = PreviewContent(selected = outgoing)

@Preview(name = "Incoming", widthDp = 393, heightDp = 852)
@Composable
fun IncomingPreview() = PreviewContent(selected = incoming)

@Preview(name = "Pending", widthDp = 393, heightDp = 852)
@Composable
fun PendingPreview() = PreviewContent(selected = pending)

@Preview(name = "Undated", widthDp = 393, heightDp = 852)
@Composable
fun UndatedPreview() = PreviewContent(selected = undated)

@Preview(name = "Masked", widthDp = 1024, heightDp = 832)
@Composable
fun HiddenAmountsPreview() = PreviewContent(selected = incoming, visible = false)

@Preview(name = "Initial load", widthDp = 393, heightDp = 852)
@Composable
fun LoadingHistoryPreview() = PreviewContent(TransactionHistoryUiState())

@Preview(name = "Append loading", widthDp = 393, heightDp = 960)
@Composable
fun AppendLoadingPreview() = PreviewContent(history.copy(append = AppendStatus.Loading))

@Preview(name = "Append error", widthDp = 393, heightDp = 960)
@Composable
fun AppendErrorPreview() = PreviewContent(history.copy(append = AppendStatus.Failed))
