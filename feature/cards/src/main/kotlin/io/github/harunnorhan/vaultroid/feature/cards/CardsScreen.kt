package io.github.harunnorhan.vaultroid.feature.cards

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidCard
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidSkeleton
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidState
import io.github.harunnorhan.vaultroid.core.designsystem.icon.VaultroidIcons
import io.github.harunnorhan.vaultroid.core.designsystem.layout.VaultroidWidth
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidSpacing
import io.github.harunnorhan.vaultroid.core.financialui.DemoBadge

@Composable
fun CardsScreen(
    state: CardsUiState,
    width: VaultroidWidth,
    onSelect: (Long) -> Unit,
    onDetails: () -> Unit,
    onRequest: () -> Unit,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    reduceMotion: Boolean = false,
) {
    if (state.content == CardsContent.Invalidated) return
    BoxWithConstraints(
        modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        // maxWidth already excludes the navigation rail and safe drawing insets.
        val gutter = if (width == VaultroidWidth.Compact) VaultroidSpacing.D16 else VaultroidSpacing.D24
        val gap = VaultroidSpacing.D24
        val body = minOf(maxWidth, 1160.dp) - gutter * 2 - gap
        val card = state.selected?.takeIf { state.content == CardsContent.Ready }
        val split = card != null && width >= VaultroidWidth.Expanded &&
            body >= maxOf(672.dp, 508.dp * LocalDensity.current.fontScale)
        val pane = Modifier.semantics { isTraversalGroup = true }
        Row(
            Modifier.widthIn(max = if (split) 1160.dp else 680.dp).fillMaxSize().padding(horizontal = gutter),
            horizontalArrangement = Arrangement.spacedBy(gap),
        ) {
            if (!state.details || split) {
                Column(
                    pane.weight(0.48f).testTag("cards_overview").verticalScroll(rememberScrollState())
                        .padding(vertical = VaultroidSpacing.D24),
                    verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D20),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CardsHeading(details = false, showDemo = true)
                    if (card == null) {
                        CardsMessage(state.content, onRetry, reduceMotion)
                        if (state.content == CardsContent.Missing && state.cards.isNotEmpty()) {
                            CardSelector(state.cards, selected = null, onSelect = onSelect)
                        }
                    } else {
                        CardFace(card, Modifier.widthIn(max = 460.dp))
                        CardSelector(
                            state.cards, card.key, onSelect,
                            enabled = state.canSelect,
                        )
                        if (split) {
                            Text(
                                stringResource(R.string.cards_disclosure), color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        } else {
                            CardSummary(card, state.action)
                            CardControls(card, state.action, onRequest, onConfirm, onCancel, onRetry, reduceMotion, onDetails)
                            LinkedAccount(card)
                        }
                    }
                }
            }
            if (state.details || split) {
                Column(
                    pane.weight(0.52f).testTag("cards_details").verticalScroll(rememberScrollState())
                        .padding(vertical = VaultroidSpacing.D24),
                    verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D16),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CardsHeading(details = true, showDemo = !split, onBack = if (state.details) onBack else null)
                    if (card == null) {
                        CardsMessage(state.content, onRetry, reduceMotion)
                    } else {
                        CardDetailsScreen(card, state.action, split)
                        CardControls(card, state.action, onRequest, onConfirm, onCancel, onRetry, reduceMotion)
                    }
                }
            }
        }
    }
}

@Composable
private fun CardsHeading(details: Boolean, showDemo: Boolean, onBack: (() -> Unit)? = null) {
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D8),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) {
                IconButton(onBack, Modifier.size(VaultroidSpacing.D48)) {
                    Icon(painterResource(VaultroidIcons.Back), stringResource(R.string.cards_back))
                }
            }
            Text(
                stringResource(if (details) R.string.cards_details else R.string.cards_title),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineSmall,
            )
        }
        if (showDemo) DemoBadge()
    }
}

@Composable
private fun CardsMessage(content: CardsContent, onRetry: () -> Unit, reduceMotion: Boolean) {
    val live = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    if (content == CardsContent.Loading) {
        VaultroidSkeleton(Modifier.widthIn(max = 460.dp).fillMaxWidth().aspectRatio(CardAspectRatio), reduceMotion)
        Text(stringResource(R.string.cards_loading), live, style = MaterialTheme.typography.bodyMedium)
        VaultroidSkeleton(Modifier.fillMaxWidth().height(VaultroidSpacing.D48), reduceMotion)
        return
    }
    val (title, hint) = when (content) {
        CardsContent.Empty -> R.string.cards_empty to R.string.cards_empty_hint
        CardsContent.Missing -> R.string.cards_missing to R.string.cards_missing_hint
        CardsContent.Error -> R.string.cards_error to R.string.cards_error_hint
        else -> R.string.cards_unavailable to R.string.cards_unavailable_hint
    }
    VaultroidCard(Modifier.fillMaxWidth()) {
        Icon(
            painterResource(if (content == CardsContent.Empty) VaultroidIcons.Card else VaultroidIcons.Warning),
            contentDescription = null,
            modifier = Modifier.size(VaultroidSpacing.D48).align(Alignment.CenterHorizontally),
            tint = MaterialTheme.colorScheme.primary,
        )
        VaultroidState(
            stringResource(title), stringResource(hint), live,
            action = if (content == CardsContent.Error) stringResource(R.string.cards_retry) else null,
            onAction = onRetry,
        )
    }
}
