package io.github.harunnorhan.vaultroid.feature.accounts

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidCard
import io.github.harunnorhan.vaultroid.core.designsystem.icon.VaultroidIcons
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidSpacing
import io.github.harunnorhan.vaultroid.core.financialui.AccountRow
import io.github.harunnorhan.vaultroid.core.financialui.Amount
import io.github.harunnorhan.vaultroid.core.financialui.FinancialAction
import io.github.harunnorhan.vaultroid.core.financialui.FinancialActions
import io.github.harunnorhan.vaultroid.core.financialui.TransactionItem
import io.github.harunnorhan.vaultroid.core.financialui.balanceWave
import io.github.harunnorhan.vaultroid.core.financialui.formatBookingTime
import java.time.Instant
import java.time.ZoneId

@Composable
internal fun AccountDetailsScreen(
    state: AccountDetailsUiState,
    visible: Boolean,
    onInformation: (Boolean) -> Unit,
    onRetry: () -> Unit,
    onViewAllTransactions: () -> Unit,
    onTransaction: (Long) -> Unit,
    onSend: () -> Unit,
    reduceMotion: Boolean,
    modifier: Modifier,
) {
    val account = state.account
    key(account?.key) {
        LazyColumn(
            modifier.fillMaxSize().testTag("account_details"),
            contentPadding = PaddingValues(vertical = VaultroidSpacing.D12),
            verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D16),
        ) {
            if (state.status != AccountsStatus.Ready) {
                item("notice") { SectionMessage(state.status, onRetry, reduceMotion) }
            }
            if (account == null) return@LazyColumn
            item("overview") { AccountOverview(account, visible) }
            if (state.status == AccountsStatus.Stale) return@LazyColumn
            item("actions") {
                FinancialActions(
                    listOf(
                        FinancialAction(VaultroidIcons.Transfer, R.string.accounts_send, onSend),
                        FinancialAction(VaultroidIcons.Plus, R.string.accounts_deposit),
                        FinancialAction(VaultroidIcons.Share, R.string.accounts_share),
                        FinancialAction(VaultroidIcons.Settings, R.string.accounts_settings),
                    ),
                    stringResource(R.string.accounts_disabled),
                )
            }
            item("tabs") { DetailsTabs(state.showInformation, onInformation) }
            if (state.showInformation) {
                item("info") { AccountInformation(account, checkNotNull(state.updatedAt)) }
            } else {
                item("heading") {
                    FlowRow(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            stringResource(R.string.accounts_recent), Modifier.semantics { heading() },
                            style = MaterialTheme.typography.titleMedium,
                        )
                        TextButton(
                            onClick = onViewAllTransactions,
                            modifier = Modifier.heightIn(min = VaultroidSpacing.D48).testTag("accounts_view_all_transactions"),
                        ) {
                            Text(stringResource(R.string.accounts_view_all_transactions))
                        }
                    }
                }
                if (state.historyStatus != AccountsStatus.Ready || state.transactions.isEmpty()) {
                    item("history_state") { SectionMessage(state.historyStatus, onRetry, reduceMotion, history = true) }
                }
                items(state.transactions, key = { it.key }) { row ->
                    TransactionItem(
                        row, visible, Modifier.testTag("account_transaction"),
                        onClick = if (state.historyStatus == AccountsStatus.Ready) ({ onTransaction(row.key) }) else null,
                    )
                }
            }
        }
    }
}

@Composable
private fun AccountOverview(account: AccountRow, visible: Boolean) {
    val type = MaterialTheme.typography
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D8)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(VaultroidSpacing.D12),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(account.label, Modifier.semantics { heading() }, style = type.headlineSmall)
            Text(
                account.booked.currency.name,
                Modifier.background(colors.surface, MaterialTheme.shapes.small)
                    .padding(horizontal = VaultroidSpacing.D12, vertical = VaultroidSpacing.D4),
                style = type.labelLarge,
                color = colors.primary,
            )
        }
        BoxWithConstraints(Modifier.fillMaxWidth().balanceWave().padding(vertical = VaultroidSpacing.D12)) {
            val large = maxWidth >= 280.dp * LocalDensity.current.fontScale
            val available = account.available
            Column(verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D8)) {
                Text(
                    stringResource(if (available == null) R.string.accounts_booked else R.string.accounts_available),
                    style = type.bodyMedium, color = colors.onSurfaceVariant,
                )
                Amount(available ?: account.booked, visible, if (large) type.displaySmall else type.headlineSmall)
                if (available == null) {
                    Text(stringResource(R.string.accounts_unknown), style = type.bodyMedium, color = colors.onSurfaceVariant)
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(VaultroidSpacing.D8)) {
                        Text(stringResource(R.string.accounts_booked), style = type.bodyMedium, color = colors.onSurfaceVariant)
                        Amount(account.booked, visible, type.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailsTabs(information: Boolean, onInformation: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.extraLarge
    val background = Modifier.fillMaxWidth().selectableGroup().background(colors.surface, shape)
        .border(1.dp, colors.outlineVariant, shape)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth < 300.dp * LocalDensity.current.fontScale) {
            Column(background) {
                Choice(stringResource(R.string.accounts_transactions), !information, { onInformation(false) }, Modifier.fillMaxWidth())
                Choice(stringResource(R.string.accounts_information), information, { onInformation(true) }, Modifier.fillMaxWidth())
            }
        } else {
            Row(background, verticalAlignment = Alignment.CenterVertically) {
                Choice(stringResource(R.string.accounts_transactions), !information, { onInformation(false) }, Modifier.weight(0.44f))
                Choice(stringResource(R.string.accounts_information), information, { onInformation(true) }, Modifier.weight(0.56f))
            }
        }
    }
}

@Composable
private fun AccountInformation(account: AccountRow, updatedAt: Instant) {
    val locale = LocalConfiguration.current.locales[0]
    val zone = ZoneId.systemDefault()
    val timestamp = remember(updatedAt, locale, zone) { formatBookingTime(updatedAt, locale, zone) }
    VaultroidCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D16)) {
            InformationRow(stringResource(R.string.accounts_label), account.label)
            InformationRow(stringResource(R.string.accounts_currency), account.booked.currency.name)
            InformationRow(stringResource(R.string.accounts_updated), timestamp)
        }
    }
}

@Composable
private fun InformationRow(label: String, value: String) {
    Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D4)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}
