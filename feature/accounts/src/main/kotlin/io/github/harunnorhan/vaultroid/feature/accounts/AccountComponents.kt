package io.github.harunnorhan.vaultroid.feature.accounts

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidButton
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidCard
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidSkeleton
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidState
import io.github.harunnorhan.vaultroid.core.designsystem.icon.VaultroidIcons
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidSpacing

@Composable
internal fun Choice(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    summaryDescription: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    val summary = summaryDescription != null
    val shape = if (summary) CircleShape else MaterialTheme.shapes.extraLarge
    val surface = if (selected) colors.primary else colors.surface
    Column(
        modifier.sizeIn(minWidth = VaultroidSpacing.D48, minHeight = VaultroidSpacing.D48)
            .clip(shape).background(surface)
            .then(if (summary && !selected) Modifier.border(1.dp, colors.outline, shape) else Modifier)
            .selectable(selected, role = if (summary) Role.RadioButton else Role.Tab, onClick = onClick)
            .semantics { if (summaryDescription != null) contentDescription = summaryDescription }
            .padding(horizontal = VaultroidSpacing.D12, vertical = VaultroidSpacing.D8),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) colors.onPrimary else colors.onSurface,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
internal fun SectionMessage(
    status: AccountsStatus,
    onRetry: () -> Unit,
    reduceMotion: Boolean,
    history: Boolean = false,
) {
    val live = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    when (status) {
        AccountsStatus.Loading -> {
            val label = stringResource(if (history) R.string.accounts_history_loading else R.string.accounts_loading)
            Column(
                Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = label },
                verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D12),
            ) {
                if (!history) VaultroidSkeleton(Modifier.fillMaxWidth().height(124.dp), reduceMotion)
                repeat(3) { VaultroidSkeleton(Modifier.fillMaxWidth().height(76.dp), reduceMotion) }
            }
        }
        AccountsStatus.Stale -> VaultroidCard(Modifier.fillMaxWidth()) {
            Text(
                stringResource(if (history) R.string.accounts_history_stale else R.string.accounts_stale),
                live,
                style = MaterialTheme.typography.bodyMedium,
            )
            VaultroidButton(stringResource(R.string.accounts_retry), onRetry, Modifier.align(Alignment.End))
        }
        AccountsStatus.Invalidated -> Unit
        else -> {
            val (title, message) = when (status) {
                AccountsStatus.Ready -> if (history) {
                    R.string.accounts_empty_history to R.string.accounts_empty_history_hint
                } else {
                    R.string.accounts_empty to R.string.accounts_empty_hint
                }
                AccountsStatus.Unselected -> R.string.accounts_unselected to R.string.accounts_unselected_hint
                AccountsStatus.Missing -> R.string.accounts_missing to R.string.accounts_missing_hint
                else -> (if (history) R.string.accounts_history_error else R.string.accounts_error) to
                    (if (status == AccountsStatus.Restricted) R.string.accounts_restricted_hint else R.string.accounts_error_hint)
            }
            val icon = when (status) {
                AccountsStatus.Ready, AccountsStatus.Unselected -> if (history) VaultroidIcons.Receipt else VaultroidIcons.Wallet
                else -> VaultroidIcons.Warning
            }
            VaultroidCard(Modifier.fillMaxWidth()) {
                Icon(
                    painterResource(icon), null, Modifier.size(VaultroidSpacing.D48).align(Alignment.CenterHorizontally),
                    tint = MaterialTheme.colorScheme.primary,
                )
                VaultroidState(
                    stringResource(title), stringResource(message), live,
                    action = if (status == AccountsStatus.Unavailable) stringResource(R.string.accounts_retry) else null,
                    onAction = onRetry,
                )
            }
        }
    }
}
