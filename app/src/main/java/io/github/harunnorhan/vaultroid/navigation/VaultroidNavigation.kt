package io.github.harunnorhan.vaultroid.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import io.github.harunnorhan.vaultroid.R
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidButton
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidNavItem
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidNavigationBar
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidNavigationRail
import io.github.harunnorhan.vaultroid.core.designsystem.icon.VaultroidIcons
import io.github.harunnorhan.vaultroid.core.designsystem.layout.VaultroidWidth
import io.github.harunnorhan.vaultroid.core.designsystem.layout.vaultroidWidth
import io.github.harunnorhan.vaultroid.core.designsystem.motion.VaultroidMotion
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidSpacing
import io.github.harunnorhan.vaultroid.feature.onboarding.OnboardingScreen
import io.github.harunnorhan.vaultroid.startup.StartupState
import kotlinx.serialization.Serializable

@Serializable
private data object SignIn

@Serializable
private data object Onboarding

private sealed interface ProtectedRoute

@Serializable
private data object Home : ProtectedRoute

@Serializable
private data object Cards : ProtectedRoute

@Serializable
private data object Analytics : ProtectedRoute

@Serializable
private data object More : ProtectedRoute

@Serializable
private data object Profile : ProtectedRoute

private data class TopLevelDestination(
    val route: ProtectedRoute,
    @param:StringRes val label: Int,
    @param:DrawableRes val icon: Int,
    @param:DrawableRes val selectedIcon: Int,
)

private val topLevelDestinations = listOf(
    TopLevelDestination(Home, R.string.destination_home, VaultroidIcons.Home, VaultroidIcons.HomeFilled),
    TopLevelDestination(Cards, R.string.destination_cards, VaultroidIcons.Card, VaultroidIcons.CardFilled),
    TopLevelDestination(
        Analytics,
        R.string.destination_analytics,
        VaultroidIcons.Analytics,
        VaultroidIcons.AnalyticsFilled,
    ),
    TopLevelDestination(More, R.string.destination_more, VaultroidIcons.Grid, VaultroidIcons.GridFilled),
    TopLevelDestination(Profile, R.string.destination_profile, VaultroidIcons.User, VaultroidIcons.UserFilled),
)

@Composable
internal fun PublicShell(
    onboarding: StartupState.Onboarding?,
    onCompleteOnboarding: () -> Unit,
    signInContent: @Composable () -> Unit,
    onFirstContentReady: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val startDestination = if (onboarding == null) SignIn else Onboarding
    // Use a new controller and saved-state key after completion to discard the onboarding stack.
    key(startDestination) {
        val currentOnboarding by rememberUpdatedState(onboarding)
        val currentSignIn by rememberUpdatedState(signInContent)
        val currentComplete by rememberUpdatedState(onCompleteOnboarding)
        val currentContentReady by rememberUpdatedState(onFirstContentReady)
        Scaffold(modifier = modifier.fillMaxSize(), contentWindowInsets = WindowInsets.safeDrawing) { padding ->
            NavHost(
                navController = rememberNavController(),
                startDestination = startDestination,
                modifier = Modifier.padding(padding).consumeWindowInsets(padding).fillMaxSize(),
            ) {
                if (startDestination == Onboarding) {
                    composable<Onboarding> {
                        val state = checkNotNull(currentOnboarding)
                        OnboardingScreen(
                            isSaving = state.isSaving,
                            saveFailed = state.saveFailed,
                            onComplete = currentComplete,
                            modifier = Modifier.fillMaxSize(),
                        )
                        SideEffect(currentContentReady)
                    }
                } else {
                    composable<SignIn> {
                        currentSignIn()
                        SideEffect(currentContentReady)
                    }
                }
            }
        }
    }
}

@Composable
internal fun ProtectedShell(
    navController: NavHostController,
    onInteraction: () -> Boolean,
    onLogout: () -> Unit,
    homeContent: @Composable (NavBackStackEntry, VaultroidWidth) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentLogout by rememberUpdatedState(onLogout)
    val currentHome by rememberUpdatedState(homeContent)
    val entry by navController.currentBackStackEntryAsState()
    val selected = topLevelDestinations.indexOfFirst {
        entry?.destination?.hasRoute(it.route::class) == true
    }.coerceAtLeast(0)
    val navigationItems = topLevelDestinations.mapIndexed { index, destination ->
        VaultroidNavItem(stringResource(destination.label)) {
            val icon = if (index == selected) destination.selectedIcon else destination.icon
            Icon(painterResource(icon), contentDescription = null)
        }
    }
    val select: (Int) -> Unit = { index ->
        if (onInteraction() && index != selected) {
            navController.navigate(topLevelDestinations[index].route) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    BoxWithConstraints(
        modifier.fillMaxSize().onPreviewKeyEvent { event ->
            event.type == KeyEventType.KeyDown && !event.nativeKeyEvent.isSystem && !onInteraction()
        },
    ) {
        val width by rememberUpdatedState(vaultroidWidth(maxWidth))
        val compact = width == VaultroidWidth.Compact
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (compact) VaultroidNavigationBar(navigationItems, selected, select)
            },
        ) { padding ->
            Row(Modifier.padding(padding).consumeWindowInsets(padding).fillMaxSize()) {
                if (!compact) {
                    VaultroidNavigationRail(navigationItems, selected, select, Modifier.fillMaxHeight())
                }
                NavHost(
                    navController = navController,
                    startDestination = Home,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    enterTransition = { fadeIn(tween(VaultroidMotion.Transition)) },
                    exitTransition = { fadeOut(tween(VaultroidMotion.Transition)) },
                ) {
                    topLevelDestinations.forEach { destination ->
                        composable(route = destination.route::class) { backStackEntry ->
                            if (destination.route == Home) {
                                currentHome(backStackEntry, width)
                            } else {
                                ShellDestination(destination, currentLogout)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShellDestination(destination: TopLevelDestination, onLogout: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(VaultroidSpacing.D24),
        verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D16, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(destination.label),
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        if (destination.route == Profile) {
            VaultroidButton(
                text = stringResource(R.string.profile_logout),
                onClick = onLogout,
                modifier = Modifier.testTag("profile_logout"),
            )
        } else {
            Text(stringResource(R.string.destination_placeholder), textAlign = TextAlign.Center)
        }
    }
}
