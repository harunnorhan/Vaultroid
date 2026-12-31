package io.github.harunnorhan.vaultroid.navigation

import androidx.activity.compose.BackHandler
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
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
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.navigation
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import io.github.harunnorhan.vaultroid.R
import io.github.harunnorhan.vaultroid.banking.AmountVisibilityViewModel
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidButton
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidNavItem
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidNavigationBar
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidNavigationRail
import io.github.harunnorhan.vaultroid.core.designsystem.icon.VaultroidIcons
import io.github.harunnorhan.vaultroid.core.designsystem.layout.VaultroidWidth
import io.github.harunnorhan.vaultroid.core.designsystem.layout.vaultroidWidth
import io.github.harunnorhan.vaultroid.core.designsystem.motion.VaultroidMotion
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidSpacing
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountId
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionId
import io.github.harunnorhan.vaultroid.feature.accounts.AccountsRoute
import io.github.harunnorhan.vaultroid.feature.accounts.AccountsViewModel
import io.github.harunnorhan.vaultroid.feature.cards.CardsRoute
import io.github.harunnorhan.vaultroid.feature.cards.CardsViewModel
import io.github.harunnorhan.vaultroid.feature.home.HomeRoute
import io.github.harunnorhan.vaultroid.feature.home.HomeViewModel
import io.github.harunnorhan.vaultroid.feature.onboarding.OnboardingScreen
import io.github.harunnorhan.vaultroid.feature.transactions.TransactionsDestination
import io.github.harunnorhan.vaultroid.feature.transactions.TransactionsRoute
import io.github.harunnorhan.vaultroid.feature.transactions.TransactionsViewModel
import io.github.harunnorhan.vaultroid.feature.transfer.TransferDestination
import io.github.harunnorhan.vaultroid.feature.transfer.TransferRoute
import io.github.harunnorhan.vaultroid.feature.transfer.TransferViewModel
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
    modifier: Modifier = Modifier,
    homeContent: (@Composable (NavBackStackEntry, VaultroidWidth) -> Unit)? = null,
    banking: ViewModelProvider.Factory? = null,
) {
    require((homeContent == null) != (banking == null))
    val currentBanking by rememberUpdatedState(banking)
    val interact by rememberUpdatedState(onInteraction)
    val currentLogout by rememberUpdatedState(onLogout)
    val currentHome by rememberUpdatedState(homeContent)
    val entry by navController.currentBackStackEntryAsState()
    val graph = entry?.destination?.parent
    val nested = graph?.hasRoute<AccountsGraph>() == true || graph?.hasRoute<TransactionsGraph>() == true ||
        graph?.hasRoute<TransferGraph>() == true
    val selected = if (nested) 0 else topLevelDestinations.indexOfFirst {
        entry?.destination?.hasRoute(it.route::class) == true || (it.route == Cards && graph?.hasRoute<Cards>() == true)
    }.coerceAtLeast(0)
    val navigationItems = topLevelDestinations.mapIndexed { index, destination ->
        VaultroidNavItem(stringResource(destination.label)) {
            val icon = if (index == selected) destination.selectedIcon else destination.icon
            Icon(painterResource(icon), contentDescription = null)
        }
    }
    val source = entry
    val select: (Int) -> Unit = { index ->
        if (source != null && source === navController.currentBackStackEntry && onInteraction()) {
            // Save the Cards overview with its graph owner, never a nested detail or confirmation.
            if (index != selected && source.destination.hasRoute<CardDetails>()) {
                navController.popBackStack<CardsOverview>(inclusive = false)
            }
            if (index == 0 && !source.destination.hasRoute<Home>()) {
                // Keep the existing Home entry and its callbacks. Only top-level tabs are restorable.
                navController.popBackStack<Home>(inclusive = false, saveState = !nested)
            } else if (index != selected) {
                navController.navigate(topLevelDestinations[index].route) {
                    popUpTo(navController.graph.findStartDestination().id) { saveState = !nested }
                    launchSingleTop = true
                    restoreState = true
                }
            }
        }
    }

    if (banking != null) BindFinancialObservers(navController, banking)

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
                        // The shell-only host has no repositories and exercises the generic tab contract.
                        if (destination.route == Cards && banking != null) return@forEach
                        composable(route = destination.route::class) { backStackEntry ->
                            if (destination.route == Home) {
                                val override = currentHome
                                if (override != null) {
                                    override(backStackEntry, width)
                                } else {
                                    BankingDestination(navController, backStackEntry, width, checkNotNull(currentBanking), interact)
                                }
                            } else {
                                ShellDestination(destination, currentLogout)
                            }
                        }
                    }
                    if (banking != null) {
                        navigation<Cards>(startDestination = CardsOverview) {
                            composable<CardsOverview> {
                                BankingDestination(navController, it, width, checkNotNull(currentBanking), interact)
                            }
                            composable<CardDetails> {
                                BankingDestination(navController, it, width, checkNotNull(currentBanking), interact)
                            }
                        }
                    }
                    navigation<AccountsGraph>(startDestination = AccountList) {
                        composable<AccountList> {
                            BankingDestination(navController, it, width, checkNotNull(currentBanking), interact)
                        }
                        composable<AccountDetails> {
                            BankingDestination(navController, it, width, checkNotNull(currentBanking), interact)
                        }
                    }
                    navigation<TransferGraph>(startDestination = TransferDraft) {
                        listOf(
                            TransferDraft::class, TransferFromAccount::class, TransferReview::class,
                            TransferResult::class, TransferActivity::class, TransferRecovery::class, TransferReceipt::class,
                        ).forEach { route ->
                            composable(route = route) {
                                BankingDestination(navController, it, width, checkNotNull(currentBanking), interact)
                            }
                        }
                    }
                    navigation<TransactionsGraph>(startDestination = AllTransactionHistory) {
                        composable<AllTransactionHistory> {
                            BankingDestination(navController, it, width, checkNotNull(currentBanking), interact)
                        }
                        composable<AccountTransactionHistory> {
                            BankingDestination(navController, it, width, checkNotNull(currentBanking), interact)
                        }
                        composable<TransactionDetails> {
                            BankingDestination(navController, it, width, checkNotNull(currentBanking), interact)
                        }
                    }
                }
            }
        }
    }
}

