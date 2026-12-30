package io.github.harunnorhan.vaultroid.feature.transfer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidButton
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidCard
import io.github.harunnorhan.vaultroid.core.designsystem.icon.VaultroidIcons
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidSpacing

@Composable
internal fun TransferReviewScreen(
    state: TransferUiState.Review,
    visible: Boolean,
    onAction: (TransferAction) -> Unit,
) {
    TransferTitle(if (state.prepared) R.string.transfer_prepared_review else R.string.transfer_review_title)
    VaultroidCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D16)) {
            TransferSummaryRows(state.summary, visible)
        }
    }
    TransferNotice(if (state.prepared) R.string.transfer_prepared_notice else R.string.transfer_notice)
    if (!visible) {
        RevealAmounts(onAction)
    } else if (state.problem != null) {
        TransferNotice(state.problem.message(), error = true)
    } else {
        VaultroidButton(
            stringResource(if (state.prepared) R.string.transfer_resume else R.string.transfer_confirm),
            { onAction(TransferAction.Confirm) }, Modifier.fillMaxWidth().testTag("transfer_confirm"),
            trailingIcon = { Icon(painterResource(VaultroidIcons.Forward), null) },
        )
    }
    if (!state.prepared) SecondaryAction(R.string.transfer_edit) { onAction(TransferAction.Back) }
}
