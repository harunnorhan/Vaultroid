package io.github.harunnorhan.vaultroid.core.financialui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected as isSelected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidCard
import io.github.harunnorhan.vaultroid.core.designsystem.icon.VaultroidIcons
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidColors
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidSpacing
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode
import io.github.harunnorhan.vaultroid.core.domain.banking.Money
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionCategory
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionDirection
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionStatus
import java.time.ZoneId

@Composable
fun Amount(
    money: Money,
    visible: Boolean,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface,
    signed: Boolean = false,
    description: String? = null,
) {
    val code = money.currency.name
    // Never compose the original text under a mask. Layout results and both semantics trees
    // must be free of financial amounts while amounts are hidden.
    if (visible) {
        val locale = LocalConfiguration.current.locales[0]
        val number = remember(money, locale, signed) { formatMoney(money, locale, signed) }
        Text(
            text = "$code $number",
            modifier = modifier.width(IntrinsicSize.Max).semantics { if (description != null) stateDescription = description },
            style = style,
            color = color,
        )
    } else {
        val mask = stringResource(R.string.financial_mask_description)
        Text(
            text = "$code ••••••",
            modifier = modifier.clearAndSetSemantics { contentDescription = "$code, $mask" },
            style = style,
            color = color,
        )
    }
}

@Composable
fun AccountCard(
    account: AccountRow,
    visible: Boolean,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.large
    val action = if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick)
    VaultroidCard(
        modifier.fillMaxWidth().clip(shape)
            .border(1.dp, if (selected) colors.primary else colors.outlineVariant, shape)
            .then(action).semantics(mergeDescendants = true) {
                if (selected) isSelected = true
            },
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val narrow = maxWidth < 244.dp * LocalDensity.current.fontScale + VaultroidSpacing.D32
            val labelStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium)
            Column(verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D8)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(VaultroidSpacing.D12),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CurrencyBadge(account.booked.currency)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D4)) {
                        Text(account.label, style = labelStyle)
                        if (!narrow) AccountBalances(account, visible)
                    }
                    if (selected || onClick != null) {
                        Icon(
                            painterResource(if (selected) VaultroidIcons.Check else VaultroidIcons.Forward),
                            contentDescription = null,
                            modifier = Modifier.size(VaultroidSpacing.D20),
                            tint = if (selected) colors.primary else colors.onSurfaceVariant,
                        )
                    }
                }
                // In a constrained row the amount needs the whole card width.
                if (narrow) AccountBalances(account, visible)
            }
        }
    }
}

