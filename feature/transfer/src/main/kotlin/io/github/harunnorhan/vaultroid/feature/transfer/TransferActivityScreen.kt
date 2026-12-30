package io.github.harunnorhan.vaultroid.feature.transfer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidCard
import io.github.harunnorhan.vaultroid.core.designsystem.icon.VaultroidIcons
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidColors
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidSpacing
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferStatus
import io.github.harunnorhan.vaultroid.core.financialui.Amount
import io.github.harunnorhan.vaultroid.core.financialui.formatBookingTime
import java.time.ZoneId

@Composable
internal fun TransferActivityScreen(
    state: TransferUiState.Activity,
    visible: Boolean,
    onAction: (TransferAction) -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    val palette = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    TransferTitle(R.string.transfer_activity)
    Text(stringResource(R.string.transfer_activity_detail), style = type.bodyMedium, color = palette.onSurfaceVariant)
    if (state.previous) SecondaryAction(R.string.transfer_previous) { onAction(TransferAction.Previous) }
    if (state.items.isEmpty()) TransferNotice(R.string.transfer_no_activity)
    state.items.forEach { row ->
        val (icon, tint) = when (row.status) {
            TransferStatus.Prepared -> VaultroidIcons.Pending to VaultroidColors.Warning
            TransferStatus.Rejected -> VaultroidIcons.Error to palette.error
            TransferStatus.Succeeded -> VaultroidIcons.Success to VaultroidColors.Success
        }
        VaultroidCard(
            Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).testTag("transfer_operation")
                .heightIn(min = VaultroidSpacing.D48)
                .clickable(role = Role.Button) { onAction(TransferAction.SelectOperation(row.key)) },
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(VaultroidSpacing.D12),
            ) {
                Icon(painterResource(icon), null, Modifier.size(VaultroidSpacing.D24), tint = tint)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D4)) {
                    Text(stringResource(row.status.label()), style = type.bodyLarge)
                    Amount(row.amount, visible, type.titleMedium)
                    Text(
                        formatBookingTime(row.createdAt, locale, ZoneId.systemDefault()),
                        style = type.bodyMedium, color = palette.onSurfaceVariant,
                    )
                }
                Icon(painterResource(VaultroidIcons.Forward), null, tint = palette.onSurfaceVariant)
            }
        }
    }
    if (state.more) SecondaryAction(R.string.transfer_next) { onAction(TransferAction.Next) }
}
