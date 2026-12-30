package io.github.harunnorhan.vaultroid.feature.accounts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.harunnorhan.vaultroid.core.designsystem.layout.VaultroidWidth
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountId
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionId

/** Both protected destinations render the same graph owner, including in two-pane mode. */
@Composable
fun AccountsRoute(
    viewModel: AccountsViewModel,
    width: VaultroidWidth,
    details: Boolean,
    id: AccountId?,
    amountsVisible: Boolean,
    onToggleAmounts: () -> Unit,
    onInteraction: () -> Boolean,
    onAccount: (AccountId) -> Unit,
    onSend: (AccountId) -> Unit,
    onViewAllTransactions: (AccountId) -> Unit,
    onTransaction: (TransactionId) -> Unit,
    onBack: () -> Unit,
) {
    val collected by viewModel.state.collectAsStateWithLifecycle()
    val snapshot = collected
    fun matchesRoute() = if (details) viewModel.matchesSelection(id) else viewModel.matchesList()
    if (!matchesRoute() || !viewModel.canRender(snapshot)) return

    fun interact() = matchesRoute() && onInteraction()
    fun currentAccount(): AccountId? {
        val key = snapshot.details.account?.key ?: return null
        if (!viewModel.canRender(snapshot) || !interact()) return null
        return viewModel.accountId(key)?.takeIf { it == id }
    }
    AccountsScreen(
        state = snapshot,
        width = width,
        details = details,
        amountsVisible = amountsVisible,
        onBack = { if (interact()) onBack() },
        onToggleAmounts = { if (interact()) onToggleAmounts() },
        onAccount = { key ->
            if (interact()) {
                viewModel.accountId(key)?.let { selected ->
                    if (details && selected == id) viewModel.reselect(key) else onAccount(selected)
                }
            }
        },
        onEmphasize = { if (interact()) viewModel.emphasize(it) },
        onInformation = { if (interact()) viewModel.showInformation(it) },
        onRetry = { if (interact()) viewModel.retry(snapshot) },
        onViewAllTransactions = { currentAccount()?.let(onViewAllTransactions) },
        onSend = { currentAccount()?.let(onSend) },
        onTransaction = { key ->
            if (viewModel.canRender(snapshot) && interact()) viewModel.transactionIdFor(key)?.let(onTransaction)
        },
    )
}
