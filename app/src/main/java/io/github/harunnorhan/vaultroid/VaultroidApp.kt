package io.github.harunnorhan.vaultroid

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.compose.rememberNavController
import io.github.harunnorhan.vaultroid.banking.BankingViewModelFactory
import io.github.harunnorhan.vaultroid.banking.DemoLedgerGate
import io.github.harunnorhan.vaultroid.core.data.auth.DemoAuthFixture
import io.github.harunnorhan.vaultroid.core.designsystem.layout.VaultroidWidth
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidTheme
import io.github.harunnorhan.vaultroid.feature.auth.DemoSession
import io.github.harunnorhan.vaultroid.feature.auth.SessionState
import io.github.harunnorhan.vaultroid.feature.auth.SignInScreen
import io.github.harunnorhan.vaultroid.feature.auth.SignInViewModel
import io.github.harunnorhan.vaultroid.navigation.ProtectedShell
import io.github.harunnorhan.vaultroid.navigation.PublicShell
import io.github.harunnorhan.vaultroid.startup.StartupRecoveryContent
import io.github.harunnorhan.vaultroid.startup.StartupState

private const val PROTECTED_NAVIGATION_STATE = "protectedNavigation"

internal typealias HomeContent = @Composable (
    entry: NavBackStackEntry,
    width: VaultroidWidth,
    session: DemoSession,
    onInteraction: () -> Boolean,
) -> Unit

@Composable
internal fun VaultroidApp(
    auth: SignInViewModel,
    homeContent: HomeContent?,
    modifier: Modifier = Modifier,
    bankingFactory: BankingViewModelFactory? = null,
    startupState: StartupState = StartupState.SignedOut,
    onCompleteOnboarding: () -> Unit = {},
    onRetryStartup: () -> Unit = {},
    onFirstContentReady: (String?) -> Unit = {},
) {
    val signIn = auth.state.collectAsStateWithLifecycle().value
    val session = signIn.session
    val navigationState = rememberSaveableStateHolder()
    VaultroidTheme {
        if (startupState == StartupState.SignedOut && session is SessionState.Authenticated) {
            val generation = session.session.generation
            navigationState.SaveableStateProvider(PROTECTED_NAVIGATION_STATE) {
                // Even a revoke and re-grant within one frame must start with fresh tabs.
                key(generation) {
                    val interact = { auth.interact(generation) }
                    val logout = { if (interact()) auth.revoke() }
                    DemoLedgerGate(bankingFactory, session.session, interact, logout) {
                        ProtectedShell(
                            navController = rememberNavController(),
                            onInteraction = interact,
                            onLogout = logout,
                            homeContent = if (homeContent == null) null else { entry, width ->
                                homeContent(entry, width, session.session, interact)
                            },
                            banking = remember(session.session, bankingFactory) {
                                bankingFactory?.forGrant(session.session)
                            },
                            modifier = modifier,
                        )
                    }
                }
                SideEffect { onFirstContentReady(generation) }
            }
        } else {
            // Drop protected stacks from an expired, revoked or restored session.
            SideEffect { navigationState.removeState(PROTECTED_NAVIGATION_STATE) }
            when (startupState) {
                StartupState.Loading -> Unit
                is StartupState.ReadError -> {
                    StartupRecoveryContent(startupState.isRetrying, onRetryStartup, modifier)
                    SideEffect { onFirstContentReady(null) }
                }
                StartupState.SignedOut, is StartupState.Onboarding -> PublicShell(
                    onboarding = startupState as? StartupState.Onboarding,
                    onCompleteOnboarding = onCompleteOnboarding,
                    signInContent = {
                        val epoch = signIn.resetCount
                        // Logout from the locked form replaces both editors and their undo histories.
                        key(session) {
                            SignInScreen(
                                state = signIn,
                                onSubmit = { identifier, password -> auth.submit(identifier, password, epoch) },
                                onInputChanged = { auth.inputChanged(epoch) },
                                onAbandon = { auth.abandon(epoch) },
                                fillDemo = { fill -> fill(DemoAuthFixture.email, DemoAuthFixture.password) },
                                onLogout = {
                                    val current = auth.state.value
                                    if (current.session === session && current.resetCount == epoch) auth.revoke()
                                },
                            )
                        }
                    },
                    onFirstContentReady = { onFirstContentReady(null) },
                    modifier = modifier,
                )
            }
        }
    }
}
