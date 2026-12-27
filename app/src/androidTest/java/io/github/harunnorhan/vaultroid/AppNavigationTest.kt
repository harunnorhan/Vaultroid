package io.github.harunnorhan.vaultroid

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.test.espresso.Espresso.pressBack
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.harunnorhan.vaultroid.core.data.auth.DemoAuthFixture
import io.github.harunnorhan.vaultroid.core.data.auth.DemoAuthRepository
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidTheme
import io.github.harunnorhan.vaultroid.feature.auth.SignInViewModel
import io.github.harunnorhan.vaultroid.navigation.ProtectedShell
import kotlin.math.floor
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppNavigationTest {
    private var now = 0L
    private val auth = SignInViewModel(DemoAuthRepository()) { now }

    @get:Rule
    val compose = createComposeRule()

    @After
    fun endSession() {
        compose.runOnUiThread { auth.revoke() }
    }

    @Test
    fun allTabsAreReachableAndLabeledAt320DpWithDoubleText() {
        compose.runOnUiThread { auth.grantDemoAccess() }
        compose.setContent {
            TestViewport(320.dp, 300.dp) { VaultroidApp(auth) }
        }

        compose.onNode(horizontalScroll).assertExists()
        assertDestination("Home")
        destinations.forEach { name ->
            navigationItem(name).performScrollTo()
            assertNavigationItemFits(name, singleLine = true)
            select(name)
            assertDestination(name)
        }
        pressBack()
        assertDestination("Home")
        assertNavigationItemFits("Home", singleLine = true)
    }

    @Test
    fun allTabsFitWithoutScrollingAt320DpWithNormalText() {
        compose.runOnUiThread { auth.grantDemoAccess() }
        compose.setContent {
            TestViewport(320.dp, 300.dp, fontScale = 1f) { VaultroidApp(auth) }
        }

        compose.onNode(horizontalScroll).assertDoesNotExist()
        val labels = compose.onAllNodes(hasClickAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected))
            .fetchSemanticsNodes()
            .flatMap { node -> node.config[SemanticsProperties.Text].map { it.text } }
        assertEquals(destinations, labels)
        destinations.forEach { assertNavigationItemFits(it, singleLine = true) }
    }

    @Test
    fun resizingToScrollableBarKeepsTheSelectedTabVisible() {
        val width = mutableStateOf(592.dp)
        compose.runOnUiThread { auth.grantDemoAccess() }
        compose.setContent {
            TestViewport(width.value, 400.dp) { VaultroidApp(auth) }
        }
        compose.onNode(horizontalScroll).assertDoesNotExist()
        select("Profile")

        compose.runOnIdle { width.value = 320.dp }

        compose.onNode(horizontalScroll).assertExists()
        assertDestination("Profile")
        assertNavigationItemFits("Profile", singleLine = true)
    }

    @Test
    fun allRailItemsRemainReachableAt600DpWithShortHeightAndDoubleText() {
        compose.runOnUiThread { auth.grantDemoAccess() }
        compose.setContent {
            TestViewport(600.dp, 248.dp) { VaultroidApp(auth) }
        }

        destinations.forEach { name ->
            navigationItem(name).performScrollTo()
            assertNavigationItemFits(name)
            select(name)
            assertDestination(name)
        }
    }

    @Test
    fun tabReselectionDoesNotDuplicateTheBackStack() {
        compose.runOnUiThread { auth.grantDemoAccess() }
        compose.setContent { VaultroidApp(auth) }

        select("Cards")
        select("Analytics")
        select("Analytics")
        pressBack()
        assertDestination("Home")
    }

    @Test
    fun tabSwitchRestoresSavedStateForThatTab() {
        lateinit var controller: NavHostController
        compose.setContent {
            val navController = rememberNavController()
            SideEffect { controller = navController }
            VaultroidTheme { ProtectedShell(navController, onInteraction = { true }, onLogout = {}) }
        }

        select("Cards")
        compose.runOnIdle {
            requireNotNull(controller.currentBackStackEntry).savedStateHandle["testValue"] = "cards"
        }
        select("Analytics")
        compose.runOnIdle {
            requireNotNull(controller.currentBackStackEntry).savedStateHandle["testValue"] = "analytics"
        }
        select("Cards")
        assertDestination("Cards")
        compose.runOnIdle {
            assertEquals("cards", controller.currentBackStackEntry?.savedStateHandle?.get<String>("testValue"))
        }
        select("Analytics")
        compose.runOnIdle {
            assertEquals("analytics", controller.currentBackStackEntry?.savedStateHandle?.get<String>("testValue"))
        }
    }

    @Test
    fun windowResizeKeepsCurrentDestinationAndTabSelection() {
        val width = mutableStateOf(320.dp)
        compose.runOnUiThread { auth.grantDemoAccess() }
        compose.setContent {
            TestViewport(width.value, 480.dp) { VaultroidApp(auth) }
        }

        navigationItem("More").performScrollTo()
        select("More")
        compose.runOnIdle { width.value = 840.dp }
        assertDestination("More")
        compose.runOnIdle { width.value = 320.dp }
        assertDestination("More")
        pressBack()
        assertDestination("Home")
    }

    @Test
    fun savedNavigationRestoresWhileAccessIsGranted() {
        compose.runOnUiThread { auth.grantDemoAccess() }
        val restoration = StateRestorationTester(compose)
        restoration.setContent { VaultroidApp(auth) }

        select("Cards")
        select("Profile")
        restoration.emulateSavedInstanceStateRestore()
        assertDestination("Profile")
        pressBack()
        assertDestination("Home")
    }

    @Test
    fun revokingAccessDiscardsProtectedNavigation() {
        compose.runOnUiThread { auth.grantDemoAccess() }
        compose.setContent { VaultroidApp(auth) }

        select("Analytics")
        select("Profile")
        compose.runOnIdle { auth.revoke() }
        assertSignedOut()
        compose.runOnIdle { auth.grantDemoAccess() }
        assertDestination("Home")
    }

    @Test
    fun restoredProtectedStackCannotOverrideSignedOutAccess() {
        var currentOwner = auth
        compose.runOnUiThread { auth.grantDemoAccess() }
        val restoration = StateRestorationTester(compose)
        restoration.setContent { VaultroidApp(currentOwner) }

        select("Profile")
        // The previously active host is still protected when its navigation state is saved.
        currentOwner = SignInViewModel(DemoAuthRepository())
        try {
            restoration.emulateSavedInstanceStateRestore()
            assertSignedOut()
            compose.runOnIdle { currentOwner.grantDemoAccess() }
            assertDestination("Home")
        } finally {
            compose.runOnUiThread { currentOwner.revoke() }
        }
    }

    @Test
    fun expiredTabActionLocksAndUnlockCannotRestoreOldTabsOrAcceptStaleLogout() {
        compose.runOnUiThread { auth.grantDemoAccess() }
        val restoration = StateRestorationTester(compose)
        restoration.setContent { VaultroidApp(auth) }
        select("Cards")
        select("Profile")
        val staleLogout = requireNotNull(
            compose.onNodeWithTag("profile_logout").fetchSemanticsNode().config[SemanticsActions.OnClick].action,
        )

        // The deadline has passed, but no timer callback or lifecycle event has run.
        compose.runOnIdle { now = 300_000L }
        select("Analytics")
        assertLocked()
        restoration.emulateSavedInstanceStateRestore()
        assertLocked()
        val staleLockedLogout = requireNotNull(
            compose.onNodeWithTag("auth_logout").fetchSemanticsNode().config[SemanticsActions.OnClick].action,
        )
        compose.onNodeWithTag("auth_fill_demo").performScrollTo().performClick()
        compose.onNodeWithTag("auth_submit").performScrollTo().performClick()
        assertDestination("Home")
        compose.runOnIdle { staleLogout() }
        compose.runOnIdle { staleLockedLogout() }
        assertDestination("Home")
        select("More")
        pressBack()
        assertDestination("Home")
    }

    @Test
    fun restoredProtectedStackCannotOverrideALockedOwnerOrSurviveLogout() {
        var currentOwner = auth
        compose.runOnUiThread { auth.grantDemoAccess() }
        val restoration = StateRestorationTester(compose)
        restoration.setContent { VaultroidApp(currentOwner) }
        select("Profile")

        // Restore the previously protected bundle against an owner already locked on return.
        val locked = SignInViewModel(DemoAuthRepository()) { now }
        compose.runOnIdle {
            locked.grantDemoAccess()
            locked.background()
            now = 30_000L
            locked.foreground()
            currentOwner = locked
        }
        try {
            restoration.emulateSavedInstanceStateRestore()
            assertLocked()
            compose.onNodeWithTag("auth_logout").performScrollTo().performClick()
            assertSignedOut()
            restoration.emulateSavedInstanceStateRestore()
            assertSignedOut()
            compose.runOnIdle { locked.grantDemoAccess() }
            assertDestination("Home")
        } finally {
            compose.runOnUiThread { locked.revoke() }
        }
    }

    @Test
    fun twoGrantsWithoutAnInterveningFrameStillUseDifferentTabStacks() {
        compose.runOnUiThread { auth.grantDemoAccess() }
        compose.setContent { VaultroidApp(auth) }
        select("Profile")
        compose.runOnIdle {
            auth.revoke()
            auth.grantDemoAccess()
        }
        assertDestination("Home")
    }

    @Test
    fun signedOutContentIsReachableAtDoubleTextSizeInAShortWindow() {
        compose.setContent {
            TestViewport(320.dp, 240.dp) { VaultroidApp(auth) }
        }

        compose.onNodeWithText("Beyond Banking.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Demo mode").performScrollTo().assertIsDisplayed()
        destinations.forEach { navigationItem(it).assertDoesNotExist() }
    }

    private fun select(name: String) {
        navigationItem(name).performClick()
    }

    private fun assertDestination(name: String) {
        compose.onNode(hasText(name) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
            .assertIsDisplayed()
        navigationItem(name).assertIsSelected()
    }

    private fun assertSignedOut() {
        compose.onNodeWithText("Beyond Banking.").assertIsDisplayed()
        compose.onNodeWithText("Demo mode").assertIsDisplayed()
        destinations.forEach { navigationItem(it).assertDoesNotExist() }
    }

    private fun assertLocked() {
        compose.onNodeWithText("Session locked").assertExists()
        compose.onNodeWithTag("profile_logout").assertDoesNotExist()
        destinations.forEach { compose.onNodeWithText(it).assertDoesNotExist() }
    }

    private fun assertNavigationItemFits(name: String, singleLine: Boolean = false) {
        navigationItem(name)
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
        val layouts = mutableListOf<TextLayoutResult>()
        val label = compose.onNode(hasText(name) and hasAnyAncestor(hasClickAction()), useUnmergedTree = true)
        label.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        assertFalse(name, layout.hasVisualOverflow)
        if (singleLine) {
            assertEquals("$name must stay on one line", 1, layout.lineCount)
            assertEquals(name.length, layout.getLineEnd(0, visibleEnd = true))
            val node = label.fetchSemanticsNode()
            assertTrue("$name must fit inside the scroll viewport", node.boundsInRoot.width >= node.size.width - 1)
        }
    }

    private fun navigationItem(name: String) = compose.onNode(hasText(name) and hasClickAction())

    private val destinations = listOf("Home", "Cards", "Analytics", "More", "Profile")
    private val horizontalScroll = SemanticsMatcher.keyIsDefined(SemanticsProperties.HorizontalScrollAxisRange)
}

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class AppNavigationMotionTest {
    private val auth = SignInViewModel(DemoAuthRepository())

    @get:Rule
    val compose = createComposeRule(effectContext = object : MotionDurationScale {
        override val scaleFactor = 0f
    })

    @After
    fun endSession() {
        compose.runOnUiThread { auth.revoke() }
    }

    @Test
    fun zeroMotionScaleFinishesTheTabTransitionWithoutTheNormalFade() {
        compose.runOnUiThread { auth.grantDemoAccess() }
        compose.setContent { VaultroidApp(auth) }
        val heading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
        compose.onNode(hasText("Home") and heading).assertIsDisplayed()

        compose.mainClock.autoAdvance = false
        compose.onNode(hasText("Cards") and hasClickAction()).performClick()
        compose.mainClock.advanceTimeBy(64)

        compose.onNode(hasText("Cards") and heading).assertIsDisplayed()
        compose.onNode(hasText("Home") and heading).assertDoesNotExist()
    }
}

private fun SignInViewModel.grantDemoAccess() = submit(DemoAuthFixture.email, DemoAuthFixture.password)

@Composable
internal fun TestViewport(width: Dp, height: Dp, fontScale: Float = 2f, content: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = minOf(
            LocalDensity.current.density,
            constraints.maxWidth / width.value,
            constraints.maxHeight / height.value,
        )
        // The fixture dimensions are multiples of eight. Keep their pixel rounding exact.
        val viewportDensity = floor(density * 8) / 8
        CompositionLocalProvider(LocalDensity provides Density(viewportDensity, fontScale)) {
            Box(Modifier.size(width, height)) { content() }
        }
    }
}
