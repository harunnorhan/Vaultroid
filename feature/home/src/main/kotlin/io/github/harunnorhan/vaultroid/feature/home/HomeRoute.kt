package io.github.harunnorhan.vaultroid.feature.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.harunnorhan.vaultroid.core.designsystem.layout.VaultroidWidth
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountId
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionId

@Composable
fun HomeRoute(
    viewModel: HomeViewModel,
    width: VaultroidWidth,
    onInteraction: () -> Boolean,
    amountsVisible: Boolean,
    onToggleAmounts: () -> Unit,
    onViewAll: () -> Unit,
    onTransfer: () -> Unit,
    onAccount: (AccountId) -> Unit,
    onViewAllTransactions: () -> Unit,
    onTransaction: (TransactionId) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // An outgoing destination may still be composed during a transition or lifecycle change.
    val snapshot = state
    if (!viewModel.canRender(snapshot)) return
    HomeScreen(
        state = snapshot.copy(amountsVisible = amountsVisible),
        width = width,
        onToggleAmounts = { if (onInteraction()) onToggleAmounts() },
        onRetry = { if (onInteraction()) viewModel.retry(snapshot) },
        onViewAll = { if (onInteraction()) onViewAll() },
        onTransfer = {
            if (snapshot.accountState == SectionState.Ready && viewModel.canRender(snapshot) && onInteraction()) {
                onTransfer()
            }
        },
        onAccount = { key ->
            if (onInteraction()) viewModel.accountIdFor(key)?.let(onAccount)
        },
        onViewAllTransactions = {
            if (viewModel.canRender(snapshot) && onInteraction()) onViewAllTransactions()
        },
        onTransaction = { key ->
            if (viewModel.canRender(snapshot) && onInteraction()) viewModel.transactionIdFor(key)?.let(onTransaction)
        },
        modifier = modifier,
    )
}
