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
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferFailure
import io.github.harunnorhan.vaultroid.core.financialui.formatBookingDetails
import io.github.harunnorhan.vaultroid.core.financialui.formatMoney
import io.github.harunnorhan.vaultroid.feature.transfer.TransferAction
import io.github.harunnorhan.vaultroid.feature.transfer.TransferUiState
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class TransferScreenTest {
    @get:Rule
    val compose = createComposeRule(effectContext = object : MotionDurationScale {
        override val scaleFactor = 0f
    })

    private val host = TransferTestContent()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val locale get() = instrumentation.targetContext.resources.configuration.locales[0]
    private val viewport get() = compose.onNodeWithTag("transfer_host")
    private val toggle get() = compose.onNodeWithTag("transfer_visibility")
    private val editor get() = compose.onNodeWithTag("transfer_amount")
    private val review get() = compose.onNodeWithTag("transfer_review")
    private val confirm get() = compose.onNodeWithTag("transfer_confirm")
    private val heading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
    private val announcement = SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion)

    private fun render(state: TransferUiState) {
        host.state = state
        compose.setContent { host.Render() }
    }

    private fun show(state: TransferUiState) = compose.runOnIdle { host.state = state }

    private fun event(expected: TransferAction) = compose.runOnIdle { assertEquals(expected, host.actions.last()) }

    // Opt-in captures of synthetic content only. Production window protection is never changed.
    private fun evidence(name: String) {
        if (InstrumentationRegistry.getArguments().getString("transferEvidence") != "true") return
        val bitmap = viewport.captureToImage().asAndroidBitmap()
        instrumentation.targetContext.cacheDir.resolve("transfer-host-$name.png").outputStream().use {
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    @Test
    fun explicitChoiceAndPreselectionNeverSubstituteAnUnavailableSource() {
        render(host.draft)
        compose.onNodeWithText("Money transfer").assert(heading)
        compose.onNodeWithText("Demo").assertIsDisplayed()
        compose.onNodeWithTag("transfer_activity").assertHeightIsAtLeast(48.dp)
        evidence("draft")
        compose.onNode(hasTestTag("transfer_source") and hasText("Everyday")).assertHeightIsAtLeast(48.dp).performClick()
        event(TransferAction.SelectSource(host.source.key))
        show(host.selected)
        compose.onNodeWithText("Choose a destination account").assert(heading)
        evidence("preselected")
        compose.onNodeWithTag("transfer_destination").assert(hasText("Savings")).performClick()
        event(TransferAction.SelectDestination(host.destination.key))
        show(host.entry.copy(digits = "", ready = false))
        review.assertIsNotEnabled()
        evidence("selection")
        show(host.draft.copy(source = host.destination, problem = TransferFailure.UnknownAvailableBalance))
        compose.onNodeWithText("Available balance unknown").assertIsDisplayed()
        compose.onNodeWithTag("transfer_destination").assertDoesNotExist()
        editor.assertDoesNotExist()
        evidence("unknown")
        compose.onNodeWithText("Savings").performClick()
        event(TransferAction.SelectSource(null))
    }

    @Test
    fun keypadAndHardwareInputReachSeparateReviewWithoutConfirmationOrTextField() {
        render(host.entry)
        editor.assert(announcement).assertIsDisplayed()
        evidence("amount")
        val editable = SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText)
        assertTrue(compose.onAllNodes(editable, useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        for (key in listOf("1", "5", "0", "Delete")) {
            compose.onNodeWithText(key).performScrollTo().assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
                .performClick()
            event(if (key == "Delete") TransferAction.Delete else TransferAction.Input(key.single(), locale))
        }
        compose.onNode(hasContentDescription("Decimal separator")).assertHeightIsAtLeast(48.dp)
        editor.performScrollTo().performSemanticsAction(SemanticsActions.RequestFocus).assertIsFocused()
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_7)
        event(TransferAction.Input('7', locale))
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_SPACE)
        event(TransferAction.Input(' ', locale))
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DEL)
        event(TransferAction.Delete)
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_ENTER)
        event(TransferAction.Review)
        compose.runOnIdle { assertFalse(TransferAction.Confirm in host.actions) }
        confirm.assertDoesNotExist()
        review.performScrollTo().assertIsEnabled().assertHeightIsAtLeast(48.dp).performClick()
        event(TransferAction.Review)
        show(host.review)
        editor.assertDoesNotExist()
        compose.onNodeWithText("Transfer review").assert(heading)
        compose.onNode(hasText("Demo fee") and hasText("TRY " + formatMoney(host.summary.fee, locale))).assertExists()
        evidence("review")
        confirm.performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
        event(TransferAction.Confirm)
    }

    @Test
    fun invalidAmountsAnnounceWhyReviewIsBlocked() {
        render(host.entry.copy(digits = "0", problem = TransferFailure.InvalidAmount, ready = false))
        editor.assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Error))
        review.assertIsNotEnabled()
        evidence("invalid")
        show(host.entry.copy(digits = "800", problem = TransferFailure.InsufficientAvailableFunds, ready = false))
        compose.onNodeWithText("Insufficient available funds.").assert(announcement)
        review.assertIsNotEnabled()
        evidence("insufficient")
        show(host.entry.copy(problem = TransferFailure.UnsupportedPrecision, ready = false))
        editor.assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Error))
        review.assertIsNotEnabled()
    }

    @Test
    fun hidingRemovesMonetarySemanticsInputReviewAndConfirmationAcrossStates() {
        render(host.entry)
        toggle.assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp).performClick()
        toggle.assert(hasContentDescription("Show amounts"))
        val values = (host.draft.sources + host.destination).flatMap { listOfNotNull(it.booked, it.available) }
            .plus(host.amount).plus(host.summary.fee).map { formatMoney(it, locale) } + host.entry.digits
        val leak = SemanticsMatcher("monetary payload") { node ->
            val labels = node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
                node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
                listOfNotNull(
                    node.config.getOrNull(SemanticsProperties.StateDescription),
                    node.config.getOrNull(SemanticsProperties.EditableText)?.text,
                )
            labels.any { label -> values.any { it in label } }
        }
        for (state in listOf(
            host.entry, host.draft, host.selected, host.activity, host.receipt, TransferUiState.Success(host.amount),
            host.review.copy(prepared = true), host.review,
        )) {
            show(state)
            for (unmerged in listOf(false, true)) {
                assertTrue(compose.onAllNodes(leak, unmerged).fetchSemanticsNodes().isEmpty())
                for (tag in listOf("transfer_amount", "transfer_review", "transfer_confirm")) {
                    compose.onNodeWithTag(tag, unmerged).assertDoesNotExist()
                }
            }
        }
        evidence("hidden")
        compose.onNodeWithText("Show amounts to continue").performScrollTo().performClick()
        confirm.assertIsEnabled()
    }

    @Test
    fun outcomeActionsAreStatusSpecificAndReducedMotionLeavesAStableResult() {
        render(TransferUiState.Submitting)
        compose.onNode(heading and hasText("Submitting transfer")).assert(announcement)
        confirm.assertDoesNotExist()
        compose.onNodeWithText("Done").assertDoesNotExist()
        evidence("submitting")
        show(TransferUiState.Uncertain)
        compose.onNodeWithText("Outcome unknown").assert(announcement)
        compose.onNodeWithText("View receipt").assertDoesNotExist()
        evidence("uncertain")
        compose.onNodeWithText("Check status").performClick()
        event(TransferAction.Retry)
        show(TransferUiState.Rejected(TransferFailure.InsufficientBookedFunds))
        compose.onNodeWithText("Transfer rejected").assert(announcement)
        compose.onNodeWithText("View receipt").assertDoesNotExist()
        evidence("rejected")
        show(TransferUiState.Success(host.amount))
        compose.onNodeWithText("Transfer successful").assert(announcement)
        val before = viewport.captureToImage().asAndroidBitmap()
        compose.mainClock.advanceTimeBy(650)
        assertTrue(before.sameAs(viewport.captureToImage().asAndroidBitmap()))
        evidence("success")
        compose.onNodeWithText("View receipt").performClick()
        event(TransferAction.Receipt)
        show(host.receipt)
        compose.onNodeWithText("Demo receipt").assert(heading)
        compose.onNodeWithText("Succeeded").assertExists()
        compose.onNodeWithText(host.receipt.reference).assert(hasText("Demo reference"))
        val time = formatBookingDetails(host.receipt.completedAt, locale, ZoneId.systemDefault())
        compose.onNodeWithText(time).assert(hasText("Completed"))
        evidence("receipt")
        compose.onNodeWithText("Done").performScrollTo().assertIsDisplayed().performClick()
        event(TransferAction.Done)
    }

    @Test
    fun recoverySeparatesStatusLookupFromExplicitPreparedConfirmation() {
        render(host.activity)
        compose.onNodeWithText("Transfer activity").assert(heading)
        evidence("activity")
        compose.onNodeWithText("Prepared").assertHeightIsAtLeast(48.dp).performClick()
        event(TransferAction.SelectOperation(host.activity.items.single { it.status.name == "Prepared" }.key))
        show(TransferUiState.Prepared)
        confirm.assertDoesNotExist()
        compose.onNodeWithText("Review prepared transfer").performClick()
        event(TransferAction.OpenPrepared)
        show(host.review.copy(prepared = true))
        compose.onNodeWithText("Review prepared transfer").assert(heading)
        compose.onNodeWithText("Edit transfer").assertDoesNotExist()
        evidence("recovered")
        confirm.assert(hasText("Confirm prepared transfer")).performScrollTo().performClick()
        event(TransferAction.Confirm)
        show(TransferUiState.Missing)
        confirm.assertDoesNotExist()
        compose.onNodeWithText("View receipt").assertDoesNotExist()
        show(TransferUiState.Unavailable)
        compose.onNodeWithText("Retry").performClick()
        event(TransferAction.Retry)
        show(TransferUiState.Invalidated)
        viewport.assertDoesNotExist()
    }

    @Test
    fun actualPaneWidthAndFontScaleDriveReflowDuringResizing() {
        render(host.entry.copy(digits = "92233720368547758.07", problem = TransferFailure.InsufficientBookedFunds, ready = false))
        fun resize(window: Int, available: Int, scale: Float) = compose.runOnIdle {
            host.width = window
            host.available = available
            host.scale = scale
            host.height = if (window >= 840) 720 else 960
        }
        for (window in listOf(320, 599, 600, 601, 839, 840, 841, 1199, 1200, 1201)) {
            val available = if (window >= 600) window - 88 else window
            for (scale in listOf(1f, 1.3f, 2f)) {
                resize(window, available, scale)
                val split = compose.onNodeWithTag("transfer_split")
                val expectSplit = window >= 840 && (scale < 2f || window >= 1199)
                if (expectSplit) split.assertExists() else split.assertDoesNotExist()
                val result = mutableListOf<TextLayoutResult>()
                editor.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(result) }
                assertFalse("Entry overflow at $window dp, scale $scale", result.single().hasVisualOverflow)
            }
        }
        resize(840, 720, 1f)
        compose.onNodeWithTag("transfer_split").assertDoesNotExist()
        resize(1200, 1112, 1f)
        show(host.entry)
        evidence("expanded")
        resize(320, 320, 2f)
        review.performScrollTo().assertIsDisplayed().performClick()
        event(TransferAction.Review)
        show(host.review)
        evidence("large-font")
        confirm.performScrollTo().assertIsDisplayed().performClick()
        event(TransferAction.Confirm)
    }
}
