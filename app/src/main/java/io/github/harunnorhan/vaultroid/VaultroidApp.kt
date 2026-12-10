package io.github.harunnorhan.vaultroid

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.navigation.compose.rememberNavController
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidTheme
import io.github.harunnorhan.vaultroid.navigation.ProtectedShell
import io.github.harunnorhan.vaultroid.navigation.PublicShell
import io.github.harunnorhan.vaultroid.startup.StartupRecoveryContent
import io.github.harunnorhan.vaultroid.startup.StartupState

private const val PROTECTED_NAVIGATION_STATE = "protectedNavigation"

@Composable
internal fun VaultroidApp(
    modifier: Modifier = Modifier,
    isAuthenticated: Boolean = false,
    startupState: StartupState = StartupState.SignedOut,
    onCompleteOnboarding: () -> Unit = {},
    onRetryStartup: () -> Unit = {},
    onFirstContentReady: () -> Unit = {},
) {
    val navigationState = rememberSaveableStateHolder()
    VaultroidTheme {
        if (isAuthenticated) {
            navigationState.SaveableStateProvider(PROTECTED_NAVIGATION_STATE) {
                ProtectedShell(rememberNavController(), modifier)
                SideEffect(onFirstContentReady)
            }
        } else {
            // Drop protected stacks from a revoked session or a restored signed-out activity.
            SideEffect { navigationState.removeState(PROTECTED_NAVIGATION_STATE) }
            when (startupState) {
                StartupState.Loading -> Unit
                is StartupState.ReadError -> {
                    StartupRecoveryContent(startupState.isRetrying, onRetryStartup, modifier)
                    SideEffect(onFirstContentReady)
                }
                StartupState.SignedOut, is StartupState.Onboarding -> PublicShell(
                    onboarding = startupState as? StartupState.Onboarding,
                    onCompleteOnboarding = onCompleteOnboarding,
                    onFirstContentReady = onFirstContentReady,
                    modifier = modifier,
                )
            }
        }
    }
}
