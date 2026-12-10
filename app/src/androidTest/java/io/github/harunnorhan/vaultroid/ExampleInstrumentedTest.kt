package io.github.harunnorhan.vaultroid

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4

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
        composeRule.onNodeWithText("Sign-in is not available yet.").assertIsDisplayed()
        composeRule.onNodeWithText("Hello Android!").assertDoesNotExist()
        composeRule.onNodeWithText("Home").assertDoesNotExist()
    }
}
