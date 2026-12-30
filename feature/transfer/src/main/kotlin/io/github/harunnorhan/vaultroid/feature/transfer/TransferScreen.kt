package io.github.harunnorhan.vaultroid.feature.transfer

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidSkeleton
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidState
import io.github.harunnorhan.vaultroid.core.designsystem.icon.VaultroidIcons
import io.github.harunnorhan.vaultroid.core.designsystem.layout.VaultroidWidth
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidSpacing
import io.github.harunnorhan.vaultroid.core.financialui.DemoBadge
import io.github.harunnorhan.vaultroid.core.financialui.VisibilityButton
import io.github.harunnorhan.vaultroid.core.designsystem.R as DesignR

@Composable
fun TransferScreen(
    state: TransferUiState,
    width: VaultroidWidth,
    amountsVisible: Boolean,
    onAction: (TransferAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (state == TransferUiState.Invalidated) return
    val palette = MaterialTheme.colorScheme
    Box(modifier.fillMaxSize().background(palette.background).imePadding(), Alignment.TopCenter) {
        val wideDraft = state is TransferUiState.Draft && width >= VaultroidWidth.Expanded
        val limit = if (wideDraft) 1160.dp else 680.dp
        val gutter = if (width == VaultroidWidth.Compact) VaultroidSpacing.D16 else VaultroidSpacing.D24
        if (state !is TransferUiState.Draft && state !is TransferUiState.Activity) {
            val success = state is TransferUiState.Success
            Image(
                painterResource(if (success) DesignR.drawable.bg_success_wave else DesignR.drawable.bg_footer_wave),
                null, modifier = Modifier.matchParentSize(), alpha = if (success) 0.75f else 0.45f,
                alignment = Alignment.BottomCenter, contentScale = if (success) ContentScale.Fit else ContentScale.FillWidth,
            )
        }
        Column(Modifier.widthIn(max = limit).fillMaxSize().padding(horizontal = gutter)) {
            Row(
                Modifier.fillMaxWidth().padding(vertical = VaultroidSpacing.D4),
                horizontalArrangement = Arrangement.spacedBy(VaultroidSpacing.D8),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton({ onAction(TransferAction.Back) }, Modifier.size(VaultroidSpacing.D48)) {
                    Icon(painterResource(VaultroidIcons.Back), stringResource(R.string.transfer_back))
                }
                Spacer(Modifier.weight(1f))
                DemoBadge()
                VisibilityButton(amountsVisible, { onAction(TransferAction.Toggle) }, Modifier.testTag("transfer_visibility"))
            }
            // No account or operation reference becomes a saveable-state registry key.
            key(state.javaClass) {
                val scroll = rememberScrollState()
                Column(
                    Modifier.fillMaxSize().verticalScroll(scroll).testTag("transfer_scroll")
                        .padding(bottom = VaultroidSpacing.D24),
                    verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D16),
                ) {
                    when (state) {
                        TransferUiState.Loading -> {
                            val label = stringResource(R.string.transfer_loading)
                            VaultroidSkeleton(Modifier.fillMaxWidth().height(96.dp).semantics { contentDescription = label })
                            VaultroidSkeleton(Modifier.fillMaxWidth().height(96.dp))
                        }
                        TransferUiState.Unavailable -> VaultroidState(
                            stringResource(R.string.transfer_unavailable), stringResource(R.string.transfer_unavailable_info),
                            action = stringResource(R.string.transfer_retry), onAction = { onAction(TransferAction.Retry) },
                        )
                        TransferUiState.Missing -> VaultroidState(
                            stringResource(R.string.transfer_missing), stringResource(R.string.transfer_missing_detail),
                        )
                        is TransferUiState.Draft -> TransferDraftScreen(state, wideDraft, amountsVisible, onAction)
                        is TransferUiState.Review -> TransferReviewScreen(state, amountsVisible, onAction)
                        is TransferUiState.Activity -> TransferActivityScreen(state, amountsVisible, onAction)
                        is TransferUiState.Receipt -> TransferReceiptScreen(state, amountsVisible, onAction)
                        else -> TransferResultScreen(state, amountsVisible, onAction)
                    }
                }
            }
        }
    }
}
