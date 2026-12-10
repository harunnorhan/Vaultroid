package io.github.harunnorhan.vaultroid

import android.content.Intent
import android.util.TypedValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.Lifecycle
import androidx.test.espresso.Espresso.pressBackUnconditionally
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Instrumented test, which will execute on an Android device.
 *
 * See [testing documentation](http://d.android.com/tools/testing).
 */
@RunWith(AndroidJUnit4::class)
class ExampleInstrumentedTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun useAppContext() {
        // Context of the app under test.
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals("io.github.harunnorhan.vaultroid", appContext.packageName)
    }

    @Test
    fun startupUsesHiltApplicationAndDisplaysSignedOutShell() {
        assertTrue(composeRule.activity.application is VaultroidApplication)
        composeRule.onNodeWithContentDescription("Vaultroid").assertIsDisplayed()
        composeRule.onAllNodesWithContentDescription("Vaultroid").assertCountEquals(1)
        composeRule.onNodeWithText("Beyond Banking.").assertIsDisplayed()
        composeRule.onNodeWithText("Sign-in is not available yet.").assertIsDisplayed()
        composeRule.onNodeWithText("Hello Android!").assertDoesNotExist()
        composeRule.onNodeWithText("Home").assertDoesNotExist()
    }

    @Test
    fun launcherAdvertisesStartingThemeAndDrawsWithAppTheme() {
        val activity = composeRule.activity
        val intent = Intent(activity, MainActivity::class.java)
        val launchInfo = requireNotNull(intent.resolveActivityInfo(activity.packageManager, 0))
        assertEquals("Theme.Vaultroid.Starting", activity.resources.getResourceEntryName(launchInfo.theme))

        val windowBackground = TypedValue()
        assertTrue(activity.theme.resolveAttribute(android.R.attr.windowBackground, windowBackground, true))
        assertEquals(R.color.vaultroid_window_background, windowBackground.resourceId)
        composeRule.onNodeWithText("Sign-in is not available yet.").assertIsDisplayed()
    }

    @Test
    fun backAtSignedOutLeavesTheLauncherActivity() {
        composeRule.onNodeWithText("Sign-in is not available yet.").assertIsDisplayed()

        pressBackUnconditionally()

        composeRule.waitUntil(5_000) {
            composeRule.activityRule.scenario.state != Lifecycle.State.RESUMED
        }
    }
}
