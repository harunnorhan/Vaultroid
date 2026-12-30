package io.github.harunnorhan.vaultroid

import android.graphics.Bitmap
import android.os.Build
import android.view.WindowManager.LayoutParams.FLAG_SECURE
import android.view.accessibility.AccessibilityNodeInfo
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.Espresso.pressBack
import androidx.test.espresso.action.GeneralSwipeAction
import androidx.test.espresso.action.Press
import androidx.test.espresso.action.Swipe
import androidx.test.espresso.matcher.ViewMatchers.isRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.EntryPointAccessors
import io.github.harunnorhan.vaultroid.banking.BankingTestEntryPoint
import io.github.harunnorhan.vaultroid.core.domain.banking.Account
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode
import io.github.harunnorhan.vaultroid.core.domain.banking.Money
import io.github.harunnorhan.vaultroid.core.domain.banking.Transaction
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionCategory
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionHistoryQuery
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionStatus
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferOperationId
import io.github.harunnorhan.vaultroid.core.financialui.formatMoney
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TransferBankingTest {
    @Test
    fun offlineTransferConservesBookedTotalsAndRefreshesBothSides() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            with(TransferJourney(scenario)) {
                signIn()
                home()
                val before = ledger(after = false)
                inspect("before")
                transfer(recreate = true)
                val after = ledger(after = true)
                assertEquals(before.history.toSet(), after.history.filterNot { it.isLeg() }.toSet())
                assertEquals(before.otherCurrencies, after.otherCurrencies)
                receipt(after)
                inspect("after")
                logout()
                signIn()
                home()
                assertEquals(before.history, ledger(after = false).history)
                logout()
            }
        }
    }
}

internal class LedgerSnapshot(val accounts: List<Account>, val history: List<Transaction>) {
    val otherCurrencies = accounts.filter { it.currency != CurrencyCode.TRY }.toSet()
}

private fun Transaction.isLeg() = id.value.startsWith("demo-transfer:v1:")

/** Exercises the real Hilt graph. Read-only observations independently check the UI-driven writes. */
internal class TransferJourney(private val scenario: ActivityScenario<MainActivity>) {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val automation = instrumentation.uiAutomation
    private val locale get() = instrumentation.targetContext.resources.configuration.locales[0]
    private val evidence = InstrumentationRegistry.getArguments().getString("transferEvidence") == "true"

    private fun nodes(): List<AccessibilityNodeInfo> {
        // Both panes can contain the same account label during a transition. Fetch the current
        // tree for every assertion and action, as in the existing banking instrumentation.
        if (Build.VERSION.SDK_INT >= 33) automation.clearCache()
        return visibleNodes { true }
    }
    private fun matches(node: AccessibilityNodeInfo, label: String) =
        node.text?.toString() == label || node.contentDescription?.toString() == label

    fun visible(label: String) = nodes().any { matches(it, label) }
    fun expect(label: String) = await(label) { visible(label) }
    private fun settled() = automation.waitForIdle(350, 5_000)

    private fun reveal(label: String, reverse: Boolean = false, column: Float = 0.5f) {
        repeat(7) {
            settled()
            if (visible(label)) return
            onView(isRoot()).perform(
                GeneralSwipeAction(
                    Swipe.SLOW,
                    { floatArrayOf(it.width * column, it.height * if (reverse) 0.27f else 0.72f) },
                    { floatArrayOf(it.width * column, it.height * if (reverse) 0.72f else 0.27f) },
                    Press.FINGER,
                ),
            )
        }
        error("Control unavailable")
    }

    fun click(label: String, reverse: Boolean = false) {
        reveal(label, reverse)
        await(label) {
            nodes().filter { matches(it, label) }.asSequence()
                .flatMap { node -> generateSequence(node) { it.parent } }
                .firstOrNull { it.isClickable && it.isEnabled }
                ?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
        }
    }

    fun signIn() {
        reachSignedOut()
        assertNoProtectedDestinations()
        click("Use demo details")
        click("Sign In")
    }

    fun home() {
        expect("Home")
        reveal("Welcome", reverse = true)
        await("Conserved Home total") {
            nodes().any { it.text?.contains(formatMoney(Money(127_000, CurrencyCode.TRY), locale)) == true }
        }
    }

    fun logout() {
        click("Profile")
        click("Log out")
        expect("Sign In")
        assertNoProtectedDestinations()
    }