@Composable
private fun CurrencyBadge(currency: CurrencyCode) {
    val symbol = when (currency) {
        CurrencyCode.TRY -> "₺"
        CurrencyCode.USD -> "$"
        CurrencyCode.EUR -> "€"
        CurrencyCode.JPY -> "¥"
        CurrencyCode.KWD -> null
    }
    val primary = MaterialTheme.colorScheme.primary
    Box(
        Modifier.size(VaultroidSpacing.D48).clearAndSetSemantics {}
            .background(primary.copy(alpha = 0.05f), CircleShape)
            .border(1.dp, primary.copy(alpha = 0.20f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (symbol != null && LocalDensity.current.fontScale <= 1.3f) {
            Text(symbol, style = MaterialTheme.typography.headlineSmall, color = primary)
        } else {
            Icon(painterResource(VaultroidIcons.Wallet), contentDescription = null, tint = primary)
        }
    }
}

@Composable
private fun AccountBalances(account: AccountRow, visible: Boolean) {
    Amount(
        account.booked,
        visible,
        MaterialTheme.typography.titleLarge,
        description = stringResource(R.string.financial_booked_amount),
    )
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    val style = MaterialTheme.typography.bodyMedium
    val available = account.available
    if (available == null) {
        Text(stringResource(R.string.financial_available_unknown), style = style, color = secondary)
    } else {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(VaultroidSpacing.D4)) {
            Text(stringResource(R.string.financial_available), style = style, color = secondary)
            Amount(available, visible, style, color = secondary)
        }
    }
}

fun TransactionDirection.labelRes() = when (this) {
    TransactionDirection.Incoming -> R.string.financial_incoming
    TransactionDirection.Outgoing -> R.string.financial_outgoing
    TransactionDirection.Neutral -> R.string.financial_neutral
}

fun TransactionCategory.labelRes() = when (this) {
    TransactionCategory.Transfer -> R.string.financial_transfer
    TransactionCategory.Fee -> R.string.financial_fee
    TransactionCategory.Purchase -> R.string.financial_purchase
    TransactionCategory.Unknown -> R.string.financial_uncategorized
}

fun TransactionStatus.labelRes() = when (this) {
    TransactionStatus.Booked -> R.string.financial_booked
    TransactionStatus.Pending -> R.string.financial_pending
    TransactionStatus.Unknown -> R.string.financial_unknown_status
}

fun TransactionCategory.iconRes() = when (this) {
    TransactionCategory.Purchase -> VaultroidIcons.Shopping
    TransactionCategory.Transfer -> VaultroidIcons.Transfer
    TransactionCategory.Fee -> VaultroidIcons.Receipt
    TransactionCategory.Unknown -> VaultroidIcons.Account
}

@Composable
fun TransactionItem(
    transaction: TransactionRow,
    visible: Boolean,
    modifier: Modifier = Modifier,
    accountLabel: String? = null,
    selected: Boolean = false,
    historyZone: ZoneId? = null,
    onClick: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val action = if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick)
    val history = historyZone != null
    Column(
        modifier.fillMaxWidth().then(action).semantics(mergeDescendants = true) {
            if (selected) isSelected = true
        },
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(bottom = VaultroidSpacing.D12)) {
            val stacked = maxWidth < 320.dp * LocalDensity.current.fontScale ||
                (history && visible && transaction.amount.minorUnits.toString().length > 10)
            Column(verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D8)) {
                Row(horizontalArrangement = Arrangement.spacedBy(VaultroidSpacing.D12)) {
                    val badge = if (history) {
                        Modifier.background(colors.primary.copy(alpha = 0.09f), CircleShape)
                    } else {
                        Modifier.background(colors.surface, MaterialTheme.shapes.medium)
                    }
                    Box(
                        Modifier.size(VaultroidSpacing.D48).then(badge)
                            .then(if (selected) Modifier.border(1.dp, colors.primary, CircleShape) else Modifier),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painterResource(transaction.category.iconRes()), contentDescription = null,
                            tint = if (history) colors.primary else colors.onSurface,
                        )
                    }
                    TransactionDetails(transaction, accountLabel, history, Modifier.weight(1f))
                    if (!stacked) TransactionAmount(transaction, visible, historyZone, Modifier.weight(0.85f))
                }
                if (stacked) {
                    TransactionAmount(transaction, visible, historyZone, Modifier.align(Alignment.End))
                }
            }
        }
        HorizontalDivider(color = if (selected) colors.primary else colors.outlineVariant)
    }
}

@Composable
private fun TransactionAmount(transaction: TransactionRow, visible: Boolean, historyZone: ZoneId?, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D4)) {
        Amount(
            money = transaction.amount,
            visible = visible,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End),
            color = if (visible && transaction.direction == TransactionDirection.Incoming) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            signed = true,
            description = stringResource(transaction.direction.labelRes()),
        )
        val instant = transaction.bookedAt
        if (historyZone != null && instant != null) {
            val locale = LocalConfiguration.current.locales[0]
            Text(
                remember(instant, locale, historyZone) { formatHistoryTime(instant, locale, historyZone) },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun TransactionDetails(transaction: TransactionRow, accountLabel: String?, history: Boolean, modifier: Modifier) {
    val category = stringResource(transaction.category.labelRes())
    val merchant = transaction.merchant?.takeIf { it.isNotBlank() }
    val detail = MaterialTheme.typography.labelSmall
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    Column(modifier, verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D4)) {
        Text(merchant ?: category, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(VaultroidSpacing.D8)) {
            if (merchant != null) Text(category, style = detail, color = secondary)
            Text(
                text = stringResource(transaction.status.labelRes()),
                style = detail,
                color = if (transaction.status == TransactionStatus.Booked) secondary else VaultroidColors.Warning,
            )
        }
        if (accountLabel != null) Text(accountLabel, style = detail, color = secondary)
        if (!history) transaction.bookedAt?.let { instant ->
            val locale = LocalConfiguration.current.locales[0]
            val zone = ZoneId.systemDefault()
            val date = remember(instant, locale, zone) { formatBookingTime(instant, locale, zone) }
            Text(date, style = detail, color = secondary)
        }
    }
}