// Destination changes are synchronous. Outgoing compositions can remain alive during fades.
@Composable
private fun BindFinancialObservers(controller: NavHostController, factory: ViewModelProvider.Factory) {
    DisposableEffect(controller, factory) {
        var activeCards: CardsViewModel? = null
        var activeAccounts: AccountsViewModel? = null
        var activeTransactions: TransactionsViewModel? = null
        var activeTransfer: TransferViewModel? = null
        val listener = NavController.OnDestinationChangedListener { nav, destination, _ ->
            // The published back-stack flow updates after this listener. Resolve owners from the live queue.
            val home = ViewModelProvider(nav.getBackStackEntry(nav.graph.findStartDestination().id), factory)[HomeViewModel::class]
            val graph = destination.parent
            if (graph?.hasRoute<Cards>() != true) {
                activeCards?.pause()
                activeCards = null
            }
            if (graph?.hasRoute<TransferGraph>() == true) {
                home.setActive(false)
                activeAccounts?.setActive(false)
                activeTransactions?.deactivate()
                activeTransactions = null
                val model = ViewModelProvider(nav.getBackStackEntry(graph.id), factory)[TransferViewModel::class]
                activeTransfer = model
                model.show(nav.transferDestination(checkNotNull(nav.currentBackStackEntry)))
                return@OnDestinationChangedListener
            }
            activeTransfer?.deactivate()
            activeTransfer = null
            if (graph?.hasRoute<TransactionsGraph>() == true) {
                home.setActive(false)
                activeAccounts?.setActive(false)
                val model = ViewModelProvider(nav.getBackStackEntry(graph.id), factory)[TransactionsViewModel::class]
                activeTransactions = model
                model.show(nav.transactionsDestination(checkNotNull(nav.currentBackStackEntry)))
                return@OnDestinationChangedListener
            }
            activeTransactions?.deactivate()
            activeTransactions = null
            if (graph?.hasRoute<Cards>() == true) {
                home.setActive(false)
                activeAccounts?.deactivate()
                activeAccounts = null
                val model = ViewModelProvider(nav.getBackStackEntry(graph.id), factory)[CardsViewModel::class]
                activeCards = model
                val details = destination.hasRoute<CardDetails>()
                model.show(details, if (details) nav.currentBackStackEntry?.routeOrNull<CardDetails>()?.cardId() else null)
            } else if (graph?.hasRoute<AccountsGraph>() == true) {
                home.setActive(false)
                val accounts = ViewModelProvider(nav.getBackStackEntry(graph.id), factory)[AccountsViewModel::class]
                activeAccounts = accounts
                accounts.setActive(true)
                if (destination.hasRoute<AccountList>()) {
                    accounts.showList()
                } else {
                    accounts.showDetails(nav.currentBackStackEntry?.detailId())
                }
            } else {
                activeAccounts?.deactivate()
                activeAccounts = null
                home.setActive(destination.hasRoute<Home>())
            }
        }
        controller.addOnDestinationChangedListener(listener)
        onDispose { controller.removeOnDestinationChangedListener(listener) }
    }
}

