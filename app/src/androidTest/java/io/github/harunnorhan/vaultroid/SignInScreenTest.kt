package io.github.harunnorhan.vaultroid

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.autofill.FillableData
import androidx.compose.ui.autofill.createFromText
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.harunnorhan.vaultroid.core.data.auth.DemoAuthFixture
import io.github.harunnorhan.vaultroid.core.data.auth.DemoAuthRepository
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidTheme
import io.github.harunnorhan.vaultroid.core.domain.auth.AuthRepository
import io.github.harunnorhan.vaultroid.core.domain.auth.AuthResult
import io.github.harunnorhan.vaultroid.core.domain.auth.DemoIdentity
import io.github.harunnorhan.vaultroid.feature.auth.SignInScreen
import io.github.harunnorhan.vaultroid.feature.auth.SignInUiState
import io.github.harunnorhan.vaultroid.feature.auth.SignInViewModel
import io.github.harunnorhan.vaultroid.startup.StartupState
import kotlinx.coroutines.CompletableDeferred
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SignInScreenTest {
    @get:Rule
    val compose = createComposeRule()
    private var now = 0L
    private var auth = SignInViewModel(DemoAuthRepository()) { now }

    @After
    fun endSession() {
        compose.runOnUiThread { auth.revoke() }
    }

    @Test
    fun lockedFormAnnouncesTimeoutAndAllowsRetryAtDoubleTextInAShortWindow() {
        lockAfterInactivity()
        compose.setContent {
            TestViewport(320.dp, 320.dp) { VaultroidApp(auth, testHomeContent) }
        }
        val announcement = SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)
        compose.onNodeWithText("Session locked").performScrollTo().assertIsDisplayed()
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)).assert(announcement)
        compose.onNodeWithText("timed out due to inactivity", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Sign In").assertDoesNotExist()
        listOf("auth_identifier", "auth_password", "auth_fill_demo", "auth_submit", "auth_logout").forEach {
            compose.onNodeWithTag(it).performScrollTo().assertIsDisplayed().assertIsEnabled()
                .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        }
        compose.onNodeWithText("Log out").assertExists()
        compose.onNodeWithTag("auth_fill_demo").performScrollTo().performClick()
        compose.onNodeWithTag("auth_password").performScrollTo().performTextReplacement("incorrect")
        compose.onNodeWithText("Unlock").performScrollTo().performClick()
        compose.onNodeWithText("Incorrect demo details. Try again.").performScrollTo().assertIsDisplayed()
            .assert(announcement)
        compose.onNodeWithText("Session locked").assertExists()
        compose.onNodeWithText("Home").assertDoesNotExist()
        val password = compose.onNodeWithTag("auth_password").fetchSemanticsNode()
        assertTrue(password.config[SemanticsProperties.InputText].text.isEmpty())
        compose.onNodeWithTag("auth_fill_demo").performScrollTo().performClick()
        compose.onNodeWithText("Unlock").performScrollTo().performClick()
        compose.onNodeWithText("Session locked").assertDoesNotExist()
        compose.onNodeWithText("Profile").assertExists()
    }

    @Test
    fun differentIdentityCannotUnlockAndPendingRetryCanBeLoggedOut() {
        val original = AuthResult.Success(DemoIdentity("original-subject"))
        var response: CompletableDeferred<AuthResult>? = null
        val repository = object : AuthRepository {
            override suspend fun signIn(identifier: String, password: String) = response?.await() ?: original
        }
        auth = SignInViewModel(repository) { now }
        lockAfterInactivity()
        compose.setContent { VaultroidApp(auth, testHomeContent) }
        fun startUnlock(): CompletableDeferred<AuthResult> {
            val pending = CompletableDeferred<AuthResult>()
            compose.runOnIdle { response = pending }
            compose.onNodeWithTag("auth_fill_demo").performScrollTo().performClick()
            compose.onNodeWithTag("auth_submit").performScrollTo().performClick()
            return pending
        }
        val mismatch = startUnlock()
        compose.onNodeWithTag("auth_submit").assertIsNotEnabled()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Unlocking…"))
        listOf("auth_identifier", "auth_password", "auth_fill_demo").forEach {
            compose.onNodeWithTag(it).assertIsNotEnabled()
        }
        compose.runOnIdle { mismatch.complete(AuthResult.Success(DemoIdentity("different-subject"))) }
        compose.onNodeWithText("Incorrect demo details. Try again.").assertExists()
        compose.onNodeWithText("Session locked").assertExists()
        compose.onNodeWithText("Home").assertDoesNotExist()

        val retry = startUnlock()
        compose.onNodeWithTag("auth_logout").performScrollTo().assertIsEnabled().performClick()
        compose.runOnIdle { retry.complete(original) }
        compose.onNodeWithText("Session locked").assertDoesNotExist()
        compose.onNodeWithText("Beyond Banking.").assertExists()
        compose.onNodeWithText("Home").assertDoesNotExist()
        for (tag in listOf("auth_identifier", "auth_password")) {
            val editor = compose.onNodeWithTag(tag).fetchSemanticsNode()
            assertTrue(editor.config[SemanticsProperties.InputText].text.isEmpty())
        }
    }

    private fun lockAfterInactivity() {
        compose.runOnUiThread {
            auth.submit(DemoAuthFixture.email, DemoAuthFixture.password)
            now = 300_000L
            auth.checkExpiry()
        }
    }

    @Test
    fun fillingIsNotAGrantAndInvalidInputCannotOpenTheShell() {
        compose.setContent { VaultroidApp(auth, testHomeContent) }
        compose.onNodeWithTag("auth_fill_demo").performScrollTo().performClick()
        compose.onNodeWithText("Home").assertDoesNotExist()
        compose.onNodeWithTag("auth_password").performScrollTo().performTextReplacement("incorrect")
        compose.onNodeWithTag("auth_submit").performScrollTo().performClick()
        compose.onNodeWithText("Incorrect demo details. Try again.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Home").assertDoesNotExist()
        compose.onNodeWithTag("auth_submit").performScrollTo().performClick()
        compose.onNodeWithText("Enter your password.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("auth_fill_demo").performScrollTo().performClick()
        compose.onNodeWithTag("auth_submit").performScrollTo().performClick()
        compose.onNodeWithText("Profile").assertExists()
    }

    @Test
    fun unavailableActionsAreDisabledAndAllInteractiveTargetsFitAtDoubleText() {
        compose.setContent {
            TestViewport(320.dp, 320.dp) { VaultroidApp(auth, testHomeContent) }
        }
        listOf("auth_fill_demo", "auth_identifier", "auth_password", "auth_submit").forEach {
            compose.onNodeWithTag(it).performScrollTo().assertIsDisplayed()
                .assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
        }
        compose.onNodeWithContentDescription("Show password").performScrollTo()
            .assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
        listOf("Create Account", "Forgot Password").forEach {
            compose.onNodeWithText(it).performScrollTo().assertIsDisplayed().assertIsNotEnabled()
        }
        listOf("Fingerprint sign-in", "Face sign-in").forEach {
            compose.onNodeWithContentDescription(it).performScrollTo().assertIsDisplayed().assertIsNotEnabled()
        }
        compose.onNodeWithTag("auth_fill_demo").performScrollTo().performClick()
        compose.onNodeWithTag("auth_submit").performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithText("Profile").assertExists()
    }

    @Test
    fun passwordToggleRetainsPasswordSemanticsAndNeverExposesTextToDiagnostics() {
        compose.setContent { VaultroidApp(auth, testHomeContent) }
        compose.onNodeWithTag("auth_fill_demo").performScrollTo().performClick()
        for (label in listOf("Show password", "Hide password")) {
            compose.onNodeWithContentDescription(label).performScrollTo().performClick()
            val field = compose.onNodeWithTag("auth_password")
            field.assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Password))
            for (tag in listOf("auth_identifier", "auth_password")) {
                val node = compose.onNodeWithTag(tag)
                val config = node.fetchSemanticsNode().config
                for (key in listOf(SemanticsProperties.EditableText, SemanticsProperties.InputText)) {
                    val text = config[key].text
                    assertTrue(text.isNotEmpty() && text.all { it == '•' })
                }
                val layouts = mutableListOf<TextLayoutResult>()
                node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
                assertTrue(layouts.isEmpty())
            }
        }
        compose.onNodeWithContentDescription("Show password").assertExists()
    }

    @Test
    @OptIn(ExperimentalTestApi::class)
    fun identifierReviewFollowsEditingWithoutPublishingTheIdentifierOrReviewingPasswords() {
        compose.setContent { VaultroidApp(auth, testHomeContent) }
        val identifier = compose.onNodeWithTag("auth_identifier")
        identifier.performScrollTo().performClick().performTextReplacement("ab3")
        val last = compose.onNodeWithContentDescription("After character 3, DIGIT THREE")
        last.assertDoesNotExist()
        fun review(label: String) {
            val actions = identifier.fetchSemanticsNode().config[SemanticsActions.CustomActions]
            compose.runOnIdle { assertTrue(actions.single { it.label == label }.action()) }
        }
        review("Review identifier characters")
        last.assertExists()
        identifier.performSemanticsAction(SemanticsActions.SetSelection) { assertTrue(it(2, 2, false)) }
        compose.onNodeWithContentDescription("After character 2, LATIN SMALL LETTER B").assertExists()
        identifier.performKeyInput { pressKey(Key.Backspace) }
        compose.onNodeWithContentDescription("After character 1, LATIN SMALL LETTER A").assertExists()
        identifier.performKeyInput { pressKey(Key.C) }
        val corrected = compose.onNodeWithContentDescription("After character 2, LATIN SMALL LETTER C")
        corrected.assertExists()
        val config = identifier.fetchSemanticsNode().config
        assertTrue(config[SemanticsProperties.EditableText].text == "•••")
        assertTrue(!config.toString().contains("ac3"))
        review("Stop identifier review")
        corrected.assertDoesNotExist()
        review("Review identifier characters")
        corrected.assertExists()
        identifier.performImeAction()
        corrected.assertDoesNotExist()
        val password = compose.onNodeWithTag("auth_password").assertIsFocused()
        val actions = password.fetchSemanticsNode().config
        assertTrue(
            !actions.contains(SemanticsActions.CustomActions) ||
                actions[SemanticsActions.CustomActions].none { it.label == "Review identifier characters" },
        )
    }

    @Test
    fun neitherCredentialAcceptsPlatformAutofill() {
        compose.setContent { VaultroidApp(auth, testHomeContent) }
        val fill = requireNotNull(FillableData.createFromText("unrequested"))
        for (tag in listOf("auth_identifier", "auth_password")) {
            val field = compose.onNodeWithTag(tag)
            field.performSemanticsAction(SemanticsActions.OnFillData) { assertTrue(!it(fill)) }
            assertTrue(field.fetchSemanticsNode().config[SemanticsProperties.InputText].text.isEmpty())
        }
    }

    @Test
    fun imeNextMovesToPasswordAndDoneValidatesBeforeSubmission() {
        compose.setContent { VaultroidApp(auth, testHomeContent) }
        val identifier = compose.onNodeWithTag("auth_identifier")
        identifier.performScrollTo().performClick()
        identifier.performTextReplacement("invalid")
        identifier.performImeAction()
        compose.onNodeWithTag("auth_password").assertIsFocused().performImeAction()
        compose.onNodeWithText("Enter a valid email or phone number.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Enter your password.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Home").assertDoesNotExist()
    }

    @Test
    fun savedInstanceStateRestoresNeitherCredentialsNorVisibility() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent { VaultroidApp(auth, testHomeContent) }
        compose.onNodeWithTag("auth_fill_demo").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Show password").performScrollTo().performClick()
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithContentDescription("Show password").assertExists()
        compose.onNodeWithTag("auth_submit").performScrollTo().performClick()
        compose.onNodeWithText("Enter your password.").assertExists()
        compose.onNodeWithText("Enter your email or phone number.").assertExists()
    }

    @Test
    @OptIn(ExperimentalTestApi::class)
    fun abandoningCredentialsClearsBothUndoStacksAndRemasksThePassword() {
        compose.setContent { VaultroidApp(auth, testHomeContent) }
        compose.onNodeWithTag("auth_fill_demo").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Show password").performScrollTo().performClick()
        compose.runOnIdle { auth.abandon() }
        compose.onNodeWithContentDescription("Show password").assertExists()
        for (tag in listOf("auth_identifier", "auth_password")) {
            val node = compose.onNodeWithTag(tag)
            node.performScrollTo().performClick()
            node.performKeyInput {
                keyDown(Key.CtrlLeft)
                pressKey(Key.Z)
                keyUp(Key.CtrlLeft)
            }
            assertTrue(node.fetchSemanticsNode().config[SemanticsProperties.InputText].text.isEmpty())
        }
    }

    @Test
    fun pendingSubmissionDisablesBothActionsAndCredentialEditing() {
        compose.setContent {
            VaultroidTheme {
                SignInScreen(
                    state = SignInUiState(isSubmitting = true),
                    onSubmit = { _, _ -> error("Unexpected submission") },
                    onInputChanged = {},
                    onAbandon = {},
                    fillDemo = { error("Unexpected fill") },
                    onLogout = { error("Unexpected logout") },
                )
            }
        }
        listOf("auth_submit", "auth_fill_demo", "auth_identifier", "auth_password").forEach {
            compose.onNodeWithTag(it).assertIsNotEnabled()
        }
    }

    @Test
    fun pendingStartupRecoveryAndOnboardingTakePriorityEvenWithALiveGrant() {
        val startup = mutableStateOf<StartupState>(StartupState.Loading)
        compose.runOnUiThread { auth.submit(DemoAuthFixture.email, DemoAuthFixture.password) }
        compose.setContent { VaultroidApp(auth, testHomeContent, startupState = startup.value) }
        compose.onNodeWithText("Home").assertDoesNotExist()
        compose.runOnIdle { startup.value = StartupState.ReadError() }
        compose.onNodeWithText("Retry").assertIsDisplayed()
        compose.onNodeWithText("Home").assertDoesNotExist()
        compose.runOnIdle { startup.value = StartupState.Onboarding() }
        compose.onNodeWithText("Skip").assertIsDisplayed()
        compose.onNodeWithText("Home").assertDoesNotExist()
    }
}
