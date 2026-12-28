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
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode.USD
import io.github.harunnorhan.vaultroid.core.domain.banking.Money
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionCategory
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionDirection
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionStatus
import io.github.harunnorhan.vaultroid.core.financialui.AccountRow
import io.github.harunnorhan.vaultroid.core.financialui.BalanceTotal
import io.github.harunnorhan.vaultroid.core.financialui.TransactionRow
import io.github.harunnorhan.vaultroid.feature.accounts.AccountDetailsUiState
import io.github.harunnorhan.vaultroid.feature.accounts.AccountListUiState
import io.github.harunnorhan.vaultroid.feature.accounts.AccountsScreen
import io.github.harunnorhan.vaultroid.feature.accounts.AccountsStatus
import io.github.harunnorhan.vaultroid.feature.accounts.AccountsUiState
import java.time.Instant

/** Synthetic presentation only. The plain test activity has no session, navigation owner or database. */
internal class AccountsTestContent {
    val everyday = AccountRow(17, "Everyday", Money(234_567, TRY), Money(225_000, TRY))
    val savings = AccountRow(43, "Savings", Money(98_765, TRY), null)
    val travel = AccountRow(61, "Travel", Money(63_218, EUR), Money(62_318, EUR))
    private val reserve = AccountRow(32, "Reserve", Money(42_135, USD), Money(42_135, USD))
    val updated = Instant.parse("2026-11-21T10:30:00Z")
    val accounts = AccountListUiState(
        status = AccountsStatus.Ready,
        accounts = listOf(everyday, reserve, savings, travel),
        totals = listOf(
            BalanceTotal(TRY, everyday.booked + savings.booked),
            BalanceTotal(USD, reserve.booked),
            BalanceTotal(EUR, travel.booked),
        ),
    )

    var state by mutableStateOf(AccountsUiState(accounts))
    var details by mutableStateOf(false)
    var visible by mutableStateOf(true)
    var retries = 0
    var backs = 0
    var width by mutableStateOf(393)
    var availableWidth by mutableStateOf<Int?>(null)
    var scale by mutableStateOf(1f)

    fun select(row: AccountRow) {
        val currency = row.booked.currency
        val transactions = listOf(
            TransactionRow(
                71, Money(-3_495, currency), TransactionCategory.Purchase, TransactionStatus.Booked,
                "Cedar Market", updated.minusSeconds(3_600), TransactionDirection.Outgoing,
            ),
            TransactionRow(
                72, Money(33_987, currency), TransactionCategory.Transfer, TransactionStatus.Booked,
                null, updated.minusSeconds(86_400), TransactionDirection.Incoming,
            ),
            TransactionRow(
                73, Money(-867, currency), TransactionCategory.Purchase, TransactionStatus.Pending,
                "Elm Bakery", null, TransactionDirection.Outgoing,
            ),
        )
        details = true
        state = state.copy(
            details = AccountDetailsUiState(AccountsStatus.Ready, row, updated, AccountsStatus.Ready, transactions),
        )
    }

    @Composable
    fun Render() {
        TestViewport((availableWidth ?: width).dp, 960.dp, scale) {
            VaultroidTheme {
                AccountsScreen(
                    state = state,
                    width = vaultroidWidth(width.dp),
                    details = details,
                    amountsVisible = visible,
                    onBack = { backs++ },
                    onToggleAmounts = { visible = !visible },
                    onAccount = { key -> select(state.list.accounts.single { it.key == key }) },
                    onEmphasize = { state = state.copy(list = state.list.copy(emphasized = it)) },
                    onInformation = { state = state.copy(details = state.details.copy(showInformation = it)) },
                    onRetry = { retries++ },
                    modifier = Modifier.testTag("accounts_host"),
                )
            }
        }
    }
}
