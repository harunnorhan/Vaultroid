package io.github.harunnorhan.vaultroid.core.financialui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.harunnorhan.vaultroid.core.designsystem.icon.VaultroidIcons
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidSpacing
import io.github.harunnorhan.vaultroid.core.designsystem.R as DesignSystemR

@Composable
fun Modifier.balanceWave(): Modifier {
    val palette = MaterialTheme.colorScheme
    val wave = painterResource(DesignSystemR.drawable.bg_balance_wave)
    return drawBehind {
        // Keep the rising crest of the 2:1 artwork at the right edge of the header.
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
    }
}

@Composable
fun DemoBadge(modifier: Modifier = Modifier) {
    val palette = MaterialTheme.colorScheme
    Row(
        modifier.background(palette.primary.copy(alpha = 0.09f), CircleShape)
            .border(1.dp, palette.primary.copy(alpha = 0.32f), CircleShape)
            .padding(horizontal = VaultroidSpacing.D12, vertical = VaultroidSpacing.D4),
        horizontalArrangement = Arrangement.spacedBy(VaultroidSpacing.D8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(VaultroidSpacing.D8).background(palette.primary, CircleShape))
        Text(
            stringResource(R.string.financial_demo),
            style = MaterialTheme.typography.labelLarge,
            color = palette.primary,
        )
    }
}

@Composable
fun VisibilityButton(visible: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val visibility = stringResource(if (visible) R.string.financial_visible else R.string.financial_hidden)
    IconButton(
        onClick = onToggle,
        modifier = modifier.size(VaultroidSpacing.D48)
            .semantics { stateDescription = visibility },
    ) {
        Icon(
            painterResource(if (visible) VaultroidIcons.Eye else VaultroidIcons.EyeOff),
            stringResource(if (visible) R.string.financial_hide else R.string.financial_show),
        )
    }
}

class FinancialAction(val icon: Int, val label: Int, val onClick: (() -> Unit)? = null)

@Composable
fun FinancialActions(actions: List<FinancialAction>, reason: String) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.large
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (maxWidth < 268.dp * LocalDensity.current.fontScale) 2 else 4
        val wide = maxWidth >= 600.dp
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D12),
        ) {
            actions.chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(VaultroidSpacing.D8)) {
                    row.forEach { action ->
                        val enabled = action.onClick != null
                        val tile = Modifier.background(colors.surface, shape)
                            .border(1.dp, if (enabled) colors.primary else colors.outlineVariant, shape)
                        val interaction = action.onClick?.let { Modifier.clickable(role = Role.Button, onClick = it) }
                            ?: Modifier.semantics(mergeDescendants = true) {
                                role = Role.Button
                                disabled()
                                stateDescription = reason
                            }
                        Column(
                            Modifier.weight(1f).then(interaction)
                                .sizeIn(minWidth = VaultroidSpacing.D48, minHeight = VaultroidSpacing.D48)
                                .then(if (wide) tile.padding(VaultroidSpacing.D12) else Modifier),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D8),
                        ) {
                            Box(
                                if (wide) Modifier else Modifier.size(60.dp, 56.dp).then(tile),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(painterResource(action.icon), null, tint = colors.primary.copy(alpha = if (enabled) 1f else 0.72f))
                            }
                            Text(
                                stringResource(action.label),
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (enabled) colors.primary else colors.onSurfaceVariant,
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