    fun ledger(after: Boolean): LedgerSnapshot {
        lateinit var entry: BankingTestEntryPoint
        scenario.onActivity { entry = EntryPointAccessors.fromActivity(it, BankingTestEntryPoint::class.java) }
        val snapshot = runBlocking {
            withTimeout(10_000) {
                val accounts = (entry.accounts().observeAccounts().first() as BankingResult.Success).value
                val page = (entry.transactions().getHistoryPage(TransactionHistoryQuery()) as BankingResult.Success).value
                assertEquals(null, page.next)
                LedgerSnapshot(accounts, page.transactions)
            }
        }
        val accounts = snapshot.accounts
        assertEquals(4, accounts.size)
        val everyday = accounts.single { it.label == "Everyday" }
        val savings = accounts.single { it.label == "Savings" }
        assertEquals(if (after) 62_000L else 87_000L, everyday.bookedBalance.minorUnits)
        assertEquals(if (after) 60_000L else 85_000L, everyday.availableBalance?.minorUnits)
        assertEquals(if (after) 65_000L else 40_000L, savings.bookedBalance.minorUnits)
        assertEquals(null, savings.availableBalance)
        assertEquals(Money(127_000, CurrencyCode.TRY), everyday.bookedBalance + savings.bookedBalance)
        assertEquals(
            setOf(Money(16_500, CurrencyCode.EUR), Money(29_900, CurrencyCode.USD)),
            snapshot.otherCurrencies.map { it.bookedBalance }.toSet(),
        )
        val legs = snapshot.history.filter { it.isLeg() }
        assertEquals(9, snapshot.history.size - legs.size)
        assertEquals(if (after) 2 else 0, legs.size)
        if (after) {
            val debit = legs.single { it.id.accountId == everyday.id }
            val credit = legs.single { it.id.accountId == savings.id }
            assertEquals(Money(-25_000, CurrencyCode.TRY), debit.amount)
            assertEquals(-debit.amount, credit.amount)
            assertTrue(legs.all { it.status == TransactionStatus.Booked && it.category == TransactionCategory.Transfer })
            assertEquals(requireNotNull(debit.bookedAt), credit.bookedAt)
            val id = TransferOperationId(debit.id.value.removePrefix("demo-transfer:v1:").removeSuffix(":D"))
            assertTrue(credit.id.value == "demo-transfer:v1:${id.value}:C")
        }
        return snapshot
    }

    fun inspect(stage: String) {
        home()
        capture("$stage-home")
        click("View all")
        await("Account list has replaced Home") { visible("My accounts") && visible("Back") && !visible("Welcome") }
        reveal("Everyday", column = 0.35f)
        capture("$stage-accounts")
        for (label in listOf("Everyday", "Savings")) {
            reveal(label, column = 0.35f)
            click(label)
            expect("Booked balance")
            capture("$stage-${label.lowercase()}")
            if (label == "Everyday" && stage == "before") {
                reveal("Send", column = 0.7f)
                click("Send")
                expect("Choose a destination account")
                assertTrue(visible("Everyday"))
                capture("preselected")
                pressBack()
                expect("Booked balance")
            }
            pressBack()
            expect("My accounts")
        }
        pressBack()
        home()
        reveal("View all transactions", column = 0.7f)
        click("View all transactions")
        expect("Transaction history")
        if (stage == "after") {
            for (minor in listOf(-25_000L, 25_000L)) {
                val signed = formatMoney(Money(minor, CurrencyCode.TRY), locale, true)
                await("New booked transaction") { nodes().any { it.text?.contains(signed) == true } }
            }
        }
        capture("$stage-history")
        pressBack()
        home()
    }

    fun transfer(recreate: Boolean) {
        click("Transfer")
        await("Transfer account selection") {
            visible("Choose a source account") && !visible("Welcome") && !visible("My accounts")
        }
        capture("draft")
        click("Everyday")
        expect("Choose a destination account")
        capture("destination")
        click("Savings")
        reveal("Review transfer")
        for (digit in listOf("2", "5", "0")) click(digit)
        await("Entered amount on the keypad") {
            nodes().any { it.text?.toString() == "TRY " + String.format(locale, "%d", 250) }
        }
        capture("amount")
        click("Review transfer")
        expect("Transfer review")
        if (recreate) {
            scenario.recreate()
            expect("Transfer review")
        }
        ledger(after = false)
        capture("review")
        click("Confirm Demo transfer")
        expect("Transfer successful")
        capture("success")
    }

    fun receipt(snapshot: LedgerSnapshot, recovered: Boolean = false) {
        click("View receipt")
        expect("Demo receipt")
        capture(if (recovered) "recovered-receipt" else "receipt")
        reveal("Demo reference")
        val id = snapshot.history.first { it.isLeg() }.id.value.split(':')[2]
        assertTrue("Receipt must link to the actual pair", visible(id))
        capture(if (recovered) "recovered-reference" else "reference")
        click("Done")
        home()
    }

    fun recover() {
        click("Transfer")
        expect("Transfer activity")
        click("Transfer activity")
        expect("Succeeded")
        capture("activity")
        click("Succeeded")
        expect("Transfer successful")
        capture("recovered-success")
        receipt(ledger(after = true), recovered = true)
    }

    fun capture(name: String) {
        if (!evidence) return
        settled()
        var permitted = false
        scenario.onActivity {
            permitted = it.hasWindowFocus() && it.lifecycle.currentState == Lifecycle.State.RESUMED &&
                it.window.attributes.flags and FLAG_SECURE == 0
        }
        if (!permitted || !visible("Home") || visible("Sign In") || visible("Unlock")) return
        val bitmap = automation.takeScreenshot() ?: return
        try {
            instrumentation.targetContext.cacheDir.resolve("transfer-room-$name.png").outputStream().use {
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        } finally {
            bitmap.recycle()
        }
    }
}
