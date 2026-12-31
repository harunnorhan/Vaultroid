package io.github.harunnorhan.vaultroid

import android.app.UiAutomation
import android.graphics.Bitmap
import android.view.WindowManager.LayoutParams.FLAG_SECURE
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.pressBack
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CardsBankingTest {
    @Test
    fun offlineCardsPersistWithoutChangingTheLedger() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val cards = CardsJourney(scenario)
            with(cards.banking) {
                signIn()
                home()
                val before = ledger(after = false)
                cards.openPhysical()
                cards.checkRotationIfRequested(PHYSICAL_ALIAS)
                expect("My Cards")
                cards.capture("01-physical")
                click("Virtual debit")
                expectMaskedAlias(VIRTUAL_ALIAS)
                expect("Active")
                cards.capture("02-virtual")
                expect("Card details")
                val separateDetails = visibleNodes { text?.toString() == "Card details" }
                    .any { node -> generateSequence(node) { it.parent }.any { it.isClickable } }
                if (separateDetails) {
                    click("Card details")
                    await("Standalone Card details") { visible("Back") && !visible("My Cards") }
                }
                await("Linked account and currency in card details") {
                    // Some Android versions group the field name and value in one accessibility node.
                    if (!visible("Card details")) return@await false
                    val rows = visibleNodes { true }.mapNotNull { it.text?.toString() }
                    rows.any { it.endsWith("Travel") } && rows.any { it.endsWith("EUR") }
                }
                expectMaskedAlias(VIRTUAL_ALIAS)
                cards.capture("03-details")
                if (!separateDetails) {
                    expect("My Cards")
                    cards.capture("08-expanded")
                }
                cards.checkRotationIfRequested(VIRTUAL_ALIAS)

                click("Freeze card")
                await("Freeze confirmation identifies selected card") {
                    visible("Freeze Travel Virtual Debit $VIRTUAL_ALIAS?")
                }
                expect("Freeze Demo card")
                expect("Cancel")
                cards.capture("04-freeze-confirmation")
                click("Freeze Demo card")
                expect("Temporarily frozen")
                cards.assertUnchanged(before)

                // Re-enter the tab and select the same virtual card from a new observation.
                if (separateDetails) pressBack()
                expect("My Cards")
                click("Home")
                home()
                click("Cards")
                expect("My Cards")
                click("Physical debit")
                expectMaskedAlias(PHYSICAL_ALIAS)
                expect("Active")
                click("Virtual debit")
                expectMaskedAlias(VIRTUAL_ALIAS)
                expect("Temporarily frozen")
                cards.capture("05-frozen")
                click("Unfreeze card")
                await("Unfreeze confirmation identifies selected card") {
                    visible("Unfreeze Travel Virtual Debit $VIRTUAL_ALIAS?")
                }
                expect("Unfreeze Demo card")
                expect("Cancel")
                cards.capture("06-unfreeze-confirmation")
                click("Unfreeze Demo card")
                expect("Active")
                expectMaskedAlias(VIRTUAL_ALIAS)
                assertFalse(visible("Temporarily frozen"))
                cards.capture("07-active")
                cards.assertUnchanged(before)
                logout()
            }
        }
    }
}

internal const val PHYSICAL_ALIAS = "•••• 1042"
internal const val VIRTUAL_ALIAS = "•••• 7306"

internal fun TransferJourney.expectMaskedAlias(alias: String) = await("Selected masked card") { visible(alias) }

/** Real MainActivity and Room. Reuse the offline sign-in, device navigation and independent ledger checks. */
internal class CardsJourney(private val scenario: ActivityScenario<MainActivity>) {
    val banking = TransferJourney(scenario)
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val arguments = InstrumentationRegistry.getArguments()

    fun openPhysical(frozen: Boolean = false) = with(banking) {
        click("Cards")
        expect("My Cards")
        expect("Demo")
        expectMaskedAlias(PHYSICAL_ALIAS)
        expect(if (frozen) "Temporarily frozen" else "Active")
    }

    fun freezePhysical() = with(banking) {
        openPhysical()
        click("Freeze card")
        click("Freeze Demo card")
        expect("Temporarily frozen")
        expectMaskedAlias(PHYSICAL_ALIAS)
    }

    fun assertUnchanged(before: LedgerSnapshot) {
        val after = banking.ledger(after = false)
        assertTrue("Card action changed accounts", before.accounts == after.accounts)
        assertTrue("Card action changed history", before.history == after.history)
    }

    // Opt in only on an isolated emulator with its default, unlocked orientation.
    fun checkRotationIfRequested(alias: String) {
        if (arguments.getString("rotationProbe") != "true") return
        val automation = instrumentation.uiAutomation
        fun orientation() = instrumentation.targetContext.resources.configuration.orientation
        val initial = orientation()
        try {
            check(automation.setRotation(UiAutomation.ROTATION_FREEZE_90))
            await("Selected card after rotation") { orientation() != initial && banking.visible(alias) }
        } finally {
            automation.setRotation(UiAutomation.ROTATION_UNFREEZE)
        }
        await("Restored selection") { orientation() == initial && banking.visible(alias) }
    }

    fun capture(name: String) {
        if (arguments.getString("cardsEvidence") != "true") return
        val automation = instrumentation.uiAutomation
        automation.waitForIdle(350, 5_000)
        if (!canCapture()) return
        val bitmap = automation.takeScreenshot() ?: return
        try {
            if (!canCapture()) return
            instrumentation.targetContext.cacheDir.resolve("cards-room-$name.png").outputStream().use {
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        } finally {
            bitmap.recycle()
        }
    }

    private fun canCapture(): Boolean {
        var permitted = false
        scenario.onActivity {
            permitted = it.hasWindowFocus() && it.lifecycle.currentState == Lifecycle.State.RESUMED &&
                it.window.attributes.flags and FLAG_SECURE == 0
        }
        return permitted && banking.visible("Home") && banking.visible("Cards") &&
            !banking.visible("Sign In") && !banking.visible("Unlock")
    }
}
