package io.github.harunnorhan.vaultroid.feature.home

import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.tooling.preview.Preview
import io.github.harunnorhan.vaultroid.core.designsystem.layout.vaultroidWidth
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidTheme
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode.EUR
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode.TRY
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode.USD
import io.github.harunnorhan.vaultroid.core.domain.banking.Money
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionCategory
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionDirection
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionStatus
import io.github.harunnorhan.vaultroid.core.financialui.AccountRow
import io.github.harunnorhan.vaultroid.core.financialui.BalanceTotal
import io.github.harunnorhan.vaultroid.core.financialui.TransactionRow
import java.time.Instant

private val sample = HomeUiState(
    accounts = listOf(
        AccountRow(1, "Spending", Money(124_583, TRY), Money(121_543, TRY)),
        AccountRow(2, "Holiday", Money(23_000, EUR), null),
        AccountRow(3, "Savings", Money(75_000, USD), Money(75_000, USD)),
    ),
    totals = listOf(
        BalanceTotal(TRY, Money(124_583, TRY)),
        BalanceTotal(EUR, Money(23_000, EUR)),
        BalanceTotal(USD, Money(75_000, USD)),
    ),
    transactions = listOf(
        TransactionRow(
            4, Money(85_000, TRY), TransactionCategory.Transfer, TransactionStatus.Booked,
            null, Instant.parse("2026-12-01T09:15:00Z"), TransactionDirection.Incoming,
        ),
        TransactionRow(
            5, Money(-3_040, TRY), TransactionCategory.Purchase, TransactionStatus.Pending,
            "Garden market", null, TransactionDirection.Outgoing,
        ),
    ),
    accountState = SectionState.Ready,
    historyState = SectionState.Ready,
)

@Preview(name = "Compact", widthDp = 393, heightDp = 852)
@Preview(name = "Narrow at 200%", widthDp = 320, heightDp = 720, fontScale = 2f)
@Preview(name = "Medium at 130%", widthDp = 600, heightDp = 960, fontScale = 1.3f)
@Preview(name = "Expanded", widthDp = 960, heightDp = 1024)
@Preview(name = "Large landscape", widthDp = 1200, heightDp = 800)
@Composable
private fun ContentPreview() = DashboardPreview(sample)

@Preview(name = "Hidden", widthDp = 393, heightDp = 1150)
@Composable
private fun HiddenPreview() = DashboardPreview(sample.copy(amountsVisible = false))

@Preview(name = "Loading", widthDp = 393, heightDp = 852)
@Composable
private fun LoadingPreview() = DashboardPreview(HomeUiState())

@Preview(name = "No accounts", widthDp = 393, heightDp = 852)
@Preview(name = "No accounts, tablet", widthDp = 960, heightDp = 840)
@Composable
private fun EmptyPreview() = DashboardPreview(HomeUiState(accountState = SectionState.Ready))

@Preview(name = "No transactions", widthDp = 393, heightDp = 1280)
@Preview(name = "No transactions, tablet", widthDp = 960, heightDp = 960)
@Composable
private fun EmptyActivityPreview() = DashboardPreview(sample.copy(transactions = emptyList()))

@Preview(name = "Retry", widthDp = 393, heightDp = 852)
@Composable
private fun ErrorPreview() = DashboardPreview(HomeUiState(accountState = SectionState.Unavailable))

@Preview(name = "Partial history", widthDp = 393, heightDp = 1320)
@Preview(name = "Partial history, tablet", widthDp = 960, heightDp = 1024)
@Composable
private fun PartialPreview() = DashboardPreview(sample.copy(historyState = SectionState.Unavailable))

@Preview(name = "Stale accounts", widthDp = 393, heightDp = 1100)
@Composable
private fun StalePreview() = DashboardPreview(sample.copy(accountState = SectionState.Stale))

@Composable
private fun DashboardPreview(state: HomeUiState) {
    VaultroidTheme {
        BoxWithConstraints {
            HomeScreen(
                state = state,
                width = vaultroidWidth(maxWidth),
                onToggleAmounts = {},
                onRetry = {},
                reduceMotion = true,
            )
        }
    }
}