private inline fun <reified T : Any> NavBackStackEntry.routeOrNull(): T? = try {
    toRoute<T>()
} catch (_: IllegalArgumentException) {
    null
} catch (_: IllegalStateException) {
    null
}

private fun NavBackStackEntry.detailId(): AccountId? = routeOrNull<AccountDetails>()?.accountId()

// A restored detail can have both a history parent and an Account Details grandparent.
// Resolve by destination ID so this also works before the back-stack flow publishes.
private fun NavController.accountAncestor(): NavBackStackEntry? {
    val accounts = graph.findNode<AccountsGraph>() as NavGraph
    val id = checkNotNull(accounts.findNode<AccountDetails>()).id
    return try {
        getBackStackEntry(id)
    } catch (_: IllegalArgumentException) {
        null // The Home path has no Account Details entry.
    }
}

/** Derive the scope from the live stack, including on restore. A detail cannot widen its parent. */
private fun NavController.transactionsDestination(entry: NavBackStackEntry): TransactionsDestination {
    val previous = previousBackStackEntry
    val details = entry.destination.hasRoute<TransactionDetails>()
    val origin = if (details) previous else entry
    val accountHistory = origin?.destination?.hasRoute<AccountTransactionHistory>() == true
    val allHistory = origin?.destination?.hasRoute<AllTransactionHistory>() == true
    val sourceAccount = when {
        previous?.destination?.hasRoute<AccountDetails>() == true -> previous
        details && (accountHistory || allHistory) -> accountAncestor()
        else -> null
    }
    val fixed = accountHistory || sourceAccount != null
    val account = when {
        accountHistory -> origin?.routeOrNull<AccountTransactionHistory>()?.accountId()?.takeIf {
            sourceAccount == null || sourceAccount.detailId() == it
        }
        details && !allHistory -> sourceAccount?.detailId()
        else -> null
    }
    val selected = if (details) {
        entry.routeOrNull<TransactionDetails>()?.transactionId()?.takeIf {
            if (fixed) it.accountId == account else allHistory || origin?.destination?.hasRoute<Home>() == true
        }
    } else {
        null
    }
    return TransactionsDestination(
        history = allHistory || accountHistory,
        fixed = fixed,
        accountId = account,
        details = details,
        transactionId = selected,
    )
}

private fun NavController.transferDestination(entry: NavBackStackEntry): TransferDestination = when {
    entry.destination.hasRoute<TransferDraft>() -> TransferDestination.Draft
    entry.destination.hasRoute<TransferFromAccount>() -> TransferDestination.FromAccount(
        entry.routeOrNull<TransferFromAccount>()?.source(accountAncestor()?.detailId()),
    )
    entry.destination.hasRoute<TransferReview>() -> TransferDestination.Review
    entry.destination.hasRoute<TransferActivity>() -> TransferDestination.Activity
    entry.destination.hasRoute<TransferResult>() ->
        TransferDestination.Result(decodeOperation(entry.routeOrNull<TransferResult>()?.operationId))
    entry.destination.hasRoute<TransferReceipt>() ->
        TransferDestination.Receipt(decodeOperation(entry.routeOrNull<TransferReceipt>()?.operationId))
    else -> TransferDestination.Recovery(decodeOperation(entry.routeOrNull<TransferRecovery>()?.operationId))
}

private fun NavController.openTransferStep(step: TransferDestination, origin: NavBackStackEntry) {
    if (currentBackStackEntry !== origin) return
    when (step) {
        TransferDestination.Review -> navigate(TransferReview)
        TransferDestination.Activity -> navigate(TransferActivity)
        is TransferDestination.Recovery -> step.id?.let { navigate(TransferRecovery(it.value)) }
        is TransferDestination.Receipt -> step.id?.let { navigate(TransferReceipt(it.value)) }
        is TransferDestination.Result -> step.id?.let {
            navigate(TransferResult(it.value)) {
                popUpTo(origin.destination.id) { inclusive = true }
            }
        }
        else -> Unit // New drafts originate only in Home and Account Details.
    }
}

