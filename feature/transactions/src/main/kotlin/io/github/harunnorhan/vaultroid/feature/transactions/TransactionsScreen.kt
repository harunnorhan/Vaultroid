package io.github.harunnorhan.vaultroid.feature.transactions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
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
import io.github.harunnorhan.vaultroid.core.financialui.DemoBadge
import io.github.harunnorhan.vaultroid.core.financialui.VisibilityButton

@Composable
fun TransactionsScreen(
    state: TransactionsUiState,
    width: VaultroidWidth,
    amountsVisible: Boolean,
    onAction: (TransactionsAction) -> Unit,
    modifier: Modifier = Modifier,
    reduceMotion: Boolean = false,
    historyListState: LazyListState = rememberLazyListState(),
) {
    if (state.history.status == HistoryStatus.Invalidated || state.details.status == DetailStatus.Invalidated) return
    // Text fields and the calendar have their own saveable state. All financial inputs live only in this grant.
    CompositionLocalProvider(LocalSaveableStateRegistry provides null) {
        BoxWithConstraints(
            modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).imePadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            val editing = state.history.draft != null
            val gutter = if (width == VaultroidWidth.Compact) VaultroidSpacing.D16 else VaultroidSpacing.D24
            val gap = VaultroidSpacing.D24
            // maxWidth is the content left after the shell has placed its rail and applied insets.
            val body = minOf(maxWidth, 1160.dp) - gutter * 2 - gap
            val split = !state.direct && !editing && width >= VaultroidWidth.Expanded &&
                body >= maxOf(672.dp, 508.dp * LocalDensity.current.fontScale)
            Column(
                Modifier.widthIn(max = if (split) 1160.dp else 680.dp).fillMaxSize().padding(horizontal = gutter),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(vertical = VaultroidSpacing.D4),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton({ onAction(TransactionsAction.Back) }, Modifier.size(VaultroidSpacing.D48)) {
                        Icon(painterResource(VaultroidIcons.Back), stringResource(R.string.transactions_back))
                    }
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End) { DemoBadge() }
                    VisibilityButton(
                        amountsVisible, { onAction(TransactionsAction.ToggleAmounts) },
                        Modifier.testTag("transactions_visibility"),
                    )
                }
                if (editing) {
                    TransactionFilters(state.history, onAction)
                } else {
                    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                        val pane = Modifier.semantics { isTraversalGroup = true }
                        if (split || !state.showDetails && !state.direct) {
                            TransactionHistoryScreen(
                                state.history, state.details.item?.row?.key, amountsVisible, onAction,
                                reduceMotion, historyListState, pane.weight(1f),
                            )
                        }
                        if (split || state.showDetails || state.direct) {
                            TransactionDetailsScreen(
                                state.details, state.history.zone, amountsVisible, onAction, reduceMotion,
                                pane.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}
