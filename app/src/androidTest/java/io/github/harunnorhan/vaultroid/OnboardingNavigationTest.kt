package io.github.harunnorhan.vaultroid

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import androidx.test.espresso.Espresso.pressBack
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.harunnorhan.vaultroid.core.data.auth.DemoAuthRepository
import io.github.harunnorhan.vaultroid.feature.auth.SignInViewModel
import io.github.harunnorhan.vaultroid.startup.StartupState
import java.util.concurrent.atomic.AtomicBoolean
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OnboardingNavigationTest {
    private val auth = SignInViewModel(DemoAuthRepository())

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun nextSwipeAndBackUpdateTheSamePageAndIndicator() {
        var completions = 0
        compose.setContent {
            VaultroidApp(
                auth = auth,
                homeContent = testHomeContent,
                startupState = StartupState.Onboarding(),
                onCompleteOnboarding = { completions++ },
            )
        }

        assertPage(1, "Modern Banking Experience.")
        compose.onNodeWithContentDescription("Next").assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp).performClick()
        assertPage(2, "Security and Control.")
        compose.onNodeWithTag("onboarding_pager").performTouchInput { swipeLeft() }
        assertPage(3, "Understand Your Spending.")
        pressBack()
        assertPage(2, "Security and Control.")
        compose.onNodeWithContentDescription("Next").performClick()
        compose.onNodeWithText("Get Started").assertHeightIsAtLeast(48.dp).performClick()
        compose.runOnIdle { assertEquals(1, completions) }
    }

    @Test
    fun incompleteOnboardingRestoresItsCurrentPage() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent { VaultroidApp(auth, testHomeContent, startupState = StartupState.Onboarding()) }

        compose.onNodeWithContentDescription("Next").performClick()
        assertPage(2, "Security and Control.")
        restoration.emulateSavedInstanceStateRestore()

        assertPage(2, "Security and Control.")
    }

    @Test
    fun skipWaitsForDurableCompletionAndTheCurrentPageCanRetryAfterFailure() {
        val state = mutableStateOf<StartupState>(StartupState.Onboarding())
        var completions = 0
        compose.setContent {
            VaultroidApp(
                auth = auth,
                homeContent = testHomeContent,
                startupState = state.value,
                onCompleteOnboarding = {
                    completions++
                    state.value = StartupState.Onboarding(isSaving = true)
                },
            )
        }

        compose.onNodeWithContentDescription("Next").performClick()
        compose.onNodeWithText("Skip").performClick()
        compose.onNodeWithText("Skip").assertIsNotEnabled()
        compose.onNodeWithText("Demo mode").assertDoesNotExist()

        compose.runOnIdle { state.value = StartupState.Onboarding(saveFailed = true) }
        assertPage(2, "Security and Control.")
        compose.onNodeWithText("Couldn’t save your progress. Try again.").assertIsDisplayed()
        compose.onNodeWithText("Skip").performClick()
        compose.runOnIdle {
            assertEquals(2, completions)
            state.value = StartupState.SignedOut
        }

        compose.onNodeWithText("Demo mode").assertIsDisplayed()
        compose.onNodeWithText("Skip").assertDoesNotExist()
    }

    @Test
    fun completedStateIgnoresSavedOnboardingNavigation() {
        val completedAtRestore = AtomicBoolean(false)
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            VaultroidApp(
                auth = auth,
                homeContent = testHomeContent,
                startupState = if (completedAtRestore.get()) StartupState.SignedOut else StartupState.Onboarding(),
            )
        }

        compose.onNodeWithContentDescription("Next").performClick()
        assertPage(2, "Security and Control.")
        completedAtRestore.set(true)
        restoration.emulateSavedInstanceStateRestore()

        compose.onNodeWithText("Demo mode").assertIsDisplayed()
        compose.onNodeWithText("Security and Control.").assertDoesNotExist()
        compose.onNodeWithText("Profile").assertDoesNotExist()
    }

    @Test
    fun loadingAndReadErrorDoNotComposeEitherDestination() {
        val startupState = mutableStateOf<StartupState>(StartupState.Loading)
        val ready = AtomicBoolean(false)
        compose.setContent {
            VaultroidApp(
                auth = auth,
                homeContent = testHomeContent,
                startupState = startupState.value,
                onRetryStartup = { startupState.value = StartupState.Onboarding() },
                onFirstContentReady = { ready.set(true) },
            )
        }

        compose.onNodeWithText("Demo mode").assertDoesNotExist()
        compose.onNodeWithText("Modern Banking Experience.").assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(false, ready.get())
            startupState.value = StartupState.ReadError()
        }
        compose.onNodeWithText("Couldn’t load your progress").assertIsDisplayed()
        compose.onNodeWithText("Demo mode").assertDoesNotExist()
        compose.onNodeWithText("Modern Banking Experience.").assertDoesNotExist()
        compose.runOnIdle { assertEquals(true, ready.get()) }

        compose.onNodeWithText("Retry").performClick()
        assertPage(1, "Modern Banking Experience.")
    }

    @Test
    fun shortCompactWindowKeepsTheContentAndActionsReachableAtDoubleTextSize() {
        compose.setContent {
            TestViewport(320.dp, 240.dp) {
                VaultroidApp(auth, testHomeContent, startupState = StartupState.Onboarding())
            }
        }

        compose.onNodeWithText("Modern Banking Experience.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("Next").performScrollTo().assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithContentDescription("Next").performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithText("Understand Your Spending.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Get Started").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp)
    }

    private fun assertPage(number: Int, heading: String) {
        compose.onNodeWithText(heading).assertIsDisplayed()
        compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Page $number of 3"))
            .assertIsDisplayed()
    }
}

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class OnboardingMotionTest {
    private val auth = SignInViewModel(DemoAuthRepository())

    @get:Rule
    val compose = createComposeRule(effectContext = object : MotionDurationScale {
        override val scaleFactor = 0f
    })

    @Test
    fun nextUsesAnImmediatePageChangeAtZeroMotionScale() {
        compose.setContent { VaultroidApp(auth, testHomeContent, startupState = StartupState.Onboarding()) }
        compose.onNodeWithText("Modern Banking Experience.").assertIsDisplayed()

        compose.mainClock.autoAdvance = false
        compose.onNodeWithContentDescription("Next").performClick()
        compose.mainClock.advanceTimeBy(64)

        compose.onNodeWithText("Security and Control.").assertIsDisplayed()
        compose.onNodeWithText("Modern Banking Experience.").assertDoesNotExist()
    }
}
