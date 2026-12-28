package io.github.harunnorhan.vaultroid.feature.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.harunnorhan.vaultroid.core.designsystem.layout.VaultroidWidth

@Composable
fun HomeRoute(
    viewModel: HomeViewModel,
    width: VaultroidWidth,
    onInteraction: () -> Boolean,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // An outgoing destination may still be composed during a transition or lifecycle change.
    if (!viewModel.canRender()) return
    val snapshot = state
    HomeScreen(
        state = snapshot,
        width = width,
        onToggleAmounts = { if (onInteraction()) viewModel.toggleAmounts() },
        onRetry = { if (onInteraction()) viewModel.retry(snapshot) },
        modifier = modifier,
    )
}
