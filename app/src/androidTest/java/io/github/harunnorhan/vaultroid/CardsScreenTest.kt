package io.github.harunnorhan.vaultroid

import android.accessibilityservice.AccessibilityServiceInfo
import android.graphics.Bitmap
import android.view.KeyEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import io.github.harunnorhan.vaultroid.core.designsystem.layout.vaultroidWidth
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidTheme
import io.github.harunnorhan.vaultroid.core.domain.banking.CardStatus
import io.github.harunnorhan.vaultroid.core.domain.banking.CardType
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode
import io.github.harunnorhan.vaultroid.feature.cards.CardAction
import io.github.harunnorhan.vaultroid.feature.cards.CardUi
import io.github.harunnorhan.vaultroid.feature.cards.CardsContent
import io.github.harunnorhan.vaultroid.feature.cards.CardsScreen
import io.github.harunnorhan.vaultroid.feature.cards.CardsUiState
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class CardsScreenTest {
    @get:Rule
    val compose = createComposeRule(effectContext = object : MotionDurationScale {
        override val scaleFactor = 0f
    })

    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val host get() = compose.onNodeWithTag("cards_host")
    private val heading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
    private val live = SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion)
    private val updated = Instant.parse("2026-12-01T10:00:00Z")
    private val physical = CardUi(
        1, "Everyday Debit", "•••• 1042", CardType.Physical, CardStatus.Active, "Everyday", CurrencyCode.TRY, updated,
    )
    private val virtual = CardUi(
        2, "Travel Virtual Debit", "•••• 7306", CardType.Virtual, CardStatus.Frozen, "Travel", CurrencyCode.EUR, updated,
    )
    private val overview = CardsUiState(CardsContent.Ready, listOf(physical, virtual), physical.key)
    private var state by mutableStateOf(overview)
    private var window by mutableStateOf(393)
    private var available by mutableStateOf(393)
    private var scale by mutableStateOf(1f)
    private val events = mutableListOf<String>()

    private fun render(initial: CardsUiState = overview) {
        state = initial
        compose.setContent {
            TestViewport(available.dp, if (window >= 840) 760.dp else 852.dp, scale) {
                VaultroidTheme {
                    CardsScreen(
                        state, vaultroidWidth(window.dp),
                        onSelect = { state = state.copy(selectedKey = it) },
                        onDetails = { state = state.copy(details = true) },
                        onRequest = { events += "request" },
                        onConfirm = { events += "confirm" },
                        onCancel = { events += "cancel" },
                        onRetry = { events += "retry" },
                        onBack = { events += "back" },
                        modifier = Modifier.testTag("cards_host"),
                    )
                }
            }
        }
    }

    private fun show(snapshot: CardsUiState) = compose.runOnIdle { state = snapshot }

    private fun control(label: String) = compose.onNode(hasText(label) and hasClickAction()).performScrollTo()
        .assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)

    // This host renders synthetic UI models without a session, a protected window or a database.
    private fun evidence(name: String) {
        if (InstrumentationRegistry.getArguments().getString("cardsEvidence") != "true") return
        val image = host.captureToImage().asAndroidBitmap()
        instrumentation.targetContext.cacheDir.resolve("cards-synthetic-$name.png").outputStream().use {
            check(image.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    @Test
    fun accessibilityFocusCanReachMaskedSelectionAndConfirmationControls() {
        val automation = instrumentation.uiAutomation
        val manager = instrumentation.targetContext.getSystemService(AccessibilityManager::class.java)
        val previous = automation.serviceInfo.flags
        fun focus(label: String) {
            compose.onNodeWithText(label).performScrollTo().assertIsDisplayed()
            compose.waitForIdle()
            await("Visible accessibility target for $label") { visibleNodes { text?.toString() == label }.isNotEmpty() }
            val node = visibleNodes { text?.toString() == label }.single()
            assertTrue("Focus rejected for $label",
                node.isAccessibilityFocused || node.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS))
            await("Accessibility focus for $label") {
                visibleNodes { isAccessibilityFocused && text?.toString() == label }.isNotEmpty()
            }
        }
        try {
            automation.serviceInfo = automation.serviceInfo.apply {
                flags = previous or AccessibilityServiceInfo.FLAG_REQUEST_TOUCH_EXPLORATION_MODE
            }
            await("Touch exploration") { manager.isTouchExplorationEnabled }
            render()
            focus(physical.alias)
            focus("Physical debit")
            focus("Virtual debit")
            focus("Active")
            focus("Freeze card")
            show(overview.copy(action = CardAction.Confirming(CardStatus.Frozen, 1)))
            focus("Freeze Everyday Debit •••• 1042?")
            focus("Freeze Demo card")
            focus("Cancel")
        } finally {
            automation.serviceInfo = automation.serviceInfo.apply { flags = previous }
        }
    }

    @Test
    fun selectionDetailsAndConfirmationAreKeyboardAccessible() {
        render()
        compose.onNodeWithText("My Cards").assert(heading)
        compose.onNodeWithText("Demo").assertIsDisplayed()
        compose.onNodeWithText("Active").assert(live)
        control("Physical debit").assertIsSelected()
        evidence("compact")
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_TAB)
        control("Physical debit").assertIsFocused()
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_TAB)
        control("Virtual debit").assertIsFocused()
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_ENTER)
        control("Virtual debit").assertIsSelected()
        compose.onNodeWithText("Temporarily frozen").assert(live)
        control("Card details").performClick()
        compose.onNodeWithText("Card details").assert(heading)
        compose.onNode(hasText("Linked account") and hasText("Travel")).assertExists()
        compose.onNode(hasText("Currency") and hasText("EUR")).assertExists()
        control("Unfreeze card").performClick()
        val review = overview.copy(selectedKey = virtual.key, details = true, action = CardAction.Confirming(CardStatus.Active, 1))
        show(review)
        compose.onNodeWithText("Unfreeze Travel Virtual Debit •••• 7306?").assert(heading).assert(live)
        control("Cancel").performClick()
        show(review.copy(action = CardAction.Confirming(CardStatus.Active, 2)))
        control("Unfreeze Demo card").performSemanticsAction(SemanticsActions.RequestFocus).assertIsFocused()
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_ENTER)
        compose.runOnIdle { assertEquals(listOf("request", "cancel", "confirm"), events) }
        for (unmerged in listOf(false, true)) {
            compose.onNodeWithText(physical.alias, useUnmergedTree = unmerged).assertDoesNotExist()
            compose.onNodeWithText(virtual.alias, useUnmergedTree = unmerged).assertExists()
            val leaks = SemanticsMatcher("Only masked aliases may be exposed") {
                val config = it.config
                val values = config.getOrNull(SemanticsProperties.Text).orEmpty().map { item -> item.text } +
                    config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
                    config.getOrNull(SemanticsProperties.StateDescription).orEmpty()
                values.any { value -> value.contains("7306") && !value.contains(virtual.alias) }
            }
            assertTrue(compose.onAllNodes(leaks, unmerged).fetchSemanticsNodes().isEmpty())
        }
    }

    @Test
    fun unresolvedChangesPreventAnotherRequest() {
        render(overview.copy(action = CardAction.Confirming(CardStatus.Frozen, 1)))
        compose.onNodeWithText("Freeze Everyday Debit •••• 1042?").assert(heading)
        control("Freeze Demo card").performClick()
        for (action in listOf(CardAction.Submitting, CardAction.Reconciling, CardAction.Unresolved)) {
            show(overview.copy(action = action))
            compose.onNodeWithText("Active").assertDoesNotExist()
            compose.onNodeWithText("Temporarily frozen").assertDoesNotExist()
            compose.onNodeWithText("Freeze card").assertDoesNotExist()
            compose.onNodeWithTag("cards_confirm").assertDoesNotExist()
        }
        compose.onNodeWithText("Status unconfirmed").assert(live)
        control("Check status").performClick()
        show(overview.copy(action = CardAction.Failed))
        control("Freeze card").assertIsDisplayed()
        show(overview.copy(cards = listOf(physical.copy(canChangeStatus = false))))
        compose.onNodeWithText("Freeze card").assertDoesNotExist()
        compose.runOnIdle { assertEquals(listOf("confirm", "retry"), events) }
    }

    @Test
    fun loadingEmptyMissingAndFailureDoNotLeakCardContent() {
        render(CardsUiState())
        compose.onNodeWithText("Loading cards…").assert(live)
        val before = host.captureToImage().asAndroidBitmap()
        compose.mainClock.advanceTimeBy(650)
        assertTrue(before.sameAs(host.captureToImage().asAndroidBitmap()))
        evidence("loading")
        show(CardsUiState(CardsContent.Empty))
        compose.onNodeWithText("No cards").assertIsDisplayed()
        evidence("empty")
        show(overview.copy(content = CardsContent.Missing, details = true))
        compose.onNodeWithText("Card unavailable").assertIsDisplayed()
        compose.onNodeWithText(physical.alias).assertDoesNotExist()
        show(overview.copy(content = CardsContent.Unavailable))
        compose.onNodeWithText("Cards unavailable").assertIsDisplayed()
        compose.onNodeWithText("Retry").assertDoesNotExist()
        show(CardsUiState(CardsContent.Error))
        compose.onNodeWithText("Couldn’t load cards").assertIsDisplayed()
        evidence("error")
        control("Retry").performClick()
        compose.runOnIdle { assertEquals(listOf("retry"), events) }
        show(overview.copy(content = CardsContent.Invalidated))
        host.assertDoesNotExist()
    }

    @Test
    fun availableWidthAndFontScaleDriveReflow() {
        render(overview.copy(selectedKey = virtual.key))
        fun resize(screen: Int, content: Int, font: Float) = compose.runOnIdle {
            window = screen
            available = content
            scale = font
        }
        val details = compose.onNodeWithTag("cards_details")
        resize(840, 720, 1f)
        details.assertDoesNotExist()
        resize(840, 752, 1.3f)
        details.assertIsDisplayed()
        resize(840, 752, 2f)
        details.assertDoesNotExist()
        resize(1200, 1112, 1f)
        details.assertIsDisplayed()
        compose.onNodeWithTag("cards_overview").assertIsDisplayed()
        evidence("expanded")
        resize(320, 320, 2f)
        details.assertDoesNotExist()
        evidence("large-font")
        control("Virtual debit").assertIsSelected()
        control("Card details").performClick()
        val longLabel = "A long fictional account label for a narrow window"
        show(overview.copy(cards = listOf(virtual.copy(accountLabel = longLabel)), selectedKey = virtual.key, details = true))
        for (text in listOf(virtual.alias, virtual.label, "Temporarily frozen", longLabel)) {
            val layouts = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText(text, useUnmergedTree = true).performScrollTo().assertIsDisplayed()
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            val result = layouts.single()
            assertFalse(
                "Overflow in synthetic field $text: ${result.size}, " +
                    "paragraph ${result.multiParagraph.width} x ${result.multiParagraph.height}, " +
                    "lines ${result.lineCount}, constraints ${result.layoutInput.constraints}",
                result.hasVisualOverflow,
            )
        }
        control("Unfreeze card").assertIsDisplayed()
    }
}
