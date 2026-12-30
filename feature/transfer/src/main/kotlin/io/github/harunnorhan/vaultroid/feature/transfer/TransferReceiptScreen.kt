package io.github.harunnorhan.vaultroid.feature.transfer

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidButton
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidCard
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidWordmark
import io.github.harunnorhan.vaultroid.core.designsystem.icon.VaultroidIcons
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidColors
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidSpacing
import io.github.harunnorhan.vaultroid.core.financialui.balanceWave
import io.github.harunnorhan.vaultroid.core.financialui.formatBookingDetails
import java.time.ZoneId

@Composable
internal fun TransferReceiptScreen(
    state: TransferUiState.Receipt,
    visible: Boolean,
    onAction: (TransferAction) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val locale = LocalConfiguration.current.locales[0]
    TransferTitle(R.string.transfer_receipt)
    VaultroidCard(Modifier.fillMaxWidth().border(1.dp, colors.primary, MaterialTheme.shapes.large)) {
        Column(verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D12)) {
            Column(Modifier.fillMaxWidth().balanceWave(), verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D8)) {
                VaultroidWordmark(stringResource(R.string.transfer_brand), Modifier.width(136.dp))
                Text(stringResource(R.string.transfer_simulation), style = MaterialTheme.typography.bodyMedium)
            }
            HorizontalDivider(color = colors.outlineVariant)
            DetailRow(R.string.transfer_status) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(VaultroidSpacing.D8),
                ) {
                    Icon(
                        painterResource(VaultroidIcons.Success), null, Modifier.size(VaultroidSpacing.D20),
                        tint = VaultroidColors.Success,
                    )
                    Text(stringResource(R.string.transfer_succeeded))
                }
            }
            HorizontalDivider(color = colors.outlineVariant)
            TransferSummaryRows(state.summary, visible)
            HorizontalDivider(color = colors.outlineVariant)
            DetailRow(R.string.transfer_completed) {
                Text(formatBookingDetails(state.completedAt, locale, ZoneId.systemDefault()), style = MaterialTheme.typography.bodyMedium)
            }
            HorizontalDivider(color = colors.outlineVariant)
            DetailRow(R.string.transfer_reference) { Text(state.reference, style = MaterialTheme.typography.bodyMedium) }
        }
    }
    VaultroidButton(stringResource(R.string.transfer_done), { onAction(TransferAction.Done) }, Modifier.fillMaxWidth())
}
