package io.github.harunnorhan.vaultroid

import androidx.compose.runtime.Composable
import io.github.harunnorhan.vaultroid.core.designsystem.layout.VaultroidWidth
import io.github.harunnorhan.vaultroid.feature.home.HomeScreen
import io.github.harunnorhan.vaultroid.feature.home.HomeUiState
import io.github.harunnorhan.vaultroid.feature.home.SectionState

// Plain ComponentActivity tests exercise navigation without creating a second banking session.
internal val testHomeContent: HomeContent = { _, width, _, _ -> TestHomeContent(width) }

@Composable
internal fun TestHomeContent(width: VaultroidWidth) {
    HomeScreen(
        state = HomeUiState(accountState = SectionState.Ready, historyState = SectionState.Ready),
        width = width,
        onToggleAmounts = {},
        onRetry = {},
    )
}
