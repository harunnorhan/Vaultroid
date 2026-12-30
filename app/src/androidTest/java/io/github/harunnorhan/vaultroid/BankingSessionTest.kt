package io.github.harunnorhan.vaultroid

import android.app.UiAutomation
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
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
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountId
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode
import io.github.harunnorhan.vaultroid.core.domain.banking.Money
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionHistoryQuery
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionId
import io.github.harunnorhan.vaultroid.core.financialui.formatBookingTime
import io.github.harunnorhan.vaultroid.core.financialui.formatMoney
import java.time.ZoneId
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
    // On a tablet the list and detail scroll independently. Both points are inside the single phone pane.
    private val listColumn = 0.35f
    private val detailColumn = 0.7f
    private val locale get() = InstrumentationRegistry.getInstrumentation().targetContext.resources.configuration.locales[0]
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
                openDetails("Everyday")
                openTransaction("Fable Market", detailColumn)
                Log.i("HistoryProbe", "before process exit pid=" + android.os.Process.myPid())
                scenario.moveToState(Lifecycle.State.CREATED)
                leaveForProcessExit = true
            }
        } finally {
            if (!leaveForProcessExit) scenario.close()
        }
    }

    @Test
    fun freshProcessRequiresAuthentication() {
        if (processProbe) {
            assertTrue(database.isFile)
            Log.i("HistoryProbe", "after restart pid=" + android.os.Process.myPid())
        }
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
            clickDescription("Hide amounts")
            await("Hidden balances") { amountsHidden() }
            scenario.recreate()
            await("Retained Home with hidden amounts") { visible("Home") && amountsHidden() }
            openDetails("Everyday")
            assertHiddenAccount()
            scenario.recreate()
            awaitDetails("Everyday")
            assertHiddenAccount()
            val recreated = scenario.banking()
            recreated.assertFixtures()
            openTransaction("Fable Market", detailColumn)
            assertHiddenAccount()
            val historyBeforeLock = recreated.transactions().observeHistoryChanges()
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
            historyBeforeLock.assertExpired()
            recreated.assertFixtures()

            val beforeLogout = recreated.transactions().observeTransactions(everyday, 1)
            openDetails("Everyday")
            clickDescription("Hide amounts")
            assertHiddenAccount()
            scenario.captureAccounts("hidden")
            pressBack()
            await("Direct Back to Home") { !hasAction("Back") && (visible("Welcome") || visible("View all")) }
            revealControl("Show amounts", backwards = true)
            await("Home still hidden") { amountsHidden() }
            openList()
            assertHiddenAccount()
            openDetails("Savings")
            assertHiddenAccount()
            openHistory()
            assertHiddenAccount()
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
    fun accountListAndDetailsRenderOnlyTheSelectedRoomHistory() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            reachSignedOut()
            authenticate()
            val banking = scenario.banking()
            val accounts = runBlocking { withTimeout(10_000) { banking.accounts().observeAccounts().first().success() } }
            openList()
            val twoPanes = visible("Select an account")
            scenario.captureAccounts("list")
            val list = readRows(listColumn)
            assertEquals(4, accounts.size)
            val labels = accounts.map { it.label }
            assertTrue("Unexpected account order", list.filter { it in labels } == labels)
            accounts.forEach { account ->
                val booked = amount(account.bookedBalance.minorUnits, account.currency)
                assertTrue("Missing Room account or balance", list.contains(account.label) && list.contains(booked))
            }
            revealControl("Everyday", backwards = true)
            val visits = listOf("Everyday", "Savings", "Travel")
            for (label in visits) {
                val account = accounts.single { it.label == label }
                val history = runBlocking {
                    withTimeout(10_000) { banking.transactions().observeTransactions(account.id, 5).first().success() }
                }
                assertTrue("Incorrect repository scope", history.isNotEmpty() && history.all { it.id.accountId == account.id })
                openDetails(label)
                scenario.captureAccounts(label.lowercase())
                val rows = readRows(detailColumn)
                val text = rows.joinToString(" ")
                val booked = amount(account.bookedBalance.minorUnits, account.currency)
                val available = account.availableBalance?.let { amount(it.minorUnits, it.currency) } ?: "Available unknown"
                assertTrue("Missing booked or available balance", text.contains(booked) && text.contains(available))
                assertTrue("Expected a transaction preview", text.contains("Recent transactions"))
                val expected = history.map { amount(it.amount.minorUnits, it.amount.currency, signed = true) }
                assertTrue("Expected only the selected account in repository order", signedAmounts(rows) == expected)
                history.mapNotNull { it.bookedAt }.forEach { time ->
                    assertTrue("Missing booking time", text.contains(formatBookingTime(time, locale, ZoneId.systemDefault())))
                }
                if (label == "Everyday") {
                    assertTrue("Missing pending hold", text.contains("Mica Bakery") && text.contains("Pending"))
                    assertTrue("Incorrect purchase", text.contains("Fable Market") && !text.contains("Orbit Ferry"))
                    scenario.captureAccounts("transactions")
                    revealControl("Account information", detailColumn, backwards = true)
                    click("Account information")
                    val info = readRows(detailColumn).joinToString(" ")
                    val updated = formatBookingTime(account.updatedAt, locale, ZoneId.systemDefault())
                    assertTrue("Missing account metadata", info.contains("Last updated") && info.contains(updated))
                    assertTrue("Missing account identity", info.contains("Account label") && info.contains(label))
                    assertTrue("Missing account currency", info.contains("Currency") && info.contains(account.currency.name))
                    scenario.captureAccounts("information")
                } else {
                    assertTrue("Unexpected pending hold", !text.contains("Mica Bakery") && !text.contains("Pending"))
                    if (label == "Travel") assertTrue("Missing foreign purchase", text.contains("Orbit Ferry"))
                }
                // Switch the selected account in place on wide windows. Back must skip earlier selections.
                if (!twoPanes || label == visits.last()) {
                    clickDescription("Back")
                    awaitList()
                    if (twoPanes) assertTrue(visible("Select an account"))
                }
            }
            pressBack()
            await("Back to Home") { !hasAction("Back") && (visible("Welcome") || visible("View all")) }
            revealControl("View all")
        }
    }

    @Test
    fun dashboardShowsBookedAvailableAndFiveMostRecentTransactions() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            reachSignedOut()
            authenticate()
            scenario.captureDashboard("visible")
            clickDescription("Hide amounts")
            await("All summary amounts masked") { amountsHidden() }
            scenario.captureDashboard("hidden")
            clickDescription("Show amounts")
            await("Summary revealed") { hasAmount(127_000, CurrencyCode.TRY) }

            // Read the rendered lazy rows through the platform, independently of the repository probe.
            val rows = readRows(0.6f)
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
            val signed = signedAmounts(rows)
            assertTrue("Expected exactly five ordered, signed amounts, found ${signed.size}", signed == expected)
            assertTrue("Undated hold must follow the preview", !text.contains("Mica Bakery"))
        }
    }

    @Test
    fun transactionHistoryAndDetailsUseAuthorizedRoomData() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            reachSignedOut()
            authenticate()
            val banking = scenario.banking()
            banking.assertFixtures()
            scenario.captureDashboard("origin")
            openHistory()
            await("All-account history") { visible("Fable Market") && visible("Fee") }
            scenario.captureTransactions("history")
            openTransaction("Fable Market")
            await("Outgoing details") {
                visible("Outgoing") && visible("Booked") && hasAmount(-12_500, CurrencyCode.TRY)
            }
            scenario.captureTransactions("outgoing")
            if (arguments.getString("rotationProbe") == "true") scenario.verifyRotation()
            clickDescription("Hide amounts")
            assertHiddenAccount()
            scenario.captureTransactions("hidden")
            pressBack()
            await("Return to hidden history") { hasAction("Filters") && !visible("Status") }
            assertHiddenAccount()
            clickDescription("Show amounts")
            await("History revealed") { hasAmount(-12_500, CurrencyCode.TRY) }
            search("oRbit")
            await("Literal merchant search") {
                hasAction("Clear search") && visible("End of history") && visible("Orbit Ferry") && !visible("Fable Market")
            }
            scenario.captureTransactions("search")
            search("no such merchant")
            await("No matching merchant") { visible("No matching transactions") }
            scenario.captureTransactions("no-match")
            clickDescription("Clear search")
            await("Clear search") { visible("Fable Market") }
            clickDescription("Filters")
            await("Filter editor") { visible("Apply") && visible("Reset") }
            scenario.captureTransactions("filters")
            revealControl("Incoming")
            click("Incoming")
            await("Incoming selected in draft") {
                dashboardNodes().filter { it.text?.toString() == "Incoming" }
                    .any { node -> generateSequence(node) { it.parent }.any { it.isSelected || it.checkedOption() } }
            }
            click("Apply")
            await("Committed direction") {
                hasAction("Filters") && !visible("Apply") && visible("Transfer") && visible("Reset") && !visible("Fable Market")
            }
            scenario.captureTransactions("filtered")
            openTransaction("Transfer")
            await("Incoming details") { visible("Incoming") && visible("Booked") }
            scenario.captureTransactions("incoming")
            pressBack()
            await("Retained direction") { visible("Reset") && !visible("Status") && visible("Transfer") }
            click("Reset")
            await("Reset history") { visible("Fable Market") }
            pressBack()
            await("Home origin") { !hasAction("Back") && visible("Home") }
            revealControl("Everyday", backwards = true)
            openDetails("Everyday")
            scenario.captureAccounts("origin")
            openHistory()
            await("Everyday history") { visible("Fable Market") && visible("Everyday · TRY") }
            scenario.captureTransactions("account")
            val rows = readRows(listColumn)
            assertTrue("Only the selected account", "Mica Bakery" in rows && "Orbit Ferry" !in rows)
            openTransaction("Mica Bakery")
            await("Undated pending purchase") { visible("Pending") && visible("Booking date unavailable") }
            scenario.captureTransactions("pending")
            pressBack()
            await("History origin") { visible("Transaction history") && !visible("Status") }
            pressBack()
            awaitDetails("Everyday")
        }
    }

    // Opt in only on an isolated emulator with its default, unlocked orientation.
    private fun ActivityScenario<MainActivity>.verifyRotation() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val automation = instrumentation.uiAutomation
        fun orientation() = instrumentation.targetContext.resources.configuration.orientation
        val initial = orientation()
        try {
            check(automation.setRotation(UiAutomation.ROTATION_FREEZE_90))
            await("Selection after rotation") {
                orientation() != initial && visible("Transaction details") && visible("Fable Market")
            }
            captureTransactions(if (initial == Configuration.ORIENTATION_PORTRAIT) "landscape" else "portrait")
        } finally {
            automation.setRotation(UiAutomation.ROTATION_UNFREEZE)
        }
        await("Restored detail selection") {
            orientation() == initial && visible("Transaction details") && visible("Fable Market") && visible("Status")
        }
    }

    private fun AccessibilityNodeInfo.checkedOption(): Boolean =
        if (Build.VERSION.SDK_INT >= 36) checked == AccessibilityNodeInfo.CHECKED_STATE_TRUE
        else @Suppress("DEPRECATION") isChecked

    private fun search(input: String) {
        val arguments = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, input)
        }
        await("Editable transaction search") {
            dashboardNodes().firstOrNull { it.isEditable }?.performAction(
                AccessibilityNodeInfo.ACTION_SET_TEXT, arguments,
            ) == true
        }
    }

    private fun openTransaction(label: String, column: Float = listColumn) {
        revealControl(label, column)
        click(label)
        await("Transaction details") { visible("Transaction details") && visible("Demo") && visible("Status") }
    }

    private fun openHistory() {
        revealControl("View all transactions", detailColumn)
        click("View all transactions")
        await("Authorized history") { visible("Transaction history") && hasAction("Filters") }
    }

    private fun amount(minor: Long, code: CurrencyCode, signed: Boolean = false): String {
        return "$code ${formatMoney(Money(minor, code), locale, signed)}"
    }

    private fun signedAmounts(rows: Set<String>) = rows.filter { row ->
        CurrencyCode.entries.any { row.startsWith("$it +") || row.startsWith("$it -") }
    }

    private fun openList() {
        revealControl("View all")
        click("View all")
        awaitList()
    }

    private fun awaitList() {
        await("Authorized account list") {
            hasAction("Back") && !visible("Account information") &&
                !visible("Booked balance") && (visible("Everyday") || visible("Savings"))
        }
        revealControl("My accounts", backwards = true)
    }

    private fun openDetails(label: String) {
        revealControl(label)
        click(label)
        awaitDetails(label)
    }

    private fun awaitDetails(label: String) {
        await("Selected account") { hasAction("Back") && visible("Demo") && visible(label) && visible("Booked balance") }
    }

    private fun hasAction(label: String) = dashboardNodes().any { it.contentDescription?.toString() == label }

    private fun assertHiddenAccount() {
        await("Hidden account amounts") { amountsHidden() }
        val money = Regex("""(?:TRY|EUR|USD)\s[+-]?\p{Nd}""")
        assertTrue("Unmasked account amount", dashboardNodes().none { node ->
            money.containsMatchIn("${node.text} ${node.contentDescription}")
        })
    }

    private fun revealControl(label: String, column: Float = listColumn, backwards: Boolean = false) {
        repeat(6) {
            InstrumentationRegistry.getInstrumentation().uiAutomation.waitForIdle(300, 5_000)
            if (dashboardNodes().any { it.text?.toString() == label || it.contentDescription?.toString() == label }) return
            swipe(column, backwards)
        }
        error("Could not find $label")
    }

    private fun readRows(column: Float): Set<String> {
        val rows = linkedSetOf<String>()
        repeat(6) { page ->
            InstrumentationRegistry.getInstrumentation().uiAutomation.waitForIdle(300, 5_000)
            val labels = dashboardNodes().mapNotNull { it.text?.toString() }
            if (!rows.addAll(labels) && page > 1) return rows
            swipe(column)
        }
        return rows
    }

    private fun swipe(column: Float, backwards: Boolean = false) {
        onView(isRoot()).perform(
            GeneralSwipeAction(
                Swipe.SLOW,
                { floatArrayOf(it.width * column, it.height * if (backwards) 0.28f else 0.72f) },
                { floatArrayOf(it.width * column, it.height * if (backwards) 0.72f else 0.28f) },
                Press.FINGER,
            ),
        )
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
        assertTrue(!visible("Transaction history") && !visible("Transaction details"))
        assertTrue(!visible("Demo") && !visible("Welcome") && !hasAmount(127_000, CurrencyCode.TRY))
        assertTrue(!visible("My accounts") && !visible("Everyday") && !visible("Account information"))
    }

    private fun clickDescription(label: String) {
        await(label) {
            dashboardNodes().filter { it.contentDescription?.toString() == label }
                .flatMap { node -> generateSequence(node) { it.parent } }
                .firstOrNull { it.isClickable && it.isEnabled }
                ?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
        }
    }

    private fun ActivityScenario<MainActivity>.captureDashboard(name: String) {
        if (!collectHomeEvidence) return
        captureAuthenticated { it.saveHomeEvidence("room-$name") }
    }

    private fun ActivityScenario<MainActivity>.captureAccounts(name: String) {
        if (arguments.getString("accountsEvidence") != "true") return
        captureAuthenticated { bitmap ->
            val cache = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
            cache.resolve("accounts-room-$name.png").outputStream().use {
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        }
    }

    private fun ActivityScenario<MainActivity>.captureTransactions(name: String) {
        if (arguments.getString("transactionsEvidence") != "true") return
        captureAuthenticated { bitmap ->
            val cache = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
            cache.resolve("transactions-room-$name.png").outputStream().use {
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        }
    }

    private fun ActivityScenario<MainActivity>.captureAuthenticated(save: (Bitmap) -> Unit) {
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        automation.waitForIdle(300, 5_000)
        var permitted = false
        onActivity { activity ->
            permitted = activity.hasWindowFocus() && activity.lifecycle.currentState == Lifecycle.State.RESUMED &&
                activity.window.attributes.flags and FLAG_SECURE == 0
        }
        if (permitted && visible("Home") && !visible("Sign In") && !visible("Unlock")) {
            automation.takeScreenshot()?.let(save)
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
            assertEquals(denied, transactions().getHistoryPage(TransactionHistoryQuery()))
            assertEquals(denied, transactions().observeHistoryChanges().first())
        }
    }

    private fun BankingTestEntryPoint.assertFixtures() = runBlocking {
        withTimeout(10_000) {
            val snapshot = accounts().observeAccounts().first().success()
            assertEquals(4, snapshot.size)
            assertEquals(snapshot.single { it.id == everyday }, accounts().getAccount(everyday).success())
            val history = snapshot.flatMap { transactions().observeTransactions(it.id, 10).first().success() }
            assertEquals(9, history.size)
            val page = transactions().getHistoryPage(TransactionHistoryQuery()).success()
            assertEquals(history.toSet(), page.transactions.toSet())
            assertEquals(null, page.next)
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
            visible("Home") && visible("Welcome") && visible("Demo") && hasAmount(127_000, CurrencyCode.TRY) &&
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
