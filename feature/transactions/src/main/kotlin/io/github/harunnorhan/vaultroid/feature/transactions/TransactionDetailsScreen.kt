package io.github.harunnorhan.vaultroid.feature.transactions

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidCard
import io.github.harunnorhan.vaultroid.core.designsystem.icon.VaultroidIcons
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidColors
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidSpacing
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionDirection
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionStatus
import io.github.harunnorhan.vaultroid.core.financialui.Amount
import io.github.harunnorhan.vaultroid.core.financialui.TransactionRow
import io.github.harunnorhan.vaultroid.core.financialui.formatBookingDetails
import io.github.harunnorhan.vaultroid.core.financialui.iconRes
import io.github.harunnorhan.vaultroid.core.financialui.labelRes
import java.time.ZoneId

@Composable
internal fun TransactionDetailsScreen(
    state: TransactionDetailsUiState,
    zone: ZoneId,
    visible: Boolean,
    onAction: (TransactionsAction) -> Unit,
    reduceMotion: Boolean,
    modifier: Modifier,
) {
    key(state.item?.row?.key) {
        LazyColumn(
            modifier.fillMaxSize().testTag("transaction_details"),
            contentPadding = PaddingValues(vertical = VaultroidSpacing.D12),
            verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D16),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item("heading") { TransactionHeading(R.string.transactions_details, Modifier.fillMaxWidth()) }
            if (state.status != DetailStatus.Ready) {
                item("notice") {
                    when (state.status) {
                        DetailStatus.Loading -> TransactionLoading(reduceMotion, details = true)
                        DetailStatus.Unselected -> TransactionNotice(
                            VaultroidIcons.Receipt, R.string.transactions_select, R.string.transactions_select_hint,
                        )
                        DetailStatus.Unavailable -> TransactionNotice(
                            VaultroidIcons.Warning, R.string.transactions_details_missing, R.string.transactions_details_failure,
                            stringResource(R.string.transactions_retry),
                        ) { onAction(TransactionsAction.RetryDetails) }
                        DetailStatus.Missing, DetailStatus.Restricted -> TransactionNotice(
                            VaultroidIcons.Info, R.string.transactions_details_missing,
                            if (state.status == DetailStatus.Missing) R.string.transactions_details_missing_hint
                            else R.string.transactions_restricted_hint,
                        )
                        DetailStatus.Ready, DetailStatus.Invalidated -> Unit
                    }
                }
                return@LazyColumn
            }
            val entry = checkNotNull(state.item)
            item("header") { TransactionSummary(entry.row, visible) }
            item("metadata") { TransactionMetadata(entry, zone) }
            item("receipt") {
                Text(
                    stringResource(R.string.transactions_no_receipt),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun TransactionSummary(row: TransactionRow, visible: Boolean) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val large = maxWidth >= 280.dp * LocalDensity.current.fontScale
        Column(
            Modifier.fillMaxWidth().padding(vertical = VaultroidSpacing.D12),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D8),
        ) {
            Box(
                Modifier.size(VaultroidSpacing.D32 * 2).border(2.dp, colors.primary, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(row.category.iconRes()), null, Modifier.size(VaultroidSpacing.D32), tint = colors.primary)
            }
            Text(
                row.merchant?.takeUnless(String::isBlank) ?: stringResource(row.category.labelRes()),
                textAlign = TextAlign.Center, style = type.titleLarge,
            )
            Text(stringResource(row.direction.labelRes()), style = type.bodyMedium, color = colors.onSurfaceVariant)
            Amount(
                row.amount, visible,
                (if (large) type.displaySmall else type.headlineSmall).copy(textAlign = TextAlign.Center),
                modifier = Modifier.padding(top = VaultroidSpacing.D8).testTag("transaction_amount"),
                signed = true,
                color = if (visible && row.direction == TransactionDirection.Incoming) colors.primary else colors.onSurface,
            )
        }
    }
}

@Composable
private fun TransactionMetadata(entry: HistoryItem, zone: ZoneId) {
    val row = entry.row
    val locale = LocalConfiguration.current.locales[0]
    val instant = row.bookedAt
    val booking = if (instant == null) stringResource(R.string.transactions_no_booking)
    else remember(instant, locale, zone) { formatBookingDetails(instant, locale, zone) }
    VaultroidCard(Modifier.fillMaxWidth()) {
        MetadataRow(R.string.transactions_account, entry.account.displayLabel())
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        MetadataRow(R.string.transactions_category, stringResource(row.category.labelRes()))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        MetadataRow(R.string.transactions_date, booking)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        val (icon, color) = when (row.status) {
            TransactionStatus.Booked -> VaultroidIcons.Success to VaultroidColors.Success
            TransactionStatus.Pending -> VaultroidIcons.Pending to VaultroidColors.Warning
            TransactionStatus.Unknown -> VaultroidIcons.Info to MaterialTheme.colorScheme.onSurfaceVariant
        }
        Row(
            Modifier.fillMaxWidth().padding(top = VaultroidSpacing.D12)
                .background(color.copy(alpha = 0.07f), MaterialTheme.shapes.medium)
                .semantics(mergeDescendants = true) {}.padding(horizontal = VaultroidSpacing.D12),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(VaultroidSpacing.D12),
        ) {
            Icon(painterResource(icon), null, tint = color)
            MetadataRow(R.string.transactions_status, stringResource(row.status.labelRes()))
        }
    }
}

@Composable
private fun MetadataRow(label: Int, value: String) {
    val type = MaterialTheme.typography
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    BoxWithConstraints(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(vertical = VaultroidSpacing.D12),
    ) {
        if (maxWidth < 272.dp * LocalDensity.current.fontScale) {
            Column(verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D4)) {
                Text(stringResource(label), color = secondary, style = type.bodyMedium)
                Text(value, style = type.bodyLarge)
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(VaultroidSpacing.D12)) {
                Text(stringResource(label), Modifier.weight(0.4f), color = secondary, style = type.bodyMedium)
                Text(value, Modifier.weight(0.6f), textAlign = TextAlign.End, style = type.bodyLarge)
            }
        }
    }
}
