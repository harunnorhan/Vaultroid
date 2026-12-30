package io.github.harunnorhan.vaultroid.feature.transfer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidButton
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidCard
import io.github.harunnorhan.vaultroid.core.designsystem.icon.VaultroidIcons
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidSpacing
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferFailure
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferStatus
import io.github.harunnorhan.vaultroid.core.financialui.Amount

internal fun TransferFailure.message() = when (this) {
    TransferFailure.InvalidAmount -> R.string.transfer_invalid_amount
    TransferFailure.UnsupportedPrecision -> R.string.transfer_precision
    TransferFailure.SameAccount -> R.string.transfer_same_account
    TransferFailure.CurrencyMismatch -> R.string.transfer_currency
    TransferFailure.MissingAccount, TransferFailure.UnauthorizedAccount -> R.string.transfer_missing_account
    TransferFailure.UnknownAvailableBalance -> R.string.transfer_unknown_available
    TransferFailure.InsufficientBookedFunds -> R.string.transfer_insufficient_booked
    TransferFailure.InsufficientAvailableFunds -> R.string.transfer_insufficient_available
    TransferFailure.ArithmeticOverflow -> R.string.transfer_overflow
    TransferFailure.IdempotencyConflict -> R.string.transfer_conflict
    TransferFailure.StorageFailure, TransferFailure.UncertainOutcome -> R.string.transfer_uncertain_detail
}

internal fun TransferStatus.label() = when (this) {
    TransferStatus.Prepared -> R.string.transfer_prepared
    TransferStatus.Succeeded -> R.string.transfer_succeeded
    TransferStatus.Rejected -> R.string.transfer_rejected
}

@Composable
internal fun TransferTitle(label: Int) {
    Text(
        stringResource(label), Modifier.semantics { heading() },
        style = MaterialTheme.typography.headlineSmall,
    )
}

@Composable
internal fun TransferNotice(message: Int, error: Boolean = false) {
    val palette = MaterialTheme.colorScheme
    VaultroidCard(Modifier.fillMaxWidth()) {
        Row(
            Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(VaultroidSpacing.D12),
        ) {
            Icon(
                painterResource(if (error) VaultroidIcons.Error else VaultroidIcons.Info), null,
                Modifier.size(VaultroidSpacing.D24), tint = if (error) palette.error else palette.primary,
            )
            Text(stringResource(message), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
internal fun SecondaryAction(label: Int, onClick: () -> Unit) {
    OutlinedButton(
        onClick, modifier = Modifier.fillMaxWidth().heightIn(min = VaultroidSpacing.D48),
        shape = CircleShape, border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurfaceVariant),
    ) {
        Text(stringResource(label), color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
internal fun RevealAmounts(onAction: (TransferAction) -> Unit) {
    VaultroidButton(
        stringResource(R.string.transfer_show), { onAction(TransferAction.Toggle) },
        Modifier.fillMaxWidth(), trailingIcon = { Icon(painterResource(VaultroidIcons.Eye), null) },
    )
}

@Composable
internal fun DetailRow(label: Int, content: @Composable () -> Unit) {
    val palette = MaterialTheme.colorScheme
    BoxWithConstraints(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
    ) {
        val name: @Composable () -> Unit = {
            Text(stringResource(label), style = MaterialTheme.typography.bodyMedium, color = palette.onSurfaceVariant)
        }
        if (maxWidth < 280.dp * LocalDensity.current.fontScale) {
            Column(verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D4)) {
                name()
                content()
            }
        } else {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(VaultroidSpacing.D12),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                name()
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) { content() }
            }
        }
    }
}

@Composable
internal fun TransferSummaryRows(summary: TransferSummary, visible: Boolean) {
    val palette = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    DetailRow(R.string.transfer_from) { Text(summary.source) }
    HorizontalDivider(color = palette.outlineVariant)
    DetailRow(R.string.transfer_to) { Text(summary.destination) }
    HorizontalDivider(color = palette.outlineVariant)
    DetailRow(R.string.transfer_amount) { Amount(summary.amount, visible, type.bodyLarge) }
    HorizontalDivider(color = palette.outlineVariant)
    DetailRow(R.string.transfer_fee) { Amount(summary.fee, visible, type.bodyLarge) }
    HorizontalDivider(color = palette.outlineVariant)
    DetailRow(R.string.transfer_total) {
        Amount(summary.amount, visible, type.bodyLarge.copy(fontWeight = FontWeight.Bold), color = palette.primary)
    }
}
