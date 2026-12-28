package io.github.harunnorhan.vaultroid.feature.accounts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Density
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

// Isolated design fixtures. The preview host never opens a session or a database.
private val everyday = AccountRow(1, "Everyday", Money(124_583, TRY), Money(121_543, TRY))
private val reserve = AccountRow(2, "Reserve", Money(75_000, USD), Money(75_000, USD))
private val savings = AccountRow(3, "Savings", Money(80_000, TRY), null)
private val travel = AccountRow(4, "Travel", Money(23_000, EUR), Money(23_000, EUR))
private val accounts = AccountListUiState(
    status = AccountsStatus.Ready,
    accounts = listOf(everyday, reserve, savings, travel),
    totals = listOf(
        BalanceTotal(TRY, everyday.booked + savings.booked),
        BalanceTotal(USD, reserve.booked),
        BalanceTotal(EUR, travel.booked),
    ),
)
private val updated = Instant.parse("2026-12-01T10:00:00Z")
private val credit = TransactionRow(
    5, Money(130_000, TRY), TransactionCategory.Transfer, TransactionStatus.Booked,
    null, updated.minusSeconds(86_400), TransactionDirection.Incoming,
)
private val purchase = TransactionRow(
    6, Money(-5_417, TRY), TransactionCategory.Purchase, TransactionStatus.Booked,
    "Garden Market", updated.minusSeconds(3_600), TransactionDirection.Outgoing,
)
private val details = AccountDetailsUiState(
    status = AccountsStatus.Ready,
    account = everyday,
    updatedAt = updated,
    historyStatus = AccountsStatus.Ready,
    transactions = listOf(
        purchase, credit,
        TransactionRow(
            7, Money(-3_040, TRY), TransactionCategory.Purchase, TransactionStatus.Pending,
            "Harbor Cafe", null, TransactionDirection.Outgoing,
        ),
    ),
)

@Preview(name = "Accounts", widthDp = 393, heightDp = 852)
@Preview(name = "No selection", widthDp = 960, heightDp = 900)
@Composable
fun AccountsListPreview() = AccountsPreview()

@Preview(name = "Everyday", widthDp = 393, heightDp = 920)
@Preview(name = "List and details", widthDp = 840, heightDp = 1024)
@Preview(name = "Large landscape", widthDp = 1200, heightDp = 800)
@Composable
fun EverydayPreview() = AccountsPreview(selection = details)

@Preview(name = "Savings with unknown availability", widthDp = 393, heightDp = 852)
@Composable
fun SavingsPreview() = AccountsPreview(
    selection = details.copy(account = savings, transactions = listOf(credit.copy(amount = savings.booked))),
)

@Preview(name = "Travel in EUR", widthDp = 393, heightDp = 852)
@Composable
fun TravelPreview() = AccountsPreview(
    list = accounts.copy(emphasized = EUR),
    selection = details.copy(
        account = travel,
        transactions = listOf(
            purchase.copy(amount = Money(-2_000, EUR), merchant = "Island Ferry"),
            credit.copy(amount = Money(25_000, EUR)),
        ),
    ),
)

@Preview(name = "Account information", widthDp = 393, heightDp = 852)
@Composable
fun InformationPreview() = AccountsPreview(selection = details.copy(showInformation = true))

@Preview(name = "Hidden accounts", widthDp = 393, heightDp = 852)
@Composable
fun HiddenListPreview() = AccountsPreview(visible = false)

@Preview(name = "Hidden amounts", widthDp = 393, heightDp = 960)
@Preview(name = "Hidden in both panes", widthDp = 960, heightDp = 900)
@Composable
fun HiddenPreview() = AccountsPreview(selection = details, visible = false)

@Preview(name = "Loading accounts", widthDp = 393, heightDp = 852)
@Composable
fun LoadingPreview() = AccountsPreview(list = AccountListUiState())

@Preview(name = "No accounts", widthDp = 393, heightDp = 852)
@Composable
fun EmptyPreview() = AccountsPreview(list = AccountListUiState(status = AccountsStatus.Ready))

@Preview(name = "Account unavailable", widthDp = 393, heightDp = 852)
@Composable
fun MissingPreview() = AccountsPreview(selection = AccountDetailsUiState(status = AccountsStatus.Missing))

@Preview(name = "Retry accounts", widthDp = 393, heightDp = 852)
@Composable
fun ErrorPreview() = AccountsPreview(list = AccountListUiState(status = AccountsStatus.Unavailable))

@Preview(name = "Stale accounts", widthDp = 393, heightDp = 960)
@Composable
fun StalePreview() = AccountsPreview(list = accounts.copy(status = AccountsStatus.Stale))

@Preview(name = "No transactions", widthDp = 393, heightDp = 960)
@Composable
fun EmptyHistoryPreview() = AccountsPreview(selection = details.copy(transactions = emptyList()))

@Preview(name = "Loading transactions", widthDp = 393, heightDp = 960)
@Composable
fun LoadingHistoryPreview() = AccountsPreview(
    selection = details.copy(historyStatus = AccountsStatus.Loading, transactions = emptyList()),
)

@Preview(name = "Retry transactions", widthDp = 393, heightDp = 960)
@Composable
fun PartialPreview() = AccountsPreview(
    selection = details.copy(historyStatus = AccountsStatus.Unavailable, transactions = emptyList()),
)

@Preview(name = "Medium at 130%", widthDp = 600, heightDp = 960)
@Composable
fun MediumFontPreview() = AccountsPreview(fontScale = 1.3f)

@Preview(name = "Narrow at 200%", widthDp = 320, heightDp = 960)
@Composable
fun LargeFontPreview() = AccountsPreview(selection = details, fontScale = 2f)

@Composable
private fun AccountsPreview(
    list: AccountListUiState = accounts,
    selection: AccountDetailsUiState? = null,
    visible: Boolean = true,
    fontScale: Float = LocalDensity.current.fontScale,
) {
    CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
        VaultroidTheme {
            BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()) {
                AccountsScreen(
                    state = AccountsUiState(list, selection ?: AccountDetailsUiState()),
                    width = vaultroidWidth(maxWidth),
                    details = selection != null,
                    amountsVisible = visible,
                    onBack = {},
                    onToggleAmounts = {},
                    onAccount = {},
                    onEmphasize = {},
                    onInformation = {},
                    onRetry = {},
                    reduceMotion = true,
                )
            }
        }
    }
}
