package io.github.harunnorhan.vaultroid

import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.util.TypedValue
import android.view.accessibility.AccessibilityNodeInfo
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.pressBackUnconditionally
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExampleInstrumentedTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @Test
    fun useAppContext() {
        assertEquals("io.github.harunnorhan.vaultroid", instrumentation.targetContext.packageName)
    }

    @Test
    fun startupUsesHiltApplicationAndCanReachSignedOutShell() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity -> assertTrue(activity.application is VaultroidApplication) }
            reachSignedOut()
            assertEquals(1, visibleNodes { contentDescription?.toString() == "Vaultroid" }.size)
            assertTrue(visibleNodes { text?.toString() == "Beyond Banking." }.isNotEmpty())
            assertTrue(visibleNodes { text?.toString() == "Hello Android!" }.isEmpty())
            assertNoProtectedDestinations()
        }
    }

    @Test
    fun launcherAdvertisesStartingThemeAndDrawsWithAppTheme() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val intent = Intent(activity, MainActivity::class.java)
                val launchInfo = requireNotNull(intent.resolveActivityInfo(activity.packageManager, 0))
                assertEquals("Theme.Vaultroid.Starting", activity.resources.getResourceEntryName(launchInfo.theme))

                val windowBackground = TypedValue()
                assertTrue(activity.theme.resolveAttribute(android.R.attr.windowBackground, windowBackground, true))
                assertEquals(R.color.vaultroid_window_background, windowBackground.resourceId)
            }
            reachSignedOut()
        }
    }

    @Test
    fun backAtSignedOutLeavesTheLauncherActivity() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            reachSignedOut()
            pressBackUnconditionally()
            await("Back to leave the launcher Activity") { scenario.state != Lifecycle.State.RESUMED }
        }
    }

    @Test
    fun activityIntentAndRecreationCannotOpenProtectedRoutes() {
        val context = instrumentation.targetContext
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("vaultroid://profile"), context, MainActivity::class.java)
            .putExtra("isAuthenticated", true)
            .putExtra("route", "Profile")
        ActivityScenario.launch<MainActivity>(intent).use { scenario ->
            reachSignedOut()
            assertNoProtectedDestinations()
            scenario.recreate()
            await("SignedOut after recreation") { signedOutIsVisible() }
            assertNoProtectedDestinations()
        }
    }

    private fun reachSignedOut() {
        // Use the real Activity frame clock while Android waits for the splash handoff.
        await("Onboarding or SignedOut") { signedOutIsVisible() || skipAction() != null }
        if (!signedOutIsVisible()) {
            assertNoProtectedDestinations()
            assertTrue(requireNotNull(skipAction()).performAction(AccessibilityNodeInfo.ACTION_CLICK))
        }
        await("SignedOut") { signedOutIsVisible() }
    }

    private fun assertNoProtectedDestinations() {
        val protectedLabels = setOf("Home", "Cards", "Analytics", "More", "Profile")
        assertTrue(visibleNodes { text?.toString() in protectedLabels }.isEmpty())
    }

    private fun signedOutIsVisible() = visibleNodes { text?.toString() == "Sign-in is not available yet." }.isNotEmpty()

    private fun skipAction() = visibleNodes { text?.toString() == "Skip" }.firstOrNull()?.let { label ->
        generateSequence(label) { it.parent }.firstOrNull { it.isClickable }
    }

    private fun visibleNodes(matches: AccessibilityNodeInfo.() -> Boolean): List<AccessibilityNodeInfo> {
        fun AccessibilityNodeInfo.walk(): Sequence<AccessibilityNodeInfo> = sequence {
            if (isVisibleToUser) yield(this@walk)
            repeat(childCount) { index -> getChild(index)?.let { yieldAll(it.walk()) } }
        }
        return instrumentation.uiAutomation.rootInActiveWindow?.walk()?.filter(matches)?.toList().orEmpty()
    }

    private fun await(description: String, ready: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 10_000L
        while (!ready()) {
            check(SystemClock.uptimeMillis() < deadline) { "Timed out waiting for $description" }
            SystemClock.sleep(50)
        }
    }
}
