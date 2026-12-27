package io.github.harunnorhan.vaultroid

import android.os.Build
import android.os.SystemClock
import android.view.View
import android.view.WindowManager.LayoutParams.FLAG_SECURE
import android.view.accessibility.AccessibilityNodeInfo
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.pressBack
import androidx.test.espresso.Espresso.pressBackUnconditionally
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.concurrent.atomic.AtomicBoolean
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

// Use the real Activity frame clock through the native splash handoff, including recreation.
@RunWith(AndroidJUnit4::class)
class AuthenticationFlowTest {
    @Test
    fun shortStopKeepsProfileAndLogoutRemovesTheProtectedRoot() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            openProfile(scenario)
            scenario.moveToState(Lifecycle.State.CREATED)
            scenario.moveToState(Lifecycle.State.RESUMED)
            await("Profile on short return") { selected("Profile") && visible("Log out") }
            click("Log out")
            await("Sign In after logout") { visible("Sign In") && !visible("Session locked") }
            assertNoProtectedDestinations()
            assertTrue(scenario.isSecure())
            scenario.recreate()
            await("Signed out after recreation") { visible("Sign In") }
            assertNoProtectedDestinations()
            pressBackUnconditionally()
            await("Leaving the signed-out root") { scenario.state != Lifecycle.State.RESUMED }
        }
    }

    @Test
    fun expiredReturnCoversOldProfileBeforeDrawingAndRecreationKeepsTheLock() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            openProfile(scenario)
            // A fresh window has no inherited protection. Observe the real draw path on return.
            scenario.recreate()
            await("Retained Profile") { selected("Profile") && visible("Log out") }
            assertFalse(scenario.isSecure())
            val returning = AtomicBoolean()
            val sawDraw = AtomicBoolean()
            val uncovered = AtomicBoolean()
            scenario.onActivity { activity ->
                val content = activity.findViewById<View>(android.R.id.content)
                content.viewTreeObserver.addOnDrawListener {
                    if (returning.get()) {
                        sawDraw.set(true)
                        if (content.alpha > 0f && activity.window.attributes.flags and FLAG_SECURE == 0) {
                            uncovered.set(true)
                        }
                    }
                }
            }
            scenario.moveToState(Lifecycle.State.CREATED)
            // Only this end-to-end case uses the real background interval. Boundary tests use virtual time.
            SystemClock.sleep(30_000)
            returning.set(true)
            scenario.moveToState(Lifecycle.State.RESUMED)
            await("Protected lock form") { visible("Session locked") && visible("Unlock") && sawDraw.get() }
            returning.set(false)
            assertFalse(uncovered.get())
            assertTrue(scenario.isSecure())
            assertNoProtectedDestinations()
            scenario.recreate()
            await("Retained lock") { visible("Session locked") && visible("Use demo details") }
            fill(scenario)
            click("Unlock")
            await("Fresh Home after unlock") { selected("Home") && !visible("Session locked") }
            pressBackUnconditionally()
            await("Back cannot reopen Profile") { scenario.state != Lifecycle.State.RESUMED }
        }
    }

    private fun openProfile(scenario: ActivityScenario<MainActivity>) {
        reachSignedOut()
        fill(scenario)
        click("Sign In")
        await("Home after Sign In") { selected("Home") }
        click("Profile")
        await("Profile with logout") { selected("Profile") && visible("Log out") }
    }

    @Test
    fun sessionAndTabSurviveRecreationAndBackCannotReopenPublicScreens() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            reachSignedOut()
            fill(scenario)
            click("Sign In")
            await("Home without the public sign-in form") {
                selected("Home") && !visible("Demo mode") && !visible("Sign In")
            }
            // Home selection cannot establish presentation. Even on API 35+ a fence may be unavailable.
            if (Build.VERSION.SDK_INT < 35) assertTrue(scenario.isSecure())
            click("Profile")
            await("Profile") { selected("Profile") }
            if (Build.VERSION.SDK_INT < 35) assertTrue(scenario.isSecure())
            scenario.recreate()
            await("Retained Profile") { selected("Profile") }
            // This is a new window that never hosted Sign In.
            assertFalse(scenario.isSecure())
            pressBack()
            await("Home after Back") { selected("Home") }
            assertFalse(visible("Demo mode") || visible("Skip"))
            pressBackUnconditionally()
            await("Leaving the protected root") { scenario.state != Lifecycle.State.RESUMED }
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            reachSignedOut()
            assertNoProtectedDestinations()
        }
    }

    @Test
    fun recreationDropsUnsubmittedInputs() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            reachSignedOut()
            fill(scenario)
            scenario.recreate()
            await("Fresh sign-in") { visible("Demo mode") }
            assertTrue(scenario.isSecure())
            click("Sign In")
            await("Both fields empty") {
                visible("Enter your email or phone number.") && visible("Enter your password.")
            }
            assertNoProtectedDestinations()
        }
    }

    private fun fill(scenario: ActivityScenario<MainActivity>) {
        assertTrue(scenario.isSecure())
        click("Use demo details")
        assertTrue(scenario.isSecure())
        assertNoProtectedDestinations()
    }

    private fun ActivityScenario<MainActivity>.isSecure(): Boolean {
        var secure = false
        onActivity { secure = it.window.attributes.flags and FLAG_SECURE != 0 }
        return secure
    }

    private fun visible(label: String) = visibleNodes { text?.toString() == label }.isNotEmpty()

    private fun selected(label: String) = visibleNodes { text?.toString() == label }.any { node ->
        generateSequence(node) { it.parent }.any { it.isSelected }
    }

    private fun click(label: String) {
        val action = visibleNodes { text?.toString() == label }
            .flatMap { node -> generateSequence(node) { it.parent } }
            .first { it.isClickable && it.isEnabled }
        assertTrue(action.performAction(AccessibilityNodeInfo.ACTION_CLICK))
    }
}
