package io.github.harunnorhan.vaultroid.feature.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidButton
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidCard
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidSkeleton
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidState
import io.github.harunnorhan.vaultroid.core.designsystem.icon.VaultroidIcons
import io.github.harunnorhan.vaultroid.core.designsystem.layout.VaultroidWidth
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidColors
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidSpacing
import io.github.harunnorhan.vaultroid.core.financialui.AccountCard
import io.github.harunnorhan.vaultroid.core.financialui.AccountRow
import io.github.harunnorhan.vaultroid.core.financialui.TransactionItem
import io.github.harunnorhan.vaultroid.core.financialui.TransactionRow
import io.github.harunnorhan.vaultroid.core.designsystem.R as DesignSystemR

@Composable
fun HomeScreen(
    state: HomeUiState,
    width: VaultroidWidth,
    onToggleAmounts: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    reduceMotion: Boolean = false,
    onViewAll: () -> Unit = {},
    onTransfer: () -> Unit = {},
    onAccount: (Long) -> Unit = {},
    onViewAllTransactions: () -> Unit = {},
    onTransaction: (Long) -> Unit = {},
) {
    if (state.accountState == SectionState.Invalidated) return
    BoxWithConstraints(
        modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        // The shell already handled system bars and the rail. Use the remaining viewport here.
        val gutter = if (width == VaultroidWidth.Compact) VaultroidSpacing.D16 else VaultroidSpacing.D24
        val limit = if (width == VaultroidWidth.Medium) 680.dp else 1160.dp
        val body = minOf(maxWidth, limit) - gutter * 2
        val twoColumns = width >= VaultroidWidth.Expanded && body >= 640.dp &&
            body >= 480.dp * LocalDensity.current.fontScale
        val showAccounts = state.accountState == SectionState.Ready || state.accountState == SectionState.Stale
        val showHistory = state.accountState == SectionState.Ready
        val gaps = Arrangement.spacedBy(VaultroidSpacing.D12)
        LazyColumn(
            Modifier.widthIn(max = limit).fillMaxSize().testTag("home_scroll"),
            contentPadding = PaddingValues(horizontal = gutter, vertical = VaultroidSpacing.D16),
            verticalArrangement = gaps,
        ) {
            item("header") { WelcomeHeader() }
            if (!showAccounts || state.accounts.isEmpty()) {
                item("account_state") { AccountState(state.accountState, onRetry, reduceMotion) }
                return@LazyColumn
            }
            if (!showHistory) {
                item("account_notice") { Notice(stringResource(R.string.home_accounts_stale), onRetry) }
            }
            item("balance") { BalanceOverview(state.totals, state.amountsVisible, onToggleAmounts) }
            item("actions") { QuickActions(if (showHistory) onTransfer else null) }
            if (twoColumns && showHistory) {
                // Use one vertical scroll owner. Both sections follow the same TalkBack order as the phone.
                item("sections") {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(VaultroidSpacing.D24)) {
                        val pane = Modifier.weight(1f).semantics { isTraversalGroup = true }
                        Column(pane, verticalArrangement = gaps) {
                            SectionTitle(history = false, onViewAll = onViewAll)
                            state.accounts.forEach { key(it.key) { HomeAccount(it, state.amountsVisible, onAccount) } }
                        }
                        Column(pane, verticalArrangement = gaps) {
                            HistoryHeader(state, onRetry, reduceMotion, onViewAllTransactions)
                            state.transactions.forEach {
                                key(it.key) { HomeTransaction(it, state.amountsVisible, onTransaction) }
                            }
                        }
                    }
                }
            } else {
                item("accounts") { SectionTitle(history = false, onViewAll = if (showHistory) onViewAll else null) }
                items(state.accounts, key = { "account-${it.key}" }) {
                    HomeAccount(it, state.amountsVisible, if (showHistory) onAccount else null)
                }
                if (showHistory) {
                    item("history") { HistoryHeader(state, onRetry, reduceMotion, onViewAllTransactions) }
                    items(state.transactions, key = { "transaction-${it.key}" }) {
                        HomeTransaction(it, state.amountsVisible, onTransaction)
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeAccount(account: AccountRow, visible: Boolean, onAccount: ((Long) -> Unit)?) {
    AccountCard(
        account = account,
        visible = visible,
        modifier = Modifier.testTag("home_account_row"),
        onClick = onAccount?.let { open -> { open(account.key) } },
    )
}

@Composable
private fun HomeTransaction(row: TransactionRow, visible: Boolean, onTransaction: (Long) -> Unit) {
    TransactionItem(row, visible, Modifier.testTag("home_transaction_row"), onClick = { onTransaction(row.key) })
}

@Composable
private fun SectionTitle(history: Boolean, onViewAll: (() -> Unit)?) {
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(if (history) R.string.home_transactions else R.string.home_accounts),
            modifier = Modifier.testTag(if (history) "home_transactions" else "home_accounts").semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
        )
        if (onViewAll != null) {
            TextButton(
                onClick = onViewAll,
                modifier = Modifier.heightIn(min = VaultroidSpacing.D48)
                    .testTag(if (history) "home_view_all_transactions" else "home_view_all"),
            ) {
                Text(
                    stringResource(if (history) R.string.home_view_all_transactions else R.string.home_view_all),
                    Modifier.weight(1f, fill = false),
                )
                Icon(painterResource(VaultroidIcons.Forward), null, Modifier.size(VaultroidSpacing.D20))
            }
        }
    }
}

@Composable
private fun AccountState(status: SectionState, onRetry: () -> Unit, reduceMotion: Boolean) {
    when (status) {
        SectionState.Loading -> LoadingRows(accounts = true, reduceMotion = reduceMotion)
        SectionState.Ready -> VaultroidCard(Modifier.fillMaxWidth()) {
            Icon(
                painterResource(VaultroidIcons.Wallet),
                contentDescription = null,
                modifier = Modifier.size(VaultroidSpacing.D48).align(Alignment.CenterHorizontally),
                tint = MaterialTheme.colorScheme.primary,
            )
            VaultroidState(stringResource(R.string.home_no_accounts), stringResource(R.string.home_no_accounts_message))
        }
        SectionState.Restricted, SectionState.Unavailable -> Failure(accounts = true, status, onRetry)
        SectionState.Invalidated, SectionState.Stale -> Unit
    }
}

@Composable
private fun HistoryHeader(state: HomeUiState, onRetry: () -> Unit, reduceMotion: Boolean, onViewAll: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D12)) {
        SectionTitle(history = true, onViewAll = onViewAll)
        when (state.historyState) {
            SectionState.Loading -> LoadingRows(accounts = false, reduceMotion = reduceMotion)
            SectionState.Ready -> if (state.transactions.isEmpty()) {
                VaultroidCard(Modifier.fillMaxWidth()) {
                    Illustration(DesignSystemR.drawable.ill_empty_transactions, Modifier.align(Alignment.CenterHorizontally))
                    VaultroidState(
                        stringResource(R.string.home_no_history),
                        stringResource(R.string.home_no_history_message),
                    )
                }
            }
            SectionState.Unavailable, SectionState.Restricted -> if (state.transactions.isEmpty()) {
                Failure(accounts = false, state.historyState, onRetry)
            } else {
                Notice(
                    stringResource(R.string.home_partial_history),
                    if (state.historyState == SectionState.Unavailable) onRetry else null,
                )
            }
            SectionState.Invalidated, SectionState.Stale -> Unit
        }
    }
}

@Composable
private fun Illustration(image: Int, modifier: Modifier) {
    Image(painterResource(image), contentDescription = null, modifier = modifier.size(96.dp))
}

@Composable
private fun Failure(accounts: Boolean, status: SectionState, onRetry: () -> Unit) {
    val restricted = status == SectionState.Restricted
    VaultroidCard(Modifier.fillMaxWidth()) {
        Illustration(DesignSystemR.drawable.ill_error, Modifier.align(Alignment.CenterHorizontally))
        VaultroidState(
            title = stringResource(if (accounts) R.string.home_accounts_unavailable else R.string.home_history_unavailable),
            message = stringResource(
                when {
                    restricted -> R.string.home_restricted
                    accounts -> R.string.home_accounts_error
                    else -> R.string.home_history_error
                },
            ),
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            action = if (restricted) null else stringResource(R.string.home_retry),
            onAction = onRetry,
        )
    }
}

@Composable
private fun Notice(message: String, onRetry: (() -> Unit)?) {
    VaultroidCard(Modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(VaultroidSpacing.D12)) {
            Icon(painterResource(VaultroidIcons.Warning), null, tint = VaultroidColors.Warning)
            Text(
                message,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        if (onRetry != null) {
            VaultroidButton(stringResource(R.string.home_retry), onRetry, Modifier.align(Alignment.End))
        }
    }
}

@Composable
private fun LoadingRows(accounts: Boolean, reduceMotion: Boolean) {
    val label = stringResource(if (accounts) R.string.home_loading_accounts else R.string.home_loading_transactions)
    Column(
        Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = label },
        verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D16),
    ) {
        if (accounts) {
            VaultroidSkeleton(Modifier.fillMaxWidth().height(128.dp), reduceMotion)
            Row(horizontalArrangement = Arrangement.spacedBy(VaultroidSpacing.D12)) {
                repeat(4) { VaultroidSkeleton(Modifier.weight(1f).height(64.dp), reduceMotion) }
            }
        }
        repeat(3) {
            Row(horizontalArrangement = Arrangement.spacedBy(VaultroidSpacing.D12)) {
                VaultroidSkeleton(Modifier.size(VaultroidSpacing.D48), reduceMotion)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D8)) {
                    VaultroidSkeleton(Modifier.fillMaxWidth(0.65f).height(VaultroidSpacing.D16), reduceMotion)
                    VaultroidSkeleton(Modifier.fillMaxWidth(0.4f).height(VaultroidSpacing.D12), reduceMotion)
                }
            }
        }
    }
}
