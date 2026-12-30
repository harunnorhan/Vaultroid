package io.github.harunnorhan.vaultroid

import android.graphics.Bitmap
import android.view.KeyEvent
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode
import io.github.harunnorhan.vaultroid.core.domain.banking.Money
import io.github.harunnorhan.vaultroid.core.financialui.formatBookingTime
import io.github.harunnorhan.vaultroid.core.financialui.formatMoney
import io.github.harunnorhan.vaultroid.feature.accounts.AccountDetailsUiState
import io.github.harunnorhan.vaultroid.feature.accounts.AccountListUiState
import io.github.harunnorhan.vaultroid.feature.accounts.AccountsStatus
import io.github.harunnorhan.vaultroid.feature.accounts.AccountsUiState
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class AccountsScreenTest {
    @get:Rule
    val compose = createComposeRule(effectContext = object : MotionDurationScale {
        override val scaleFactor = 0f
    })

    private val host = AccountsTestContent()
    private val viewport get() = compose.onNodeWithTag("accounts_host")
    private val list get() = compose.onNodeWithTag("account_list")
    private val details get() = compose.onNodeWithTag("account_details")
    private val toggle get() = compose.onNodeWithTag("accounts_visibility")
    private val back get() = compose.onNode(hasContentDescription("Back"))
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val locale get() = context.resources.configuration.locales[0]
    private fun card(label: String) = compose.onNode(hasTestTag("account_card") and hasText(label))
    private fun render() = compose.setContent { host.Render() }

    // Only this isolated host is captured. Room and session assertions run independently in MainActivity.
    private fun evidence(name: String) {
        if (InstrumentationRegistry.getArguments().getString("accountsEvidence") != "true") return
        val bitmap = viewport.captureToImage().asAndroidBitmap()
        context.cacheDir.resolve("accounts-host-$name.png").outputStream().use {
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    @Test
    fun summarySelectionChangesEmphasisAndKeepsAllCardsSelectable() {
        render()
        compose.onNodeWithText("Demo").assertIsDisplayed()
        compose.onNodeWithText("My accounts").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        details.assertDoesNotExist()
        evidence("compact-list")
        val euro = compose.onNode(hasContentDescription("Highlight EUR total. All accounts stay listed."))
        euro.assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp).performClick()
        euro.assertIsSelected()
        compose.onNodeWithText("All accounts").assertIsDisplayed()
        evidence("emphasis")
        fun total(amount: Money) = compose.onNode(
            hasText("${amount.currency} ${formatMoney(amount, locale)}") and !hasTestTag("account_card"),
        ).fetchSemanticsNode().boundsInRoot
        assertTrue(total(host.travel.booked).top < total(host.everyday.booked + host.savings.booked).top)
        for (row in host.accounts.accounts) {
            list.performScrollToNode(hasText(row.label))
            card(row.label).assertIsDisplayed().assert(hasClickAction()).assertHeightIsAtLeast(48.dp)
        }
        card("Travel").performClick()
        list.assertDoesNotExist()
        details.assertIsDisplayed()
        compose.onNodeWithText("Travel").assertIsDisplayed()
        compose.onNodeWithText("EUR").assertIsDisplayed()
        evidence("foreign")
        back.assertHeightIsAtLeast(48.dp).performClick()
        compose.runOnIdle { assertEquals(1, host.backs) }
    }

    @Test
    fun detailsShowKnownAndUnknownBalancesDisabledActionsActivityAndVerifiedInformation() {
        host.select(host.everyday)
        render()
        compose.onNodeWithText("Available balance").assertIsDisplayed()
        compose.onNodeWithText("Booked balance").assertIsDisplayed()
        evidence("compact-details")
        details.performScrollToNode(hasText("Send"))
        compose.onNodeWithText("Send").assert(hasClickAction()).assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
        for (label in listOf("Deposit", "Share IBAN", "Settings")) {
            details.performScrollToNode(hasText(label))
            compose.onNodeWithText(label).assertIsNotEnabled().assert(!hasClickAction())
        }
        compose.onNodeWithText("Deposits, IBANs and settings are unavailable in Demo.").assertExists()
        for ((index, row) in host.state.details.transactions.withIndex()) {
            val signed = "${row.amount.currency} ${formatMoney(row.amount, locale, signed = true)}"
            details.performScrollToNode(hasText(signed))
            val item = compose.onNode(hasTestTag("account_transaction") and hasText(signed))
            item.assert(hasText(row.status.name)).assert(hasText(row.category.name)).assertIsDisplayed()
            row.merchant?.let { item.assert(hasText(it)) }
            row.bookedAt?.let { item.assert(hasText(formatBookingTime(it, locale, ZoneId.systemDefault()))) }
            if (index == 2) evidence("transactions")
        }
        details.performScrollToNode(hasText("Account information"))
        compose.onNodeWithText("Account information").assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithText("Account information").assertIsSelected()
        details.performScrollToNode(hasText("Last updated"))
        compose.onNode(hasText("Last updated") and hasText(formatBookingTime(host.updated, locale, ZoneId.systemDefault())))
            .assertIsDisplayed()
        compose.onNode(hasText("Account label") and hasText("Everyday")).assertExists()
        compose.onNode(hasText("Currency") and hasText("TRY")).assertExists()
        compose.onNodeWithTag("account_transaction").assertDoesNotExist()
        evidence("information")
        compose.runOnIdle { host.select(host.savings) }
        compose.onNodeWithText("Available unknown").assertIsDisplayed()
        compose.onNodeWithText("Available balance").assertDoesNotExist()
        compose.onNodeWithText("TRY ${formatMoney(host.savings.booked, locale)}").assertIsDisplayed()
        evidence("savings-unknown")
    }

    @Test
    fun zeroMotionLoadingEmptyUnavailableRestrictedAndStaleRemainDistinct() {
        host.state = AccountsUiState()
        render()
        compose.onNode(hasContentDescription("Loading accounts")).assertExists()
        toggle.assertDoesNotExist()
        val before = viewport.captureToImage().asAndroidBitmap()
        compose.mainClock.advanceTimeBy(550)
        assertTrue(before.sameAs(viewport.captureToImage().asAndroidBitmap()))
        evidence("loading")
        fun show(listState: AccountListUiState) = compose.runOnIdle { host.state = AccountsUiState(listState) }
        show(AccountListUiState(AccountsStatus.Ready))
        compose.onNodeWithText("No accounts yet").assertIsDisplayed()
        evidence("empty-list")
        show(AccountListUiState(AccountsStatus.Restricted))
        compose.onNodeWithText("This information is unavailable for this Demo session.").assertIsDisplayed()
        compose.onNodeWithText("Retry").assertDoesNotExist()
        show(AccountListUiState(AccountsStatus.Unavailable))
        compose.onNodeWithText("Accounts unavailable").assertIsDisplayed()
        evidence("error")
        compose.onNodeWithText("Retry").assertHeightIsAtLeast(48.dp).performClick()
        show(host.accounts.copy(status = AccountsStatus.Stale))
        compose.onNode(hasText("out of date", substring = true)).assertIsDisplayed()
        card("Everyday").assert(!hasClickAction())
        evidence("stale")
        compose.runOnIdle { host.width = 1200 }
        compose.onNodeWithText("Select an account").assertDoesNotExist()
        card("Everyday").assert(!hasClickAction())
        evidence("stale-wide")
        compose.onNodeWithText("Retry").performClick()
        compose.runOnIdle { assertEquals(2, host.retries) }
        show(AccountListUiState(AccountsStatus.Invalidated))
        viewport.assertDoesNotExist()
    }

    @Test
    fun missingAccountIsGenericWhileHistoryErrorsKeepTheAccount() {
        host.details = true
        host.state = host.state.copy(details = AccountDetailsUiState(AccountsStatus.Missing))
        render()
        compose.onNodeWithText("Account unavailable").assertIsDisplayed()
        compose.onNodeWithText("Everyday").assertDoesNotExist()
        compose.onNodeWithText("Retry").assertDoesNotExist()
        evidence("missing")
        compose.runOnIdle { host.select(host.everyday) }
        fun history(status: AccountsStatus) = compose.runOnIdle {
            host.state = host.state.copy(details = host.state.details.copy(historyStatus = status, transactions = emptyList()))
        }
        history(AccountsStatus.Loading)
        details.performScrollToNode(hasContentDescription("Loading transactions"))
        compose.onNodeWithText("No transactions yet").assertDoesNotExist()
        history(AccountsStatus.Ready)
        details.performScrollToNode(hasText("No transactions yet"))
        compose.onNodeWithText("No transactions yet").assertIsDisplayed()
        evidence("empty-history")
        history(AccountsStatus.Unavailable)
        details.performScrollToNode(hasText("Retry"))
        compose.onNodeWithText("Transactions unavailable").assertIsDisplayed()
        evidence("partial")
        compose.onNodeWithText("Retry").performClick()
        compose.runOnIdle { assertEquals(1, host.retries) }
        details.performScrollToIndex(0)
        compose.onNodeWithText("Everyday").assertIsDisplayed()
        compose.onNodeWithText("Booked balance").assertIsDisplayed()
    }

    @Test
    fun keyboardHidesEveryAmountInBothSemanticsTreesAcrossBothPanes() {
        host.width = 1200
        host.select(host.everyday)
        render()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        compose.waitForIdle()
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_TAB)
        back.assertIsFocused()
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_TAB)
        toggle.assertIsFocused().assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_ENTER)
        toggle.assert(hasContentDescription("Show amounts"))
        val amounts = host.accounts.accounts.flatMap { listOfNotNull(it.booked, it.available) } +
            host.accounts.totals.mapNotNull { it.amount } + host.state.details.transactions.map { it.amount }
        val values = amounts.map { formatMoney(it, locale) }
        val leak = SemanticsMatcher("unmasked monetary value") { node ->
            val labels = node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
                node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
                listOfNotNull(node.config.getOrNull(SemanticsProperties.StateDescription))
            labels.any { label -> values.any { label.contains(it) } }
        }
        fun assertMasked() {
            for (unmerged in listOf(false, true)) {
                assertTrue("Leaked amount", compose.onAllNodes(leak, unmerged).fetchSemanticsNodes().isEmpty())
            }
        }
        assertMasked()
        evidence("hidden")
        list.performScrollToNode(hasText("Travel"))
        details.performScrollToNode(hasText("Elm Bakery"))
        compose.onNodeWithText("Elm Bakery").assertIsDisplayed()
        assertMasked()
        toggle.performClick()
        compose.onNode(hasText(formatMoney(host.state.details.transactions.last().amount, locale), substring = true))
            .assertIsDisplayed()
    }

    @Test
    fun selectionSurvivesPostRailWidthAndFontChangesAndLongAmountsReflow() {
        host.width = 840
        host.availableWidth = 752
        render()
        compose.onNodeWithText("Select an account").assertIsDisplayed()
        evidence("unselected")
        card("Everyday").performClick()
        card("Everyday").assertIsSelected()
        val heading = hasAnyAncestor(hasTestTag("account_details")) and hasText("Everyday")
        compose.onNode(heading).assertIsDisplayed()
        assertTrue(list.fetchSemanticsNode().boundsInRoot.right <= details.fetchSemanticsNode().boundsInRoot.left)
        evidence("expanded")
        val huge = Money(Long.MIN_VALUE, CurrencyCode.KWD)
        compose.runOnIdle { host.select(host.everyday.copy(booked = huge, available = null)) }
        fun checkLayout(window: Int, available: Int, font: Float, split: Boolean) {
            compose.runOnIdle {
                host.width = window
                host.availableWidth = available
                host.scale = font
            }
            if (split) list.assertIsDisplayed() else list.assertDoesNotExist()
            compose.onNode(heading).assertIsDisplayed()
            val result = mutableListOf<TextLayoutResult>()
            compose.onNode(hasText(formatMoney(huge, locale), substring = true), useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(result) }
            assertFalse("Monetary overflow at $window/$available dp, scale $font", result.single().hasVisualOverflow)
        }
        checkLayout(840, 720, 1f, false)
        checkLayout(600, 512, 1.3f, false)
        checkLayout(320, 320, 2f, false)
        compose.runOnIdle { host.select(host.everyday) }
        evidence("large-font")
        compose.runOnIdle { host.width = 1200; host.availableWidth = 1112; host.scale = 1.3f }
        card("Everyday").assertIsSelected()
        compose.onNode(heading).assertIsDisplayed()
        evidence("large")
    }
}
