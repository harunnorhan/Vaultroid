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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import io.github.harunnorhan.vaultroid.R
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidNavItem
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidNavigationBar
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidNavigationRail
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidWordmark
import io.github.harunnorhan.vaultroid.core.designsystem.icon.VaultroidIcons
import io.github.harunnorhan.vaultroid.core.designsystem.layout.VaultroidWidth
import io.github.harunnorhan.vaultroid.core.designsystem.layout.vaultroidWidth
import io.github.harunnorhan.vaultroid.core.designsystem.motion.VaultroidMotion
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidSpacing
import kotlinx.serialization.Serializable

@Serializable
private data object SignedOut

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
internal fun SignedOutShell(modifier: Modifier = Modifier) {
    Scaffold(modifier = modifier.fillMaxSize(), contentWindowInsets = WindowInsets.safeDrawing) { padding ->
        NavHost(
            navController = rememberNavController(),
            startDestination = SignedOut,
            modifier = Modifier.padding(padding).consumeWindowInsets(padding).fillMaxSize(),
        ) {
            composable<SignedOut> {
                ShellPlaceholder(R.string.signed_out_message, showWordmark = true)
            }
        }
    }
}

@Composable
internal fun ProtectedShell(navController: NavHostController, modifier: Modifier = Modifier) {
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
        if (index != selected) {
            navController.navigate(topLevelDestinations[index].route) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val compact = vaultroidWidth(maxWidth) == VaultroidWidth.Compact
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
                        composable(route = destination.route::class) {
                            ShellPlaceholder(destination.label)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShellPlaceholder(@StringRes title: Int, showWordmark: Boolean = false) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(VaultroidSpacing.D24),
        verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D16, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (showWordmark) {
            VaultroidWordmark(stringResource(R.string.app_name), Modifier.width(180.dp))
        }
        Text(
            text = stringResource(title),
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        if (!showWordmark) {
            Text(stringResource(R.string.destination_placeholder), textAlign = TextAlign.Center)
        }
    }
}
