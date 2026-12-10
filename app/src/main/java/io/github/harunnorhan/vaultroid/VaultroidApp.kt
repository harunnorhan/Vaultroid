package io.github.harunnorhan.vaultroid

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.navigation.compose.rememberNavController
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidTheme
import io.github.harunnorhan.vaultroid.navigation.ProtectedShell
import io.github.harunnorhan.vaultroid.navigation.SignedOutShell

private const val PROTECTED_NAVIGATION_STATE = "protectedNavigation"

@Composable
internal fun VaultroidApp(modifier: Modifier = Modifier, isAuthenticated: Boolean = false) {
    val navigationState = rememberSaveableStateHolder()
    VaultroidTheme {
        if (isAuthenticated) {
            navigationState.SaveableStateProvider(PROTECTED_NAVIGATION_STATE) {
                ProtectedShell(rememberNavController(), modifier)
            }
        } else {
            // Drop protected stacks from a revoked session or a restored signed-out activity.
            SideEffect { navigationState.removeState(PROTECTED_NAVIGATION_STATE) }
            SignedOutShell(modifier)
        }
    }
}
