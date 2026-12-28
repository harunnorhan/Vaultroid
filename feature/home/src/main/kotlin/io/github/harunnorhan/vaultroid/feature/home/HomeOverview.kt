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
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidWordmark
import io.github.harunnorhan.vaultroid.core.designsystem.icon.VaultroidIcons
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidSpacing
import io.github.harunnorhan.vaultroid.core.designsystem.R as DesignSystemR

@Composable
internal fun WelcomeHeader() {
    val palette = MaterialTheme.colorScheme
    val wave = painterResource(DesignSystemR.drawable.bg_balance_wave)
    Box(
        Modifier.fillMaxWidth().drawBehind {
            // Anchor the rising crest of the 2:1 artwork beside the greeting at every width.
            val width = minOf(size.width * 1.18f, size.height * 5f)
            clipRect {
                translate(size.width - width * 0.49f, size.height - width * 0.42f) {
                    with(wave) { draw(Size(width, width / 2)) }
                }
                drawRect(
                    Brush.horizontalGradient(
                        colors = listOf(palette.background, Color.Transparent),
                        startX = size.width - width * 0.38f,
                        endX = size.width - width * 0.12f,
                    ),
                )
            }
        },
    ) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D16)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                VaultroidWordmark(stringResource(R.string.home_brand), Modifier.width(136.dp))
                Row(
                    Modifier.background(palette.primary.copy(alpha = 0.09f), CircleShape)
                        .border(1.dp, palette.primary.copy(alpha = 0.32f), CircleShape)
                        .padding(horizontal = VaultroidSpacing.D12, vertical = VaultroidSpacing.D4),
                    horizontalArrangement = Arrangement.spacedBy(VaultroidSpacing.D8),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(VaultroidSpacing.D8).background(palette.primary, CircleShape))
                    Text(
                        stringResource(R.string.home_demo),
                        modifier = Modifier.testTag("home_demo"),
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.primary,
                    )
                }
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
    val visibility = stringResource(if (visible) R.string.home_visible else R.string.home_hidden)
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
                IconButton(
                    onClick = onToggle,
                    modifier = Modifier.size(VaultroidSpacing.D48).testTag("home_visibility")
                        .semantics { stateDescription = visibility },
                ) {
                    Icon(
                        painterResource(if (visible) VaultroidIcons.Eye else VaultroidIcons.EyeOff),
                        stringResource(if (visible) R.string.home_hide else R.string.home_show),
                    )
                }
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
    if (total.amount == null) {
        Text(stringResource(R.string.home_balance_unavailable, total.currency.name), style = MaterialTheme.typography.bodyLarge)
    } else {
        Amount(total.amount, visible, style, color = color)
    }
}

private val shortcuts = listOf(
    VaultroidIcons.Transfer to R.string.home_transfer,
    VaultroidIcons.Bill to R.string.home_payment,
    VaultroidIcons.Qr to R.string.home_qr,
    VaultroidIcons.More to R.string.home_more,
)

@Composable
internal fun QuickActions() {
    val reason = stringResource(R.string.home_actions_disabled)
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.large
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (maxWidth < 268.dp * LocalDensity.current.fontScale) 2 else 4
        val wide = maxWidth >= 600.dp
        val tile = Modifier.background(colors.surface, shape).border(1.dp, colors.outlineVariant, shape)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D12),
        ) {
            shortcuts.chunked(columns).forEach { actions ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(VaultroidSpacing.D8)) {
                    actions.forEach { (icon, label) ->
                        Column(
                            Modifier.weight(1f).sizeIn(minHeight = VaultroidSpacing.D48)
                                .then(if (wide) tile.padding(VaultroidSpacing.D12) else Modifier)
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    disabled()
                                    stateDescription = reason
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D8),
                        ) {
                            Box(
                                if (wide) Modifier else Modifier.size(60.dp, 56.dp).then(tile),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(painterResource(icon), null, tint = colors.primary.copy(alpha = 0.72f))
                            }
                            Text(
                                stringResource(label),
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            Text(
                reason,
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.Center,
            )
            HorizontalDivider(color = colors.outlineVariant)
        }
    }
}
