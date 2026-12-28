package io.github.harunnorhan.vaultroid.feature.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import io.github.harunnorhan.vaultroid.core.designsystem.R as DesignSystemR

@Composable
fun HomeScreen(
    state: HomeUiState,
    width: VaultroidWidth,
    onToggleAmounts: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    reduceMotion: Boolean = false,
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
            item("actions") { QuickActions() }
            if (twoColumns && showHistory) {
                // Use one vertical scroll owner. Both sections follow the same TalkBack order as the phone.
                item("sections") {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(VaultroidSpacing.D24)) {
                        val pane = Modifier.weight(1f).semantics { isTraversalGroup = true }
                        Column(pane, verticalArrangement = gaps) {
                            AccountsTitle()
                            state.accounts.forEach { key(it.key) { AccountCard(it, state.amountsVisible) } }
                        }
                        Column(pane, verticalArrangement = gaps) {
                            HistoryHeader(state, onRetry, reduceMotion)
                            state.transactions.forEach { key(it.key) { TransactionItem(it, state.amountsVisible) } }
                        }
                    }
                }
            } else {
                item("accounts") { AccountsTitle() }
                items(state.accounts, key = { "account-${it.key}" }) { AccountCard(it, state.amountsVisible) }
                if (showHistory) {
                    item("history") { HistoryHeader(state, onRetry, reduceMotion) }
                    items(state.transactions, key = { "transaction-${it.key}" }) {
                        TransactionItem(it, state.amountsVisible)
                    }
                }
            }
        }
    }
}

@Composable
private fun AccountsTitle() {
    Text(
        stringResource(R.string.home_accounts),
        modifier = Modifier.testTag("home_accounts").semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
    )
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
private fun HistoryHeader(state: HomeUiState, onRetry: () -> Unit, reduceMotion: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D12)) {
        Text(
            stringResource(R.string.home_transactions),
            modifier = Modifier.testTag("home_transactions").semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
        )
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
