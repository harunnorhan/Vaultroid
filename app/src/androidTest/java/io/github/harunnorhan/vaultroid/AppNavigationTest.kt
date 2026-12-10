package io.github.harunnorhan.vaultroid

import android.content.Intent
import android.net.Uri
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
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.pressBack
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidTheme
import io.github.harunnorhan.vaultroid.navigation.ProtectedShell
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.floor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppNavigationTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun allTabsAreReachableAndLabeledAt320DpWithDoubleText() {
        compose.setContent {
            TestViewport(320.dp, 300.dp) { VaultroidApp(isAuthenticated = true) }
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
        compose.setContent {
            TestViewport(320.dp, 300.dp, fontScale = 1f) { VaultroidApp(isAuthenticated = true) }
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
        compose.setContent {
            TestViewport(width.value, 400.dp) { VaultroidApp(isAuthenticated = true) }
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
        compose.setContent {
            TestViewport(600.dp, 248.dp) { VaultroidApp(isAuthenticated = true) }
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
        compose.setContent { VaultroidApp(isAuthenticated = true) }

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
            VaultroidTheme { ProtectedShell(navController) }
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
        compose.setContent {
            TestViewport(width.value, 480.dp) { VaultroidApp(isAuthenticated = true) }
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
        val restoration = StateRestorationTester(compose)
        restoration.setContent { VaultroidApp(isAuthenticated = true) }

        select("Cards")
        select("Profile")
        restoration.emulateSavedInstanceStateRestore()
        assertDestination("Profile")
        pressBack()
        assertDestination("Home")
    }

    @Test
    fun revokingAccessDiscardsProtectedNavigation() {
        val access = mutableStateOf(true)
        compose.setContent { VaultroidApp(isAuthenticated = access.value) }

        select("Analytics")
        select("Profile")
        compose.runOnIdle { access.value = false }
        assertSignedOut()
        compose.runOnIdle { access.value = true }
        assertDestination("Home")
    }

    @Test
    fun restoredProtectedStackCannotOverrideSignedOutAccess() {
        val accessAtRestore = AtomicBoolean(true)
        val access = mutableStateOf<() -> Boolean>(accessAtRestore::get)
        val restoration = StateRestorationTester(compose)
        restoration.setContent { VaultroidApp(isAuthenticated = access.value()) }

        select("Profile")
        // The previously active host is still protected when its navigation state is saved.
        accessAtRestore.set(false)
        restoration.emulateSavedInstanceStateRestore()
        assertSignedOut()
        compose.runOnIdle { access.value = { true } }
        assertDestination("Home")
    }

    @Test
    fun activityIntentAndRecreationCannotOpenProtectedRoutes() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("vaultroid://profile"), context, MainActivity::class.java)
            .putExtra("isAuthenticated", true)
            .putExtra("route", "Profile")
        ActivityScenario.launch<MainActivity>(intent).use { scenario ->
            assertSignedOut()
            scenario.recreate()
            assertSignedOut()
        }
    }

    @Test
    fun signedOutContentIsReachableAtDoubleTextSizeInAShortWindow() {
        compose.setContent {
            TestViewport(320.dp, 240.dp) { VaultroidApp() }
        }

        compose.onNodeWithText("Beyond Banking.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Sign-in is not available yet.").performScrollTo().assertIsDisplayed()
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
        compose.onNodeWithText("Sign-in is not available yet.").assertIsDisplayed()
        destinations.forEach { navigationItem(it).assertDoesNotExist() }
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
    @get:Rule
    val compose = createComposeRule(effectContext = object : MotionDurationScale {
        override val scaleFactor = 0f
    })

    @Test
    fun zeroMotionScaleFinishesTheTabTransitionWithoutTheNormalFade() {
        compose.setContent { VaultroidApp(isAuthenticated = true) }
        val heading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
        compose.onNode(hasText("Home") and heading).assertIsDisplayed()

        compose.mainClock.autoAdvance = false
        compose.onNode(hasText("Cards") and hasClickAction()).performClick()
        compose.mainClock.advanceTimeBy(64)

        compose.onNode(hasText("Cards") and heading).assertIsDisplayed()
        compose.onNode(hasText("Home") and heading).assertDoesNotExist()
    }
}

@Composable
private fun TestViewport(width: Dp, height: Dp, fontScale: Float = 2f, content: @Composable () -> Unit) {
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
