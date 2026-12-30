package io.github.harunnorhan.vaultroid.feature.transfer

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.harunnorhan.vaultroid.core.designsystem.layout.VaultroidWidth

@Composable
fun TransferRoute(
    viewModel: TransferViewModel,
    width: VaultroidWidth,
    destination: TransferDestination,
    amountsVisible: Boolean,
    canShow: () -> Boolean,
    onToggleAmounts: () -> Unit,
    onInteraction: () -> Boolean,
    onNavigate: (TransferDestination) -> Unit,
    onBack: () -> Unit,
    onDone: () -> Unit,
    backHandler: @Composable (() -> Unit) -> Unit,
) {
    val collected by viewModel.state.collectAsStateWithLifecycle()
    val snapshot = collected
    if (!viewModel.canRender(destination, snapshot)) return
    var leaving by remember(destination) { mutableStateOf(false) }
    fun visible() = amountsVisible && canShow()
    fun current() = viewModel.canRender(destination, snapshot) && onInteraction()

    fun back() {
        if (!current()) return
        when {
            snapshot == TransferUiState.Submitting -> leaving = true
            destination is TransferDestination.Result -> onDone()
            else -> onBack()
        }
    }
    backHandler(::back)
    if (leaving && snapshot == TransferUiState.Submitting) {
        AlertDialog(
            onDismissRequest = { leaving = false },
            title = { Text(stringResource(R.string.transfer_leave_title)) },
            text = { Text(stringResource(R.string.transfer_leave_message)) },
            confirmButton = {
                TextButton(onClick = { if (current()) onDone() }) { Text(stringResource(R.string.transfer_leave)) }
            },
            dismissButton = {
                TextButton(onClick = { leaving = false }) { Text(stringResource(R.string.transfer_stay)) }
            },
        )
    }

    TransferScreen(snapshot, width, visible(), onAction = action@{ action ->
        if (action == TransferAction.Back) return@action back()
        // Keystrokes can arrive in the same frame. Never coalesce review or confirmation taps.
        val owner = if (action is TransferAction.Input || action == TransferAction.Delete) {
            viewModel.state.value
        } else snapshot
        if (!viewModel.canRender(destination, owner) || !onInteraction()) return@action
        when (action) {
            TransferAction.Toggle -> {
                viewModel.invalidateConfirmation()
                onToggleAmounts()
            }
            TransferAction.Review -> if (visible() && snapshot is TransferUiState.Draft && viewModel.review(snapshot)) {
                onNavigate(TransferDestination.Review)
            }
            TransferAction.Confirm -> if (snapshot is TransferUiState.Review) {
                viewModel.confirm(snapshot, visible())?.let { onNavigate(TransferDestination.Result(it)) }
            }
            TransferAction.Activity -> onNavigate(TransferDestination.Activity)
            TransferAction.Receipt -> viewModel.operationId()?.let { onNavigate(TransferDestination.Receipt(it)) }
            TransferAction.OpenPrepared -> viewModel.operationId()?.let { onNavigate(TransferDestination.Recovery(it)) }
            is TransferAction.SelectOperation ->
                viewModel.operationId(action.key)?.let { onNavigate(TransferDestination.Recovery(it)) }
            TransferAction.Done -> onDone()
            TransferAction.Next -> viewModel.page(next = true)
            TransferAction.Previous -> viewModel.page(next = false)
            TransferAction.Retry -> viewModel.retry()
            else -> if (owner is TransferUiState.Draft &&
                (action is TransferAction.SelectSource || action is TransferAction.SelectDestination || visible())
            ) viewModel.edit(action, owner)
        }
    })
}
