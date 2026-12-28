package io.github.harunnorhan.vaultroid

import android.app.Dialog
import android.content.ClipData
import android.content.ClipboardManager
import android.view.View
import android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
import android.view.WindowManager.LayoutParams.FLAG_SECURE
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.harunnorhan.vaultroid.core.data.auth.DemoAuthFixture
import io.github.harunnorhan.vaultroid.core.data.auth.DemoAuthRepository
import io.github.harunnorhan.vaultroid.feature.auth.SignInViewModel
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AuthProtectionTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()
    private var now = 0L
    private val auth = SignInViewModel(DemoAuthRepository()) { now }

    @After
    fun endSession() {
        compose.runOnUiThread { auth.revoke() }
    }

    @Test
    fun lockProtectsAFreshWindowAndRestorationAndLogoutKeepCredentialsCovered() {
        val host = compose.activity
        // Start with a window that never showed Sign In. A retained secure flag cannot mask a missing lock request.
        compose.runOnUiThread { auth.submit(DemoAuthFixture.email, DemoAuthFixture.password) }
        val restoration = StateRestorationTester(compose)
        restoration.setContent { VaultroidApp(auth, testHomeContent) }
        compose.onNodeWithText("Profile").assertExists()
        compose.runOnIdle {
            assertFalse(host.window.attributes.flags and FLAG_SECURE != 0)
            auth.background()
            now = 30_000L
            auth.foreground()
        }
        compose.onNodeWithText("timed out while you were away", substring = true).assertExists()
        assertSecure(host)
        fill()
        reveal()
        assertSecure(host)
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("Session locked").assertExists()
        compose.onNodeWithContentDescription("Show password").assertExists()
        for (tag in listOf("auth_identifier", "auth_password")) {
            val editor = compose.onNodeWithTag(tag).fetchSemanticsNode()
            assertTrue(editor.config[SemanticsProperties.InputText].text.isEmpty())
        }
        assertSecure(host)
        compose.onNodeWithTag("auth_logout").performScrollTo().performClick()
        compose.onNodeWithText("Beyond Banking.").assertExists()
        assertSecure(host)
    }

    @Test
    fun protectionCoversEmptyFormPasteRevealClearAndFill() {
        val host = compose.activity
        compose.setContent {
            CompositionLocalProvider(LocalClipboard provides SyntheticClipboard) { VaultroidApp(auth, testHomeContent) }
        }
        compose.onNodeWithTag("auth_identifier").assertExists()
        assertSecure(host)
        val password = compose.onNodeWithTag("auth_password")
        password.performScrollTo().performSemanticsAction(SemanticsActions.PasteText) { assertTrue(it()) }
        assertTrue(password.fetchSemanticsNode().config[SemanticsProperties.InputText].text.isNotEmpty())
        assertSecure(host)
        reveal()
        assertSecure(host)
        password.performTextClearance()
        assertTrue(password.fetchSemanticsNode().config[SemanticsProperties.InputText].text.isEmpty())
        assertSecure(host)
        fill()
        assertSecure(host)
    }

    @Test
    fun leavingSignInPreservesPreexistingProtectionAndLaterWindowFlags() {
        val host = compose.activity
        compose.runOnUiThread { host.window.addFlags(FLAG_SECURE) }
        compose.setContent { VaultroidApp(auth, testHomeContent) }
        fill()
        compose.runOnUiThread { host.window.addFlags(FLAG_KEEP_SCREEN_ON) }
        signIn()
        compose.onNodeWithText("Profile").performClick()
        compose.runOnIdle {
            val flags = host.window.attributes.flags
            assertTrue(flags and FLAG_SECURE != 0)
            assertTrue(flags and FLAG_KEEP_SCREEN_ON != 0)
        }
    }

    @Test
    fun replacingTheFormDisarmsThePreviousInstancesPendingRelease() {
        val host = compose.activity
        val instance = mutableIntStateOf(0)
        compose.setContent { key(instance.intValue) { VaultroidApp(auth, testHomeContent) } }
        fill()
        compose.runOnIdle { instance.intValue++ }
        compose.onNodeWithTag("auth_identifier").assertExists()
        fill()
        reveal()
        assertSecure(host)
        signIn()
        compose.onNodeWithText("Profile").performClick()
        assertSecure(host)
    }

    @Test
    fun unavailableReplacementDrawKeepsProtectionWhenTheWindowBecomesVisibleAgain() {
        val host = compose.activity
        val form = compose.runOnUiThread {
            ComposeView(host).apply { setContent { VaultroidApp(auth, testHomeContent) } }.also { host.setContentView(it) }
        }
        fill()
        assertSecure(host)
        compose.runOnUiThread {
            host.window.decorView.visibility = View.INVISIBLE
            form.disposeComposition()
            host.setContentView(View(host))
        }
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        compose.runOnUiThread { host.window.decorView.visibility = View.VISIBLE }
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        assertSecure(host)
    }

    @Test
    fun losingWindowFocusWithoutPausingRemasksAndRetainsTheForm() {
        val host = compose.activity
        compose.setContent { VaultroidApp(auth, testHomeContent) }
        fill()
        reveal()
        val identifier = compose.onNodeWithTag("auth_identifier")
        identifier.performScrollTo().performClick().assertIsFocused()
        fun reviewAction() = identifier.fetchSemanticsNode().config[SemanticsActions.CustomActions].single()
        val startReview = reviewAction()
        compose.runOnIdle { assertTrue(startReview.action()) }
        assertTrue(reviewAction().label == "Stop identifier review")
        compose.waitUntil(5_000) { compose.runOnUiThread { host.hasWindowFocus() } }
        val dialog = compose.runOnUiThread { Dialog(host).apply { show() } }
        try {
            compose.waitUntil(5_000) {
                compose.runOnUiThread { !host.hasWindowFocus() && dialog.window?.decorView?.hasWindowFocus() == true }
            }
            compose.runOnUiThread { assertTrue(host.lifecycle.currentState == Lifecycle.State.RESUMED) }
            compose.onNodeWithContentDescription("Show password").assertExists()
            assertSecure(host)
        } finally {
            compose.runOnUiThread { dialog.dismiss() }
        }
        compose.waitUntil(5_000) { compose.runOnUiThread { host.hasWindowFocus() } }
        compose.onNodeWithContentDescription("Show password").assertExists()
        assertTrue(reviewAction().label == "Review identifier characters")
        signIn()
    }

    private fun fill() {
        compose.onNodeWithTag("auth_fill_demo").performScrollTo().performClick()
    }

    private fun reveal() {
        compose.onNodeWithContentDescription("Show password").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Hide password").assertExists()
    }

    private fun signIn() {
        compose.onNodeWithTag("auth_submit").performScrollTo().performClick()
        compose.onNodeWithText("Profile").assertExists()
    }

    private fun assertSecure(host: ComponentActivity) {
        compose.runOnIdle { assertTrue(host.window.attributes.flags and FLAG_SECURE != 0) }
    }

    // Exercise the editor's paste handler without reading or replacing the system clipboard.
    private object SyntheticClipboard : Clipboard {
        override suspend fun getClipEntry() = ClipEntry(ClipData.newPlainText("", "sample"))
        override suspend fun setClipEntry(clipEntry: ClipEntry?) = error("Unexpected clipboard write")
        override val nativeClipboard: ClipboardManager get() = error("Unexpected platform clipboard access")
    }
}
