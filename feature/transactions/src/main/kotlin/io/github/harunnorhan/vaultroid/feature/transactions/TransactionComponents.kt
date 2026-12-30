package io.github.harunnorhan.vaultroid.feature.transactions

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidCard
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidSkeleton
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidState
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidSpacing
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionDirection
import io.github.harunnorhan.vaultroid.core.financialui.labelRes

@Composable
internal fun HistoryAccountOption.displayLabel() =
    stringResource(R.string.transactions_account_label, label, currency.name)

@Composable
internal fun TransactionHeading(title: Int, modifier: Modifier = Modifier) {
    Text(
        stringResource(title),
        modifier.semantics { heading() },
        style = MaterialTheme.typography.headlineSmall,
    )
}

@Composable
internal fun DirectionSelector(
    selected: TransactionDirection?,
    onSelect: (TransactionDirection?) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.extraLarge
    val group = Modifier.fillMaxWidth().selectableGroup().background(colors.surface, shape)
        .border(1.dp, colors.outlineVariant, shape)
    val choices = listOf(null, TransactionDirection.Incoming, TransactionDirection.Outgoing)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        @Composable
        fun Option(direction: TransactionDirection?, modifier: Modifier) {
            val active = selected == direction
            Box(
                modifier.sizeIn(minWidth = VaultroidSpacing.D48, minHeight = VaultroidSpacing.D48)
                    .testTag("filter_direction_${direction?.name ?: "All"}")
                    .clip(shape).background(if (active) colors.primary else Color.Transparent)
                    .selectable(active, role = Role.RadioButton) { onSelect(direction) }
                    .padding(horizontal = VaultroidSpacing.D8, vertical = VaultroidSpacing.D4),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(direction?.labelRes() ?: R.string.transactions_all),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (active) colors.onPrimary else colors.onSurface,
                )
            }
        }
        if (maxWidth < 270.dp * LocalDensity.current.fontScale) {
            Column(group) { choices.forEach { Option(it, Modifier.fillMaxWidth()) } }
        } else {
            Row(group, verticalAlignment = Alignment.CenterVertically) {
                choices.forEach { Option(it, Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
internal fun TransactionNotice(
    icon: Int,
    title: Int,
    message: Int,
    action: String? = null,
    onAction: () -> Unit = {},
) {
    VaultroidCard(Modifier.fillMaxWidth()) {
        Icon(
            painterResource(icon), null, Modifier.align(Alignment.CenterHorizontally).size(VaultroidSpacing.D48),
            tint = MaterialTheme.colorScheme.primary,
        )
        VaultroidState(
            stringResource(title), stringResource(message),
            Modifier.semantics { liveRegion = LiveRegionMode.Polite }, action, onAction,
        )
    }
}

@Composable
internal fun TransactionLoading(reduceMotion: Boolean, details: Boolean = false) {
    val loading = stringResource(if (details) R.string.transactions_details_loading else R.string.transactions_loading)
    Column(
        Modifier.fillMaxWidth().clearAndSetSemantics {
            contentDescription = loading
            liveRegion = LiveRegionMode.Polite
        },
        verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D16),
    ) {
        if (details) VaultroidSkeleton(Modifier.fillMaxWidth().height(136.dp), reduceMotion)
        repeat(3) {
            Row(horizontalArrangement = Arrangement.spacedBy(VaultroidSpacing.D12)) {
                VaultroidSkeleton(Modifier.size(VaultroidSpacing.D48), reduceMotion)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D8)) {
                    VaultroidSkeleton(Modifier.fillMaxWidth(0.65f).height(VaultroidSpacing.D16), reduceMotion)
                    VaultroidSkeleton(Modifier.fillMaxWidth(0.4f).height(VaultroidSpacing.D12), reduceMotion)
                }
            }
        }
    }
}
