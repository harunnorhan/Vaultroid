package io.github.harunnorhan.vaultroid

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.rememberNavController
import io.github.harunnorhan.vaultroid.core.data.auth.DemoAuthFixture
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidTheme
import io.github.harunnorhan.vaultroid.feature.auth.SignInScreen
import io.github.harunnorhan.vaultroid.feature.auth.SignInViewModel
import io.github.harunnorhan.vaultroid.navigation.ProtectedShell
import io.github.harunnorhan.vaultroid.navigation.PublicShell
import io.github.harunnorhan.vaultroid.startup.StartupRecoveryContent
import io.github.harunnorhan.vaultroid.startup.StartupState

private const val PROTECTED_NAVIGATION_STATE = "protectedNavigation"

@Composable
internal fun VaultroidApp(
    auth: SignInViewModel,
    modifier: Modifier = Modifier,
    startupState: StartupState = StartupState.SignedOut,
    onCompleteOnboarding: () -> Unit = {},
    onRetryStartup: () -> Unit = {},
    onFirstContentReady: () -> Unit = {},
) {
    val signIn by auth.state.collectAsStateWithLifecycle()
    val session = signIn.session
    val navigationState = rememberSaveableStateHolder()
    VaultroidTheme {
        if (startupState == StartupState.SignedOut && session != null) {
            navigationState.SaveableStateProvider(PROTECTED_NAVIGATION_STATE) {
                // Even a revoke and re-grant within one frame must start with fresh tabs.
                key(session.generation) {
                    ProtectedShell(rememberNavController(), modifier)
                }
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
                    signInContent = {
                        SignInScreen(
                            state = signIn,
                            onSubmit = auth::submit,
                            onInputChanged = auth::inputChanged,
                            onAbandon = auth::abandon,
                            fillDemo = { fill -> fill(DemoAuthFixture.email, DemoAuthFixture.password) },
                        )
                    },
                    onFirstContentReady = onFirstContentReady,
                    modifier = modifier,
                )
            }
        }
    }
}
