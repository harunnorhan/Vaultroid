package io.github.harunnorhan.vaultroid

import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.EntryPointAccessors
import io.github.harunnorhan.vaultroid.banking.BankingTestEntryPoint
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountId
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionId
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
            scenario.recreate()
            await("Retained Home") { visible("Home") }
            val recreated = scenario.banking()
            recreated.assertFixtures()
            val beforeLock = recreated.accounts().observeAccounts()

            scenario.moveToState(Lifecycle.State.CREATED)
            SystemClock.sleep(30_000)
            scenario.moveToState(Lifecycle.State.RESUMED)
            await("Locked form") { visible("Session locked") && visible("Unlock") }
            original.assertDenied()
            recreated.assertDenied()
            authenticate("Unlock")
            beforeLock.assertExpired()
            recreated.assertFixtures()

            val beforeLogout = recreated.transactions().observeTransactions(everyday, 1)
            click("Profile")
            click("Log out")
            await("Signed out") { visible("Sign In") }
            recreated.assertDenied()
            authenticate()
            beforeLogout.assertExpired()
            recreated.assertFixtures()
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
        await("Home") { visible("Home") }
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
