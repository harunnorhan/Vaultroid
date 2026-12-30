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
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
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
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode
import io.github.harunnorhan.vaultroid.core.domain.banking.Money
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionCategory
import io.github.harunnorhan.vaultroid.core.financialui.formatBookingDetails
import io.github.harunnorhan.vaultroid.core.financialui.formatMoney
import io.github.harunnorhan.vaultroid.feature.transactions.AppendStatus
import io.github.harunnorhan.vaultroid.feature.transactions.DetailStatus
import io.github.harunnorhan.vaultroid.feature.transactions.HistoryFilters
import io.github.harunnorhan.vaultroid.feature.transactions.HistoryStatus
import io.github.harunnorhan.vaultroid.feature.transactions.TransactionDetailsUiState
import io.github.harunnorhan.vaultroid.feature.transactions.TransactionHistoryUiState
import io.github.harunnorhan.vaultroid.feature.transactions.TransactionsAction
import io.github.harunnorhan.vaultroid.feature.transactions.TransactionsUiState
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class TransactionsScreenTest {
    @get:Rule
    val compose = createComposeRule(effectContext = object : MotionDurationScale {
        override val scaleFactor = 0f
    })

    private val host = TransactionsTestContent()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val locale get() = instrumentation.targetContext.resources.configuration.locales[0]
    private val viewport get() = compose.onNodeWithTag("transactions_host")
    private val list get() = compose.onNodeWithTag("transaction_history")
    private val details get() = compose.onNodeWithTag("transaction_details")
    private val back get() = compose.onNode(hasContentDescription("Back"))
    private val editor get() = compose.onNodeWithTag("transaction_filter_editor")
    private val apply get() = compose.onNodeWithTag("apply_filters")
    private val toggle get() = compose.onNodeWithTag("transactions_visibility")
    private fun render() = compose.setContent { host.Render() }
    private fun market() = compose.onNode(hasTestTag("history_transaction") and hasText("Cedar Market"))
    private fun show(history: TransactionHistoryUiState) = compose.runOnIdle { host.state = TransactionsUiState(history) }

    // The production activity and protected windows are never captured by this host.
    private fun evidence(name: String) {
        if (InstrumentationRegistry.getArguments().getString("transactionsEvidence") != "true") return
        val bitmap = viewport.captureToImage().asAndroidBitmap()
        instrumentation.targetContext.cacheDir.resolve("transactions-host-$name.png").outputStream().use {
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    @Test
    fun groupedRowsAndDetailsExposeActualStatusSignedAmountAndTimestamp() {
        render()
        compose.onNodeWithText("Demo").assertIsDisplayed()
        compose.onNodeWithText("Transaction history").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        market().assertHeightIsAtLeast(48.dp).assert(hasText("Everyday")).assert(hasText("Booked"))
        compose.onNodeWithText("Undated").assertIsDisplayed()
        evidence("history")
        list.performScrollToNode(hasText("End of history"))
        for ((item, name) in host.content.items.zip(listOf("outgoing", "incoming", "pending", "undated"))) {
            val row = item.row
            val amount = "${row.amount.currency} ${formatMoney(row.amount, locale, signed = true)}"
            val target = hasTestTag("history_transaction") and hasText(amount)
            list.performScrollToNode(target)
            compose.onNode(target).performClick()
            list.assertDoesNotExist()
            compose.onNodeWithText(amount).assertIsDisplayed()
            val status = if (item == host.unknown) "Unknown status" else row.status.name
            details.performScrollToNode(hasText(status))
            compose.onNodeWithText(status).assertIsDisplayed()
            val booking = row.bookedAt?.let { formatBookingDetails(it, locale, host.content.zone) } ?: "Booking date unavailable"
            details.performScrollToNode(hasText(booking))
            compose.onNodeWithText(booking).assertIsDisplayed()
            if (item == host.pending) compose.onNodeWithText("Booked").assertDoesNotExist()
            evidence(name)
            back.assertHeightIsAtLeast(48.dp).performClick()
        }
        show(host.content.copy(fixed = true, accounts = listOf(host.outgoing.account), items = listOf(host.outgoing, host.pending)))
        compose.onNodeWithText("Everyday · TRY").assertIsDisplayed()
        compose.onNodeWithText("Travel").assertDoesNotExist()
        evidence("account")
    }

    @Test
    fun searchDraftDiscardCustomDatesAndRemovableFilters() {
        render()
        compose.onNodeWithTag("transaction_search").performTextReplacement("Cedar")
        compose.runOnIdle { assertEquals(TransactionsAction.Search("Cedar"), host.actions.last()) }
        show(host.content.copy(search = "Cedar", items = listOf(host.outgoing)))
        compose.onNodeWithText("Cedar").assertExists()
        evidence("search")
        compose.onNode(hasContentDescription("Clear search")).performClick()
        val open = compose.onNodeWithTag("transaction_filters")
        open.assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp).performClick()
        compose.onNodeWithTag("filter_direction_Incoming").performClick().assertIsSelected()
        back.performClick()
        compose.onNodeWithTag("filter_direction_All").assertIsSelected()
        open.performClick()
        editor.assertIsDisplayed()
        evidence("filters")
        fun option(tag: String) = compose.onNodeWithTag(tag).also { editor.performScrollToNode(hasTestTag(tag)) }
        option("filter_category_Purchase").performClick().assertIsSelected()
        option("filter_status_Booked").performClick().assertIsSelected()
        option("filter_date_Custom").performClick()
        apply.assertIsNotEnabled()
        option("filter_start").performTextReplacement("2026-11-25")
        option("filter_end").performTextReplacement("2026-11-31")
        apply.assertIsNotEnabled()
        option("filter_end").performTextReplacement("2026-11-24")
        apply.assertIsNotEnabled()
        editor.performScrollToNode(hasText("End date must be on or after the start date."))
        option("filter_end").performTextReplacement("2026-11-26")
        apply.assertIsEnabled()
        evidence("dates")
        apply.performClick()
        compose.runOnIdle {
            val filters = host.state.history.filters
            assertEquals(TransactionCategory.Purchase, filters.category)
            assertEquals(LocalDate.of(2026, 11, 25), filters.start)
            assertEquals(LocalDate.of(2026, 11, 26), filters.end)
            host.state = host.state.copy(history = host.state.history.copy(items = listOf(host.outgoing)))
        }
        market().assertIsDisplayed()
        evidence("filtered")
        compose.onNode(hasContentDescription("Remove filter Purchase")).performClick()
        compose.runOnIdle { assertEquals(null, host.state.history.filters.category) }
        compose.onNodeWithText("Reset").performClick()
        compose.runOnIdle { assertEquals(HistoryFilters(), host.state.history.filters) }
    }

    @Test
    fun staticLoadingAndDistinctEmptyFailureRetryAndMissingStates() {
        host.state = TransactionsUiState()
        render()
        compose.onNode(hasContentDescription("Loading transactions")).assertIsDisplayed()
        val before = viewport.captureToImage().asAndroidBitmap()
        compose.mainClock.advanceTimeBy(550)
        assertTrue(before.sameAs(viewport.captureToImage().asAndroidBitmap()))
        evidence("loading")
        val empty = TransactionHistoryUiState(status = HistoryStatus.Empty)
        show(empty)
        compose.onNodeWithText("No transactions yet").assertIsDisplayed()
        evidence("empty")
        show(empty.copy(status = HistoryStatus.NoMatches, search = "No match"))
        compose.onNodeWithText("No matching transactions").assertIsDisplayed()
        evidence("no-match")
        show(empty.copy(status = HistoryStatus.Unavailable))
        compose.onNodeWithText("Transactions unavailable").assertIsDisplayed()
        evidence("error")
        compose.onNodeWithText("Retry").assertHeightIsAtLeast(48.dp).performClick()
        compose.runOnIdle { assertEquals(TransactionsAction.Retry, host.actions.last()) }
        show(host.content.copy(append = AppendStatus.Loading))
        list.performScrollToNode(hasText("Loading more transactions"))
        compose.onNodeWithText("Retry").assertDoesNotExist()
        evidence("append-loading")
        show(host.content.copy(append = AppendStatus.Failed))
        list.performScrollToNode(hasText("Retry"))
        market().assertExists()
        evidence("append-error")
        compose.onNodeWithText("Retry").performClick()
        compose.runOnIdle {
            assertEquals(TransactionsAction.RetryAppend, host.actions.last())
            host.state = host.state.copy(showDetails = true, details = TransactionDetailsUiState(DetailStatus.Missing))
        }
        compose.onNodeWithText("Transaction unavailable").assertIsDisplayed()
        market().assertDoesNotExist()
        compose.onNodeWithText("Retry").assertDoesNotExist()
        evidence("missing")
        show(empty.copy(status = HistoryStatus.Invalidated))
        viewport.assertDoesNotExist()
    }

    @Test
    fun keyboardMasksBothPanesAndBothSemanticsTrees() {
        host.width = 1200
        host.availableWidth = 1112
        host.select(host.incoming)
        render()
        compose.waitForIdle()
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_TAB)
        back.assertIsFocused()
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_TAB)
        toggle.assertIsFocused().assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_ENTER)
        toggle.assert(hasContentDescription("Show amounts"))
        val values = host.content.items.map { formatMoney(it.row.amount, locale) }
        val leak = SemanticsMatcher("monetary value") { node ->
            val texts = node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
                node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
                listOfNotNull(node.config.getOrNull(SemanticsProperties.StateDescription))
            texts.any { label -> values.any { label.contains(it) } }
        }
        fun assertMasked() {
            for (unmerged in listOf(false, true)) {
                assertTrue("Amount leaked", compose.onAllNodes(leak, unmerged).fetchSemanticsNodes().isEmpty())
            }
        }
        assertMasked()
        evidence("hidden")
        list.performScrollToNode(hasText("Elm Bakery"))
        details.performScrollToNode(hasText("Booked"))
        assertMasked()
        toggle.performClick()
        val signed = formatMoney(host.incoming.row.amount, locale, signed = true)
        compose.onNode(hasAnyAncestor(hasTestTag("transaction_details")) and hasText(signed, substring = true))
            .assertIsDisplayed()
    }

    @Test
    fun paneBreakpointsUseTheAvailableWidthAndAmountsReflowAtLargeScale() {
        host.width = 840
        host.availableWidth = 752
        render()
        compose.onNodeWithText("Select a transaction").assertIsDisplayed()
        evidence("unselected")
        market().performClick()
        market().assertIsSelected()
        assertTrue(list.fetchSemanticsNode().boundsInRoot.right <= details.fetchSemanticsNode().boundsInRoot.left)
        evidence("expanded")
        val huge = Money(Long.MIN_VALUE, CurrencyCode.TRY)
        compose.runOnIdle { host.select(host.outgoing.copy(row = host.outgoing.row.copy(amount = huge))) }
        fun checkLayout(window: Int, available: Int, scale: Float, split: Boolean) {
            compose.runOnIdle {
                host.width = window
                host.availableWidth = available
                host.scale = scale
            }
            if (split) list.assertIsDisplayed() else list.assertDoesNotExist()
            details.assertIsDisplayed()
            val result = mutableListOf<TextLayoutResult>()
            compose.onNode(hasText(formatMoney(huge, locale), substring = true), useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(result) }
            assertFalse("Amount overflow at $window/$available dp, scale $scale", result.single().hasVisualOverflow)
        }
        checkLayout(840, 720, 1f, false)
        checkLayout(839, 751, 1f, false)
        checkLayout(600, 512, 1.3f, false)
        checkLayout(599, 599, 1f, false)
        checkLayout(320, 320, 2f, false)
        compose.runOnIdle { host.select(host.outgoing) }
        evidence("large-font")
        compose.runOnIdle { host.select(host.outgoing.copy(row = host.outgoing.row.copy(amount = huge))) }
        checkLayout(1199, 1111, 1f, true)
        checkLayout(1200, 1112, 1.3f, true)
        compose.runOnIdle { host.select(host.outgoing) }
        list.performScrollToIndex(0)
        market().assertIsSelected()
        evidence("large")
    }
}
