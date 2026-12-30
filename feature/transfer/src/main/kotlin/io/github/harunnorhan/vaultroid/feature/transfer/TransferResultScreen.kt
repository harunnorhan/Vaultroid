package io.github.harunnorhan.vaultroid.feature.transfer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidButton
import io.github.harunnorhan.vaultroid.core.designsystem.icon.VaultroidIcons
import io.github.harunnorhan.vaultroid.core.designsystem.motion.VaultroidResultMark
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidColors
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidSpacing
import io.github.harunnorhan.vaultroid.core.financialui.Amount

@Composable
internal fun TransferResultScreen(state: TransferUiState, visible: Boolean, onAction: (TransferAction) -> Unit) {
    val (title, message) = when (state) {
        is TransferUiState.Success -> R.string.transfer_success to R.string.transfer_success_detail
        is TransferUiState.Rejected -> R.string.transfer_rejected_title to state.reason.message()
        TransferUiState.Submitting -> R.string.transfer_submitting to R.string.transfer_submitting_detail
        TransferUiState.Prepared -> R.string.transfer_prepared to R.string.transfer_prepared_detail
        TransferUiState.Uncertain -> R.string.transfer_uncertain to R.string.transfer_uncertain_detail
        else -> return
    }
    val type = MaterialTheme.typography
    Column(
        Modifier.fillMaxWidth().padding(vertical = VaultroidSpacing.D32),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D16),
    ) {
        if (state is TransferUiState.Success || state is TransferUiState.Rejected) {
            VaultroidResultMark(success = state is TransferUiState.Success, reduceMotion = false)
        } else {
            val unknown = state == TransferUiState.Uncertain
            Icon(
                painterResource(if (unknown) VaultroidIcons.Warning else VaultroidIcons.Pending), null,
                Modifier.size(VaultroidSpacing.D48),
                tint = if (unknown) VaultroidColors.Warning else MaterialTheme.colorScheme.primary,
            )
        }
        Text(
            stringResource(title), Modifier.semantics { heading(); liveRegion = LiveRegionMode.Polite },
            textAlign = TextAlign.Center, style = type.headlineSmall,
        )
        if (state is TransferUiState.Success) {
            Amount(state.amount, visible, type.displaySmall.copy(textAlign = TextAlign.Center))
        }
        Text(
            stringResource(message), Modifier.padding(bottom = VaultroidSpacing.D16), textAlign = TextAlign.Center,
            style = type.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        when (state) {
            TransferUiState.Submitting -> VaultroidButton(
                stringResource(R.string.transfer_submitting), {}, Modifier.fillMaxWidth(), loading = true,
            )
            TransferUiState.Uncertain -> VaultroidButton(
                stringResource(R.string.transfer_check), { onAction(TransferAction.Retry) }, Modifier.fillMaxWidth(),
            )
            TransferUiState.Prepared -> VaultroidButton(
                stringResource(R.string.transfer_prepared_review), { onAction(TransferAction.OpenPrepared) },
                Modifier.fillMaxWidth(),
            )
            is TransferUiState.Success -> VaultroidButton(
                stringResource(R.string.transfer_receipt_action), { onAction(TransferAction.Receipt) },
                Modifier.fillMaxWidth(), trailingIcon = { Icon(painterResource(VaultroidIcons.Receipt), null) },
            )
            else -> Unit
        }
        if (state != TransferUiState.Submitting) {
            SecondaryAction(R.string.transfer_done) { onAction(TransferAction.Done) }
        }
    }
}
