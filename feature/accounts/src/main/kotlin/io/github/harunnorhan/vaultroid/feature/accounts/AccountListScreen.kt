package io.github.harunnorhan.vaultroid.feature.accounts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidSpacing
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode
import io.github.harunnorhan.vaultroid.core.financialui.AccountCard
import io.github.harunnorhan.vaultroid.core.financialui.Amount
import io.github.harunnorhan.vaultroid.core.financialui.balanceWave

@Composable
internal fun AccountListScreen(
    state: AccountListUiState,
    selected: Long?,
    visible: Boolean,
    onAccount: (Long) -> Unit,
    onEmphasize: (CurrencyCode?) -> Unit,
    onRetry: () -> Unit,
    reduceMotion: Boolean,
    modifier: Modifier,
) {
    val ready = state.status == AccountsStatus.Ready
    LazyColumn(
        modifier.fillMaxSize().testTag("account_list"),
        contentPadding = PaddingValues(vertical = VaultroidSpacing.D12),
        verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D12),
    ) {
        item("title") {
            Text(
                stringResource(R.string.accounts_title), Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineSmall,
            )
        }
        if (!ready || state.accounts.isEmpty()) {
            item("notice") { SectionMessage(state.status, onRetry, reduceMotion) }
        }
        if (state.accounts.isEmpty() || (!ready && state.status != AccountsStatus.Stale)) return@LazyColumn
        item("summary") { BookedSummary(state, visible) }
        if (ready && state.totals.size > 1) {
            item("currencies") {
                FlowRow(
                    Modifier.fillMaxWidth().selectableGroup().padding(bottom = VaultroidSpacing.D4),
                    horizontalArrangement = Arrangement.spacedBy(VaultroidSpacing.D8),
                    verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D8),
                ) {
                    Choice(
                        stringResource(R.string.accounts_all), state.emphasized == null, { onEmphasize(null) },
                        summaryDescription = stringResource(R.string.accounts_all_summary),
                    )
                    state.totals.forEach { total ->
                        Choice(
                            total.currency.name, state.emphasized == total.currency, { onEmphasize(total.currency) },
                            summaryDescription = stringResource(R.string.accounts_summary, total.currency.name),
                        )
                    }
                }
            }
        }
        if (state.emphasized != null) {
            item("all_accounts") {
                Text(
                    stringResource(R.string.accounts_all_accounts), Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
        items(state.accounts, key = { it.key }) { account ->
            AccountCard(
                account, visible, Modifier.testTag("account_card"), selected = selected == account.key,
                onClick = if (ready) ({ onAccount(account.key) }) else null,
            )
        }
    }
}

@Composable
private fun BookedSummary(state: AccountListUiState, visible: Boolean) {
    val type = MaterialTheme.typography
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxWidth().balanceWave().padding(vertical = VaultroidSpacing.D12)) {
        val large = maxWidth >= 280.dp * LocalDensity.current.fontScale
        val emphasis = state.emphasized ?: state.totals.firstOrNull()?.currency
        Column(verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D8)) {
            Text(stringResource(R.string.accounts_booked_totals), style = type.bodyMedium, color = colors.onSurfaceVariant)
            state.totals.firstOrNull { it.currency == emphasis }?.let { total ->
                val amount = total.amount
                if (amount == null) {
                    Text(stringResource(R.string.accounts_total_unavailable, total.currency.name))
                } else {
                    Amount(amount, visible, if (large) type.displaySmall else type.headlineSmall)
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(VaultroidSpacing.D16),
                verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D8),
            ) {
                state.totals.filterNot { it.currency == emphasis }.forEach { total ->
                    val amount = total.amount
                    if (amount == null) {
                        Text(stringResource(R.string.accounts_total_unavailable, total.currency.name))
                    } else {
                        Amount(amount, visible, type.labelLarge, color = colors.primary)
                    }
                }
            }
        }
    }
}
