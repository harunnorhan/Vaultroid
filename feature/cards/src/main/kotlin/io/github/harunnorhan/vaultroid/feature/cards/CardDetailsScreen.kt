package io.github.harunnorhan.vaultroid.feature.cards

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidCard
import io.github.harunnorhan.vaultroid.core.designsystem.icon.VaultroidIcons
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidSpacing
import io.github.harunnorhan.vaultroid.core.financialui.formatBookingTime
import java.time.ZoneId

@Composable
internal fun CardDetailsScreen(card: CardUi, action: CardAction, split: Boolean) {
    // The overview already renders the selected face alongside these fields on wide windows.
    if (!split) CardFace(card, Modifier.widthIn(max = 340.dp))
    CardSummary(card, action)
    val locale = LocalConfiguration.current.locales[0]
    val zone = ZoneId.systemDefault()
    val updated = remember(card.updatedAt, locale, zone) { formatBookingTime(card.updatedAt, locale, zone) }
    VaultroidCard(Modifier.fillMaxWidth()) {
        DetailField(stringResource(R.string.cards_type), cardTypeLabel(card), first = true)
        if (split) DetailField(stringResource(R.string.cards_alias), card.alias)
        DetailField(stringResource(R.string.cards_account), card.accountLabel)
        DetailField(stringResource(R.string.cards_currency), card.currency.name)
        DetailField(stringResource(R.string.cards_updated), updated)
    }
}

@Composable
private fun DetailField(label: String, value: String, first: Boolean = false) {
    if (!first) {
        HorizontalDivider(Modifier.padding(vertical = VaultroidSpacing.D12), color = MaterialTheme.colorScheme.outlineVariant)
    }
    FlowRow(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label, Modifier.padding(end = VaultroidSpacing.D12), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
internal fun LinkedAccount(card: CardUi) {
    VaultroidCard(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
            horizontalArrangement = Arrangement.spacedBy(VaultroidSpacing.D16),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(VaultroidIcons.Account), null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D4)) {
                Text(
                    stringResource(R.string.cards_account), color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(card.accountLabel, Modifier.padding(end = VaultroidSpacing.D12), style = MaterialTheme.typography.titleMedium)
                    Text(card.currency.name, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}
