package io.github.harunnorhan.vaultroid

import android.os.Process
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CardsRecoveryTest {
    @Test
    fun lockDropsPendingCardConfirmationAndLogoutResetsCards() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val cards = CardsJourney(scenario)
            with(cards.banking) {
                signIn()
                home()
                cards.freezePhysical()
                click("Unfreeze card")
                expect("Unfreeze Demo card")

                scenario.moveToState(Lifecycle.State.CREATED)
                SystemClock.sleep(30_000)
                scenario.moveToState(Lifecycle.State.RESUMED)
                expect("Session locked")
                expect("Unlock")
                assertNoCardData()
                click("Use demo details")
                click("Unlock")
                home()
                cards.openPhysical(frozen = true)
                assertFalse(visible("Unfreeze Demo card"))
                logout()
                assertNoCardData()
                signIn()
                home()
                cards.openPhysical()
                logout()
            }
        }
    }

    @Test
    fun cardOnlyHistoryRequiresAnExplicitRecoveryChoice() {
        val arguments = InstrumentationRegistry.getArguments()
        val probe = arguments.getString("cardsProbe")
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        var leaveRunning = false
        try {
            val cards = CardsJourney(scenario)
            with(cards.banking) {
                signIn()
                when (probe) {
                    "writeFrozen", "writeActive" -> {
                        check(arguments.getString("waitForActivitiesToComplete") == "false")
                        home()
                        val before = ledger(after = false)
                        cards.freezePhysical()
                        if (probe == "writeActive") {
                            click("Unfreeze card")
                            click("Unfreeze Demo card")
                            expect("Active")
                        }
                        cards.assertUnchanged(before)
                        Log.i("CardsProbe", "Writer process " + Process.myPid())
                        scenario.moveToState(Lifecycle.State.CREATED)
                        leaveRunning = true
                        return
                    }
                    "readFrozen", "resetActive" -> {
                        Log.i("CardsProbe", "Reader process " + Process.myPid())
                        expect("Continue your previous Demo?")
                        assertNoCardData()
                        if (probe == "resetActive") {
                            click("Log out and reset")
                        } else {
                            click("Continue previous Demo")
                            home()
                            ledger(after = false)
                            cards.openPhysical(frozen = true)
                            logout()
                        }
                    }
                    null -> {
                        // Activity recreation retains the authorized ledger, unlike the separate process probes.
                        home()
                        cards.freezePhysical()
                        scenario.recreate()
                        expect("My Cards")
                        expectMaskedAlias(PHYSICAL_ALIAS)
                        expect("Temporarily frozen")
                        logout()
                    }
                    else -> error("Unknown card recovery probe")
                }
                signIn()
                home()
                ledger(after = false)
                cards.openPhysical()
                logout()
            }
        } finally {
            if (!leaveRunning) scenario.close()
        }
    }

    private fun TransferJourney.assertNoCardData() {
        assertNoProtectedDestinations()
        assertFalse(visible("My Cards") || visible("Card details") || visible("Unfreeze Demo card"))
        val labels = listOf(PHYSICAL_ALIAS, VIRTUAL_ALIAS, "Everyday Debit", "Travel Virtual Debit")
        assertFalse(visibleNodes {
            labels.any { text?.contains(it) == true || contentDescription?.contains(it) == true }
        }.isNotEmpty())
    }
}
