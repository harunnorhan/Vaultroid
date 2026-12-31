package io.github.harunnorhan.vaultroid.feature.cards

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidButton
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidCard
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidWordmark
import io.github.harunnorhan.vaultroid.core.designsystem.icon.VaultroidIcons
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidColors
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidSpacing
import io.github.harunnorhan.vaultroid.core.domain.banking.CardStatus
import io.github.harunnorhan.vaultroid.core.domain.banking.CardType
import io.github.harunnorhan.vaultroid.core.financialui.FinancialAction
import io.github.harunnorhan.vaultroid.core.financialui.FinancialActions
import io.github.harunnorhan.vaultroid.core.designsystem.R as DesignR

internal const val CardAspectRatio = 1080f / 680f

@Composable
internal fun CardFace(card: CardUi, modifier: Modifier = Modifier) {
    val virtual = card.type == CardType.Virtual
    val shape = MaterialTheme.shapes.large
    val accent = MaterialTheme.colorScheme.primary
    BoxWithConstraints(modifier.fillMaxWidth().aspectRatio(CardAspectRatio)) {
        val inset = maxWidth * 0.075f
        if (virtual) {
            Box(
                Modifier.matchParentSize().padding(horizontal = VaultroidSpacing.D12).offset(y = -VaultroidSpacing.D8)
                    .background(accent.copy(alpha = 0.12f), shape).border(1.dp, accent.copy(alpha = 0.5f), shape),
            )
        }
        Image(
            painterResource(if (virtual) DesignR.drawable.card_virtual else DesignR.drawable.card_premium_black),
            contentDescription = null, contentScale = ContentScale.FillBounds,
            modifier = Modifier.matchParentSize().clip(shape).border(1.dp, accent, shape),
        )
        // Keep the lower left quiet for the alias. Clip the watermark and light to the face.
        val ink = MaterialTheme.colorScheme.background
        Box(Modifier.matchParentSize().clip(shape).drawBehind {
            if (virtual) {
                drawRect(ink.copy(alpha = 0.56f))
                drawRect(Brush.radialGradient(
                    listOf(accent.copy(alpha = 0.65f), accent.copy(alpha = 0.14f), Color.Transparent),
                    center = Offset(size.width * 0.88f, size.height * 1.12f), radius = size.width * 0.58f,
                ))
                drawRect(Brush.radialGradient(
                    listOf(accent.copy(alpha = 0.48f), Color.Transparent),
                    center = Offset(size.width * 0.18f, -size.height * 0.18f), radius = size.width * 0.42f,
                ))
            }
        }) {
            Icon(
                painterResource(DesignR.drawable.ic_vaultroid_logo_white), null,
                Modifier.align(Alignment.BottomEnd).offset(x = inset * 1.3f, y = inset * 1.75f).size(inset * 7f),
                tint = MaterialTheme.colorScheme.onBackground.copy(alpha = if (virtual) 0.08f else 0.055f),
            )
        }
        if (!virtual) {
            Image(
                painterResource(DesignR.drawable.card_chip), null,
                Modifier.align(Alignment.CenterStart).padding(start = inset).width(maxWidth * 0.15f),
            )
        }
        Row(
            Modifier.align(Alignment.TopStart).padding(inset),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(VaultroidSpacing.D8),
        ) {
            Image(painterResource(DesignR.drawable.ic_vaultroid_logo_primary), null, Modifier.size(inset))
            VaultroidWordmark(null, Modifier.width(inset * 3.6f))
        }
        Text(
            card.alias, Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(inset),
            style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground,
        )
        if (virtual) {
            Icon(
                painterResource(VaultroidIcons.Device), null,
                Modifier.align(Alignment.TopEnd).padding(inset).size(inset), tint = accent,
            )
        }
    }
}

@Composable
internal fun cardTypeLabel(card: CardUi) =
    stringResource(if (card.type == CardType.Physical) R.string.cards_physical else R.string.cards_virtual)

