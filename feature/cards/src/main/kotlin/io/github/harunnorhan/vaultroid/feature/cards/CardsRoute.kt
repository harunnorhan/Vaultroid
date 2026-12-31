package io.github.harunnorhan.vaultroid.feature.cards

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.harunnorhan.vaultroid.core.designsystem.layout.VaultroidWidth
import io.github.harunnorhan.vaultroid.core.domain.banking.CardId

@Composable
fun CardsRoute(
    viewModel: CardsViewModel,
    width: VaultroidWidth,
    details: Boolean,
    id: CardId?,
    onInteraction: () -> Boolean,
    onDetails: (CardId) -> Unit,
    onBack: () -> Unit,
    backHandler: @Composable (() -> Unit) -> Unit,
) {
    val collected by viewModel.state.collectAsStateWithLifecycle()
    val snapshot = collected
    fun current() = viewModel.matches(details, id) && viewModel.canRender(snapshot)
    if (!current()) return
    fun interact() = current() && onInteraction()
    fun back() {
        if (!interact()) return
        if (snapshot.action is CardAction.Confirming) viewModel.cancel(snapshot) else onBack()
    }
    backHandler(::back)
    CardsScreen(
        state = snapshot,
        width = width,
        onSelect = { key ->
            if (snapshot.canSelect && interact()) {
                if (details) viewModel.cardId(key)?.takeIf { it != id }?.let(onDetails)
                else viewModel.select(snapshot, key)
            }
        },
        onDetails = {
            if (interact()) snapshot.selectedKey?.let(viewModel::cardId)?.let(onDetails)
        },
        onRequest = { if (interact()) viewModel.request(snapshot) },
        onConfirm = { if (interact()) viewModel.confirm(snapshot) },
        onCancel = { if (interact()) viewModel.cancel(snapshot) },
        onRetry = { if (interact()) viewModel.retry(snapshot) },
        onBack = ::back,
    )
}
