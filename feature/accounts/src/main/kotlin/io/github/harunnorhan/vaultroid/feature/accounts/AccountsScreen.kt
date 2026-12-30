package io.github.harunnorhan.vaultroid.feature.accounts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.harunnorhan.vaultroid.core.designsystem.icon.VaultroidIcons
import io.github.harunnorhan.vaultroid.core.designsystem.layout.VaultroidWidth
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidSpacing
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode
import io.github.harunnorhan.vaultroid.core.financialui.DemoBadge
import io.github.harunnorhan.vaultroid.core.financialui.VisibilityButton

@Composable
fun AccountsScreen(
    state: AccountsUiState,
    width: VaultroidWidth,
    details: Boolean,
    amountsVisible: Boolean,
    onBack: () -> Unit,
    onToggleAmounts: () -> Unit,
    onAccount: (Long) -> Unit,
    onEmphasize: (CurrencyCode?) -> Unit,
    onInformation: (Boolean) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    reduceMotion: Boolean = false,
    onViewAllTransactions: () -> Unit = {},
    onTransaction: (Long) -> Unit = {},
    onSend: () -> Unit = {},
) {
    if (state.list.status == AccountsStatus.Invalidated) return
    BoxWithConstraints(
        modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        // The app already consumed the rail and insets. Allow both panes to reflow before
        // falling back to the corresponding compact destination at larger text sizes.
        val gutter = if (width == VaultroidWidth.Compact) VaultroidSpacing.D16 else VaultroidSpacing.D24
        val gap = VaultroidSpacing.D24
        val body = minOf(maxWidth, 1160.dp) - gutter * 2 - gap
        // A stale list has no selectable rows. Avoid an impossible selection prompt or duplicate retries.
        val canSelect = state.list.status == AccountsStatus.Ready && state.list.accounts.isNotEmpty()
        val twoPanes = canSelect && width >= VaultroidWidth.Expanded &&
            body >= maxOf(672.dp, 508.dp * LocalDensity.current.fontScale)
        val section = Modifier.semantics { isTraversalGroup = true }
        Column(Modifier.widthIn(max = if (twoPanes) 1160.dp else 680.dp).fillMaxSize().padding(horizontal = gutter)) {
            Row(
                Modifier.fillMaxWidth().padding(vertical = VaultroidSpacing.D4),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onBack, Modifier.size(VaultroidSpacing.D48)) {
                    Icon(painterResource(VaultroidIcons.Back), stringResource(R.string.accounts_back))
                }
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End) { DemoBadge() }
                if (state.list.accounts.isNotEmpty()) {
                    VisibilityButton(amountsVisible, onToggleAmounts, Modifier.testTag("accounts_visibility"))
                }
            }
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                if (!details || twoPanes) {
                    AccountListScreen(
                        state.list, state.details.account?.key, amountsVisible, onAccount, onEmphasize, onRetry,
                        reduceMotion, section.weight(0.42f),
                    )
                }
                if (details || twoPanes) {
                    AccountDetailsScreen(
                        state.details, amountsVisible, onInformation, onRetry, onViewAllTransactions, onTransaction, onSend,
                        reduceMotion, section.weight(0.58f),
                    )
                }
            }
        }
    }
}