@Composable
internal fun CardSelector(cards: List<CardUi>, selected: Long?, onSelect: (Long) -> Unit, enabled: Boolean = true) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.extraLarge
    BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup()) {
        val stacked = maxWidth < 270.dp * LocalDensity.current.fontScale
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(VaultroidSpacing.D8),
            verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D8),
            maxItemsInEachRow = if (stacked) 1 else 2,
        ) {
            cards.forEach { card ->
                val chosen = selected == card.key
                Row(
                    Modifier.weight(1f).sizeIn(minWidth = VaultroidSpacing.D48, minHeight = VaultroidSpacing.D48)
                        .clip(shape).background(if (chosen) colors.primary else colors.surface)
                        .selectable(chosen, enabled = enabled, role = Role.Tab, onClick = { onSelect(card.key) })
                        .padding(horizontal = VaultroidSpacing.D12, vertical = VaultroidSpacing.D8),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        cardTypeLabel(card), style = MaterialTheme.typography.labelLarge,
                        color = if (chosen) colors.onPrimary else colors.onSurface, textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
internal fun CardSummary(card: CardUi, action: CardAction) {
    val frozen = card.status == CardStatus.Frozen
    val (status, icon, color) = when (action) {
        CardAction.Unresolved -> Triple(R.string.cards_unresolved, VaultroidIcons.Warning, VaultroidColors.Warning)
        CardAction.Reconciling -> Triple(R.string.cards_checking, VaultroidIcons.Pending, VaultroidColors.Info)
        CardAction.Submitting -> Triple(R.string.cards_saving, VaultroidIcons.Pending, VaultroidColors.Info)
        else -> if (frozen) {
            Triple(R.string.cards_frozen, VaultroidIcons.CardLock, VaultroidColors.Primary)
        } else {
            Triple(R.string.cards_active, VaultroidIcons.Success, VaultroidColors.Success)
        }
    }
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D8),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(card.label, Modifier.padding(end = VaultroidSpacing.D8), style = MaterialTheme.typography.titleLarge)
        Row(
            Modifier.background(color.copy(alpha = 0.10f), CircleShape)
                .padding(horizontal = VaultroidSpacing.D12, vertical = VaultroidSpacing.D8),
            horizontalArrangement = Arrangement.spacedBy(VaultroidSpacing.D8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(icon), null, Modifier.size(VaultroidSpacing.D20), tint = color)
            Text(
                stringResource(status), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
internal fun CardControls(
    card: CardUi,
    action: CardAction,
    onRequest: () -> Unit,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    reduceMotion: Boolean,
    onDetails: (() -> Unit)? = null,
) {
    val message = when (action) {
        CardAction.Applied -> R.string.cards_saved
        CardAction.Changed -> R.string.cards_changed
        CardAction.Failed -> R.string.cards_failed
        CardAction.Unresolved -> R.string.cards_unresolved_hint
        else -> null
    }
    if (message != null) {
        Text(
            stringResource(message), Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    val frozen = card.status == CardStatus.Frozen
    val label = if (frozen) R.string.cards_unfreeze else R.string.cards_freeze
    val icon = if (frozen) VaultroidIcons.Unlock else VaultroidIcons.Lock
    when (action) {
        is CardAction.Confirming -> Confirmation(card, action, onConfirm, onCancel)
        CardAction.Submitting, CardAction.Reconciling -> VaultroidButton(
            stringResource(if (action == CardAction.Submitting) R.string.cards_saving else R.string.cards_checking),
            onClick = {}, modifier = Modifier.fillMaxWidth(), loading = true, reduceMotion = reduceMotion,
        )
        CardAction.Unresolved -> VaultroidButton(stringResource(R.string.cards_check), onRetry, Modifier.fillMaxWidth())
        else -> if (onDetails != null) {
            FinancialActions(
                buildList {
                    add(FinancialAction(VaultroidIcons.Card, R.string.cards_details, onDetails))
                    if (card.canChangeStatus) add(FinancialAction(icon, label, onRequest))
                },
                stringResource(if (card.canChangeStatus) R.string.cards_disclosure else R.string.cards_read_only),
            )
        } else if (card.canChangeStatus) {
            VaultroidButton(stringResource(label), onRequest, Modifier.fillMaxWidth()) {
                Icon(painterResource(icon), null)
            }
        } else {
            Text(stringResource(R.string.cards_read_only), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun Confirmation(card: CardUi, action: CardAction.Confirming, onConfirm: () -> Unit, onCancel: () -> Unit) {
    val freeze = action.target == CardStatus.Frozen
    val focus = remember { FocusRequester() }
    val reveal = remember { BringIntoViewRequester() }
    LaunchedEffect(action.request) {
        focus.requestFocus()
        reveal.bringIntoView()
    }
    VaultroidCard(Modifier.fillMaxWidth().bringIntoViewRequester(reveal)) {
        Column(verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D12)) {
            Text(
                stringResource(
                    if (freeze) R.string.cards_freeze_title else R.string.cards_unfreeze_title, card.label, card.alias,
                ),
                Modifier.focusRequester(focus).focusable().semantics { heading(); liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                stringResource(if (freeze) R.string.cards_freeze_hint else R.string.cards_unfreeze_hint),
                style = MaterialTheme.typography.bodyMedium,
            )
            VaultroidButton(
                stringResource(if (freeze) R.string.cards_freeze_confirm else R.string.cards_unfreeze_confirm),
                onConfirm, Modifier.fillMaxWidth().testTag("cards_confirm"),
            )
            TextButton(onCancel, Modifier.fillMaxWidth().heightIn(min = VaultroidSpacing.D48)) {
                Text(stringResource(R.string.cards_cancel))
            }
        }
    }
}