@Composable
private fun BankingDestination(
    controller: NavHostController,
    entry: NavBackStackEntry,
    width: VaultroidWidth,
    factory: ViewModelProvider.Factory,
    onInteraction: () -> Boolean,
) {
    val current by controller.currentBackStackEntryAsState()
    if (current !== entry || controller.currentBackStackEntry !== entry) return
    val root = remember(entry) { controller.getBackStackEntry(controller.graph.id) }
    val visibility = ViewModelProvider(root, factory)[AmountVisibilityViewModel::class]
    val collected by visibility.visible.collectAsStateWithLifecycle()
    val visible = collected && visibility.canShow()
    fun interact() = controller.currentBackStackEntry === entry && onInteraction()
    fun open(id: AccountId) {
        if (controller.currentBackStackEntry === entry) {
            controller.navigate(AccountDetails(id)) { launchSingleTop = true }
        }
    }
    fun openTransaction(id: TransactionId) {
        if (controller.currentBackStackEntry === entry) {
            controller.navigate(TransactionDetails(id)) { launchSingleTop = true }
        }
    }
    if (entry.destination.hasRoute<Home>()) {
        HomeRoute(
            viewModel = ViewModelProvider(entry, factory)[HomeViewModel::class],
            width = width,
            onInteraction = ::interact,
            amountsVisible = visible,
            onToggleAmounts = visibility::toggle,
            onViewAll = {
                if (controller.currentBackStackEntry === entry) controller.navigate(AccountsGraph)
            },
            onAccount = ::open,
            onTransfer = { if (controller.currentBackStackEntry === entry) controller.navigate(TransferGraph) },
            onViewAllTransactions = {
                if (controller.currentBackStackEntry === entry) controller.navigate(AllTransactionHistory)
            },
            onTransaction = ::openTransaction,
        )
    } else if (entry.destination.parent?.hasRoute<Cards>() == true) {
        val graph = remember(entry) { controller.getBackStackEntry(checkNotNull(entry.destination.parent).id) }
        val details = entry.destination.hasRoute<CardDetails>()
        CardsRoute(
            viewModel = ViewModelProvider(graph, factory)[CardsViewModel::class],
            width = width,
            details = details,
            id = if (details) entry.routeOrNull<CardDetails>()?.cardId() else null,
            onInteraction = ::interact,
            onDetails = { id ->
                if (controller.currentBackStackEntry === entry) {
                    controller.navigate(CardDetails(id)) { launchSingleTop = true }
                }
            },
            onBack = { if (controller.currentBackStackEntry === entry) controller.popBackStack() },
            backHandler = { handler -> BackHandler(onBack = handler) },
        )
    } else if (entry.destination.parent?.hasRoute<AccountsGraph>() == true) {
        val graph = remember(entry) { controller.getBackStackEntry(checkNotNull(entry.destination.parent).id) }
        val details = entry.destination.hasRoute<AccountDetails>()
        AccountsRoute(
            viewModel = ViewModelProvider(graph, factory)[AccountsViewModel::class],
            width = width,
            details = details,
            id = if (details) entry.detailId() else null,
            amountsVisible = visible,
            onToggleAmounts = visibility::toggle,
            onInteraction = ::interact,
            onAccount = ::open,
            onSend = { id ->
                if (controller.currentBackStackEntry === entry && entry.detailId() == id) {
                    controller.navigate(TransferFromAccount(id))
                }
            },
            onViewAllTransactions = { id ->
                if (controller.currentBackStackEntry === entry) controller.navigate(AccountTransactionHistory(id))
            },
            onTransaction = ::openTransaction,
            onBack = { controller.popBackStack() },
        )
    } else if (entry.destination.parent?.hasRoute<TransferGraph>() == true) {
        val graph = remember(entry) { controller.getBackStackEntry(checkNotNull(entry.destination.parent).id) }
        TransferRoute(
            viewModel = ViewModelProvider(graph, factory)[TransferViewModel::class],
            width = width,
            destination = remember(entry) { controller.transferDestination(entry) },
            amountsVisible = visible,
            canShow = visibility::canShow,
            onToggleAmounts = visibility::toggle,
            onInteraction = ::interact,
            onNavigate = { controller.openTransferStep(it, entry) },
            onBack = { if (controller.currentBackStackEntry === entry) controller.popBackStack() },
            onDone = {
                if (controller.currentBackStackEntry === entry) controller.popBackStack<TransferGraph>(inclusive = true)
            },
            backHandler = { handler -> BackHandler(onBack = handler) },
        )
    } else {
        val graph = remember(entry) { controller.getBackStackEntry(checkNotNull(entry.destination.parent).id) }
        val model = ViewModelProvider(graph, factory)[TransactionsViewModel::class]
        val snapshot by model.state.collectAsStateWithLifecycle()
        BackHandler(enabled = snapshot.history.draft != null) {
            if (interact()) model.dismissFilters(snapshot)
        }
        TransactionsRoute(
            viewModel = model,
            width = width,
            destination = remember(entry) { controller.transactionsDestination(entry) },
            amountsVisible = visible,
            onToggleAmounts = visibility::toggle,
            onInteraction = ::interact,
            onTransaction = ::openTransaction,
            onBack = { controller.popBackStack() },
        )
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
