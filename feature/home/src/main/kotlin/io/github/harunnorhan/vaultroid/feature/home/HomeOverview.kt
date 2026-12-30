package io.github.harunnorhan.vaultroid.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidWordmark
import io.github.harunnorhan.vaultroid.core.designsystem.icon.VaultroidIcons
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidSpacing
import io.github.harunnorhan.vaultroid.core.financialui.Amount
import io.github.harunnorhan.vaultroid.core.financialui.BalanceTotal
import io.github.harunnorhan.vaultroid.core.financialui.DemoBadge
import io.github.harunnorhan.vaultroid.core.financialui.FinancialAction
import io.github.harunnorhan.vaultroid.core.financialui.FinancialActions
import io.github.harunnorhan.vaultroid.core.financialui.VisibilityButton
import io.github.harunnorhan.vaultroid.core.financialui.balanceWave

@Composable
internal fun WelcomeHeader() {
    val palette = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth().balanceWave()) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D16)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                VaultroidWordmark(stringResource(R.string.home_brand), Modifier.width(136.dp))
                DemoBadge(Modifier.testTag("home_demo"))
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(VaultroidSpacing.D8),
            ) {
                Text(
                    stringResource(R.string.home_welcome),
                    modifier = Modifier.testTag("home_welcome").semantics { heading() },
                    style = MaterialTheme.typography.headlineSmall,
                )
                Text("👋", Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.titleLarge)
            }
            Box(Modifier.size(VaultroidSpacing.D32, VaultroidSpacing.D4).background(palette.primary, CircleShape))
        }
    }
}

@Composable
internal fun BalanceOverview(totals: List<BalanceTotal>, visible: Boolean, onToggle: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.large
    BoxWithConstraints(
        Modifier.fillMaxWidth().clip(shape)
            .background(Brush.linearGradient(listOf(colors.surfaceVariant, colors.background)))
            .border(1.dp, colors.primary, shape),
    ) {
        val scale = LocalDensity.current.fontScale
        val wide = maxWidth >= 680.dp * scale
        // Keep the concentric arcs outside the text area, even with 200% text.
        val corner = if (maxWidth < 280.dp * scale) VaultroidSpacing.D48 else 80.dp
        Column(
            Modifier.fillMaxWidth().drawBehind {
                val center = Offset(size.width, size.height)
                val outer = corner.toPx()
                drawCircle(
                    Brush.radialGradient(listOf(colors.primary.copy(alpha = 0.14f), Color.Transparent), center, outer),
                    radius = outer,
                    center = center,
                )
                repeat(4) { index ->
                    drawCircle(colors.primary, outer * (1f - index * 0.21f), center, style = Stroke(3.dp.toPx()))
                }
            }.padding(start = VaultroidSpacing.D16, end = corner, top = VaultroidSpacing.D4, bottom = VaultroidSpacing.D16),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.home_balances),
                    modifier = Modifier.weight(1f, fill = false),
                    style = MaterialTheme.typography.bodyMedium,
                )
                VisibilityButton(visible, onToggle, Modifier.testTag("home_visibility"))
            }
            val primaryStyle = if (this@BoxWithConstraints.maxWidth < 260.dp * scale) {
                MaterialTheme.typography.headlineSmall
            } else {
                MaterialTheme.typography.displaySmall
            }
            if (wide) {
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(VaultroidSpacing.D48),
                    verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D8),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    totals.forEachIndexed { index, total ->
                        BalanceFigure(total, visible, if (index == 0) primaryStyle else MaterialTheme.typography.headlineSmall)
                    }
                }
            } else {
                totals.firstOrNull()?.let { BalanceFigure(it, visible, primaryStyle) }
                if (totals.size > 1) {
                    Spacer(Modifier.height(VaultroidSpacing.D12))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(VaultroidSpacing.D16),
                        verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D8),
                    ) {
                        totals.drop(1).forEach {
                            BalanceFigure(
                                it,
                                visible,
                                MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                colors.primary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BalanceFigure(
    total: BalanceTotal,
    visible: Boolean,
    style: TextStyle,
    color: Color = MaterialTheme.colorScheme.onSurface,
) {
    val amount = total.amount
    if (amount == null) {
        Text(stringResource(R.string.home_balance_unavailable, total.currency.name), style = MaterialTheme.typography.bodyLarge)
    } else {
        Amount(amount, visible, style, color = color)
    }
}

@Composable
internal fun QuickActions(onTransfer: (() -> Unit)?) {
    FinancialActions(
        listOf(
            FinancialAction(VaultroidIcons.Transfer, R.string.home_transfer, onTransfer),
            FinancialAction(VaultroidIcons.Bill, R.string.home_payment),
            FinancialAction(VaultroidIcons.Qr, R.string.home_qr),
            FinancialAction(VaultroidIcons.More, R.string.home_more),
        ),
        stringResource(if (onTransfer == null) R.string.home_actions_stale else R.string.home_actions_disabled),
    )
}
