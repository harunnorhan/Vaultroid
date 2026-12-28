package io.github.harunnorhan.vaultroid

import android.os.Build
import android.os.SystemClock
import android.view.WindowManager.LayoutParams.FLAG_SECURE
import android.view.accessibility.AccessibilityNodeInfo
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.GeneralSwipeAction
import androidx.test.espresso.action.Press
import androidx.test.espresso.action.Swipe
import androidx.test.espresso.matcher.ViewMatchers.isRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.EntryPointAccessors
import io.github.harunnorhan.vaultroid.banking.BankingTestEntryPoint
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountId
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode
import io.github.harunnorhan.vaultroid.core.domain.banking.Money
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionId
import io.github.harunnorhan.vaultroid.feature.home.formatMoney
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BankingSessionTest {
    private val everyday = AccountId("demo-bank", "everyday")
    private val transaction = TransactionId(everyday, "everyday-01")
    private val arguments = InstrumentationRegistry.getArguments()
    private val processProbe = arguments.getString("bankingProbe") == "true"
    private val database = InstrumentationRegistry.getInstrumentation().targetContext.noBackupFilesDir
        .resolve("vaultroid.db")

    @Test
    fun authenticatedReadsSeedOfflineFixtures() {
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        var leaveForProcessExit = false
        try {
            reachSignedOut()
            val banking = scenario.banking()
            banking.assertDenied()
            authenticate()
            banking.assertFixtures()
            assertTrue(database.isFile)
            // The two process probes run separately on the same installation. In the first
            // invocation the runner ends the process while this grant is still alive.
            if (processProbe) {
                check(arguments.getString("waitForActivitiesToComplete") == "false")
                scenario.moveToState(Lifecycle.State.CREATED)
                leaveForProcessExit = true
            }
        } finally {
            if (!leaveForProcessExit) scenario.close()
        }
    }

    @Test
    fun freshProcessRequiresAuthentication() {
        if (processProbe) assertTrue(database.isFile)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            reachSignedOut()
            assertNoProtectedDestinations()
            assertNoDashboard()
            val banking = scenario.banking()
            banking.assertDenied()
            authenticate()
            banking.assertFixtures()
        }
    }

    @Test
    fun lockAndLogoutInvalidateBankingAccess() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            reachSignedOut()
            authenticate()
            val original = scenario.banking()
            original.assertFixtures()
            toggleAmounts("Hide amounts")
            await("Hidden balances") { amountsHidden() }
            scenario.recreate()
            await("Retained Home with hidden amounts") { visible("Home") && amountsHidden() }
            val recreated = scenario.banking()
            recreated.assertFixtures()
            val beforeLock = recreated.accounts().observeAccounts()

            scenario.moveToState(Lifecycle.State.CREATED)
            SystemClock.sleep(30_000)
            scenario.moveToState(Lifecycle.State.RESUMED)
            await("Locked form") { visible("Session locked") && visible("Unlock") }
            assertNoDashboard()
            original.assertDenied()
            recreated.assertDenied()
            authenticate("Unlock")
            beforeLock.assertExpired()
            recreated.assertFixtures()

            val beforeLogout = recreated.transactions().observeTransactions(everyday, 1)
            toggleAmounts("Hide amounts")
            await("Hidden before logout") { amountsHidden() }
            click("Profile")
            click("Log out")
            await("Signed out") { visible("Sign In") }
            assertNoDashboard()
            recreated.assertDenied()
            authenticate()
            beforeLogout.assertExpired()
            recreated.assertFixtures()
        }
    }

    @Test
    fun dashboardShowsBookedAvailableAndFiveMostRecentTransactions() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            reachSignedOut()
            authenticate()
            scenario.captureDashboard("visible")
            toggleAmounts("Hide amounts")
            await("All summary amounts masked") { amountsHidden() }
            scenario.captureDashboard("hidden")
            toggleAmounts("Show amounts")
            await("Summary revealed") { hasAmount(127_000, CurrencyCode.TRY) }

            // Read the rendered lazy rows through the platform, independently of the repository probe.
            val rows = linkedSetOf<String>()
            val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
            for (page in 0..5) {
                automation.waitForIdle(300, 5_000)
                val labels = dashboardNodes().mapNotNull { it.text?.toString() }
                val changed = rows.addAll(labels)
                if (!changed && page > 1) break
                // Start inside the dashboard, above the bottom navigation touch targets.
                onView(isRoot()).perform(
                    GeneralSwipeAction(
                        Swipe.SLOW,
                        { floatArrayOf(it.width * 0.6f, it.height * 0.72f) },
                        { floatArrayOf(it.width * 0.6f, it.height * 0.28f) },
                        Press.FINGER,
                    ),
                )
            }
            scenario.captureDashboard("history")
            val text = rows.joinToString(" ")
            listOf("Everyday", "Savings", "Reserve", "Travel", "Available unknown", "Fable Market", "Orbit Ferry",
                "Booked", "Fee", "Transfer").forEachIndexed { index, expected ->
                assertTrue("Missing dashboard detail at index $index", text.contains(expected))
            }
            for ((minor, code) in listOf(
                87_000L to CurrencyCode.TRY, 85_000L to CurrencyCode.TRY, 40_000L to CurrencyCode.TRY,
                16_500L to CurrencyCode.EUR, 29_900L to CurrencyCode.USD,
            )) assertTrue("Missing account balance", text.contains(amount(minor, code)))
            val expected = listOf(
                -12_500L to CurrencyCode.TRY, -500L to CurrencyCode.TRY, -100L to CurrencyCode.USD,
                -3_500L to CurrencyCode.EUR, 100_000L to CurrencyCode.TRY,
            ).map { (minor, code) -> amount(minor, code, signed = true) }
            val signed = rows.filter { row -> CurrencyCode.entries.any { row.startsWith("$it +") || row.startsWith("$it -") } }
            assertTrue("Expected exactly five ordered, signed amounts, found ${signed.size}", signed == expected)
            assertTrue("Undated hold must follow the preview", !text.contains("Mica Bakery"))
        }
    }

    private fun amount(minor: Long, code: CurrencyCode, signed: Boolean = false): String {
        val locale = InstrumentationRegistry.getInstrumentation().targetContext.resources.configuration.locales[0]
        return "$code ${formatMoney(Money(minor, code), locale, signed)}"
    }

    private fun dashboardNodes(): List<AccessibilityNodeInfo> {
        // Re-read the window after toggling visibility or scrolling. Cached children can have stale text.
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        if (Build.VERSION.SDK_INT >= 33) automation.clearCache()
        return visibleNodes { true }
    }

    private fun hasAmount(minor: Long, code: CurrencyCode): Boolean {
        val value = amount(minor, code)
        return dashboardNodes().any { it.text?.contains(value) == true }
    }

    private fun amountsHidden(): Boolean {
        val nodes = dashboardNodes()
        val totals = listOf(
            amount(127_000, CurrencyCode.TRY),
            amount(16_500, CurrencyCode.EUR),
            amount(29_900, CurrencyCode.USD),
        )
        return nodes.any { it.contentDescription?.toString() == "Show amounts" } &&
            nodes.none { node -> totals.any { node.text?.contains(it) == true } }
    }

    private fun assertNoDashboard() {
        assertTrue(!visible("Demo") && !visible("Welcome") && !hasAmount(127_000, CurrencyCode.TRY))
    }

    private fun toggleAmounts(label: String) {
        await("Amount visibility control") {
            dashboardNodes().filter { it.contentDescription?.toString() == label }
                .flatMap { node -> generateSequence(node) { it.parent } }
                .firstOrNull { it.isClickable && it.isEnabled }
                ?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
        }
    }

    private fun ActivityScenario<MainActivity>.captureDashboard(name: String) {
        if (!collectHomeEvidence) return
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        automation.waitForIdle(300, 5_000)
        var permitted = false
        onActivity { activity ->
            permitted = activity.hasWindowFocus() && activity.window.attributes.flags and FLAG_SECURE == 0
        }
        if (permitted && visible("Home") && !visible("Sign In") && !visible("Unlock")) {
            automation.takeScreenshot()?.saveHomeEvidence("room-$name")
        }
    }

    private fun ActivityScenario<MainActivity>.banking(): BankingTestEntryPoint {
        lateinit var entryPoint: BankingTestEntryPoint
        onActivity { entryPoint = EntryPointAccessors.fromActivity(it, BankingTestEntryPoint::class.java) }
        return entryPoint
    }

    private fun Flow<BankingResult<*>>.assertExpired() = runBlocking {
        withTimeout(10_000) { assertEquals(BankingResult.Failure.Unauthorized, first()) }
    }

    private fun BankingTestEntryPoint.assertDenied() = runBlocking {
        withTimeout(10_000) {
            val denied = BankingResult.Failure.Unauthorized
            assertEquals(denied, accounts().observeAccounts().first())
            assertEquals(denied, accounts().getAccount(everyday))
            assertEquals(denied, transactions().observeTransactions(everyday, 1).first())
            assertEquals(denied, transactions().getTransaction(transaction))
        }
    }

    private fun BankingTestEntryPoint.assertFixtures() = runBlocking {
        withTimeout(10_000) {
            val snapshot = accounts().observeAccounts().first().success()
            assertEquals(4, snapshot.size)
            assertEquals(snapshot.single { it.id == everyday }, accounts().getAccount(everyday).success())
            val history = snapshot.flatMap { transactions().observeTransactions(it.id, 10).first().success() }
            assertEquals(9, history.size)
            assertEquals(history.single { it.id == transaction }, transactions().getTransaction(transaction).success())
        }
    }

    private fun <T> BankingResult<T>.success(): T = when (this) {
        is BankingResult.Success -> value
        is BankingResult.Failure -> error("Unexpected banking failure: $name")
    }

    private fun authenticate(action: String = "Sign In") {
        click("Use demo details")
        click(action)
        await("Fresh Home with booked currency totals") {
            visible("Home") && visible("Demo") && hasAmount(127_000, CurrencyCode.TRY) &&
                hasAmount(16_500, CurrencyCode.EUR) && hasAmount(29_900, CurrencyCode.USD)
        }
    }

    private fun visible(label: String) = visibleNodes { text?.toString() == label }.isNotEmpty()

    private fun click(label: String) {
        await(label) {
            visibleNodes { text?.toString() == label }
                .flatMap { node -> generateSequence(node) { it.parent } }
                .firstOrNull { it.isClickable && it.isEnabled }
                ?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
        }
    }
}
