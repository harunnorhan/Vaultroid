package io.github.harunnorhan.vaultroid

import android.os.Process
import android.util.Log
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TransferRecoveryTest {
    @Test
    fun recoveryRequiresAuthorizationAndNeverReplaysACompletedTransfer() {
        val args = InstrumentationRegistry.getArguments()
        val probe = args.getString("transferProbe")
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        var leaveRunning = false
        try {
            with(TransferJourney(scenario)) {
                signIn()
                when (probe) {
                    "write" -> {
                        check(args.getString("waitForActivitiesToComplete") == "false")
                        home()
                        transfer(recreate = false)
                        ledger(after = true)
                        Log.i("TransferProbe", "Writer process " + Process.myPid())
                        scenario.moveToState(Lifecycle.State.CREATED)
                        leaveRunning = true
                        return
                    }
                    "read", "reset" -> {
                        Log.i("TransferProbe", "Reader process " + Process.myPid())
                        expect("Continue your previous Demo?")
                        assertNoProtectedDestinations()
                        for (label in listOf("Everyday", "Savings", "Transfer successful", "Demo reference")) {
                            assertFalse(visible(label))
                        }
                        if (probe == "reset") {
                            click("Log out and reset")
                            signIn()
                            home()
                            ledger(after = false)
                            logout()
                            return
                        }
                        click("Continue previous Demo")
                    }
                    null -> {
                        home()
                        transfer(recreate = false)
                        scenario.recreate()
                        expect("Transfer successful")
                        click("Done")
                    }
                    else -> error("Unknown recovery probe")
                }
                home()
                val completed = ledger(after = true)
                recover()
                check(completed.history == ledger(after = true).history)
                logout()
                signIn()
                home()
                ledger(after = false)
                logout()
            }
        } finally {
            if (!leaveRunning) scenario.close()
        }
    }
}
