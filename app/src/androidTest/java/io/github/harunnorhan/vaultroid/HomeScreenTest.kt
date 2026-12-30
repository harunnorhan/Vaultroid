package io.github.harunnorhan.vaultroid

import android.graphics.Bitmap
import android.view.KeyEvent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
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
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.harunnorhan.vaultroid.core.designsystem.layout.vaultroidWidth
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidTheme
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode
import io.github.harunnorhan.vaultroid.core.domain.banking.Money
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionCategory
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionDirection
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionStatus
import io.github.harunnorhan.vaultroid.core.financialui.AccountRow
import io.github.harunnorhan.vaultroid.core.financialui.BalanceTotal
import io.github.harunnorhan.vaultroid.feature.home.HomeScreen
import io.github.harunnorhan.vaultroid.feature.home.HomeUiState
import io.github.harunnorhan.vaultroid.feature.home.SectionState
import io.github.harunnorhan.vaultroid.core.financialui.TransactionRow
import io.github.harunnorhan.vaultroid.core.financialui.formatMoney
import io.github.harunnorhan.vaultroid.navigation.ProtectedShell
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class HomeScreenTest {
    @get:Rule
    val compose = createComposeRule(effectContext = object : MotionDurationScale {
        override val scaleFactor = 0f
    })

    private val account = AccountRow(1, "Daily", Money(234_567, CurrencyCode.TRY), Money(225_000, CurrencyCode.TRY))
    private val transaction = TransactionRow(
        2, Money(-9_567, CurrencyCode.TRY), TransactionCategory.Purchase, TransactionStatus.Booked,
        "Corner Market", Instant.parse("2026-11-21T08:30:00Z"), TransactionDirection.Outgoing,
    )
    private val content = HomeUiState(
        accounts = listOf(account),
        totals = listOf(BalanceTotal(CurrencyCode.TRY, account.booked)),
        transactions = listOf(transaction),
        accountState = SectionState.Ready,
        historyState = SectionState.Ready,
    )
    private val state = mutableStateOf(content)
    private val scroll get() = compose.onNodeWithTag("home_scroll")
    private val toggle get() = compose.onNodeWithTag("home_visibility")
    private val locale get() = InstrumentationRegistry.getInstrumentation().targetContext.resources.configuration.locales[0]

    private fun render(onRetry: () -> Unit = {}) {
        compose.setContent {
            VaultroidTheme {
                ProtectedShell(rememberNavController(), onInteraction = { true }, onLogout = {}, homeContent = { _, width ->
                    HomeScreen(state.value, width, onToggleAmounts = {
                        state.value = state.value.copy(amountsVisible = !state.value.amountsVisible)
                    }, onRetry = onRetry)
                })
            }
        }
    }

    private fun show(snapshot: HomeUiState) = compose.runOnIdle { state.value = snapshot }

    @Test
    fun loadingEmptyAndFailureStatesStayDistinctAndRetryable() {
        state.value = HomeUiState()
        var retries = 0
        render { retries++ }
        compose.onNode(hasContentDescription("Loading accounts")).assertExists()
        toggle.assertDoesNotExist()
        val start = compose.onRoot().captureToImage().asAndroidBitmap()
        compose.mainClock.advanceTimeBy(550)
        assertTrue("Reduced motion must keep skeletons static", start.sameAs(compose.onRoot().captureToImage().asAndroidBitmap()))
        show(HomeUiState(accountState = SectionState.Ready, historyState = SectionState.Ready))
        compose.onNodeWithText("No accounts yet").assertExists()
        show(HomeUiState(accountState = SectionState.Unavailable))
        compose.onNodeWithText("Accounts unavailable").assertExists()
        compose.onNodeWithText("Retry").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(1, retries)
        show(content.copy(transactions = emptyList()))
        scroll.performScrollToNode(hasText("No transactions yet"))
        compose.onNodeWithText("No transactions yet").assertIsDisplayed()
        show(content.copy(historyState = SectionState.Unavailable))
        scroll.performScrollToNode(hasText("Some transactions are unavailable."))
        compose.onNodeWithText("Some transactions are unavailable.").assertIsDisplayed()
        scroll.performScrollToNode(hasText("Corner Market"))
        compose.onNodeWithText("Corner Market").assertIsDisplayed()
        show(content.copy(historyState = SectionState.Unavailable, transactions = emptyList()))
        scroll.performScrollToNode(hasText("Transactions unavailable"))
        compose.onNodeWithText("Transactions unavailable").assertIsDisplayed()
        compose.onNodeWithText("No transactions yet").assertDoesNotExist()
    }

    @Test
    fun hiddenAmountsAreAbsentFromBothSemanticsTreesIncludingScrolledRows() {
        render()
        compose.onNodeWithTag("home_welcome").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        compose.onNodeWithTag("home_demo").assertIsDisplayed()
        toggle.assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
            .assert(hasContentDescription("Hide amounts")).performClick()
        toggle.assert(hasContentDescription("Show amounts"))
        val amounts = listOf(account.booked, requireNotNull(account.available), transaction.amount).map { formatMoney(it, locale) }
        for (tag in listOf("home_visibility", "home_account_row", "home_transaction_row")) {
            scroll.performScrollToNode(hasTestTag(tag))
            compose.onNodeWithTag(tag).assertIsDisplayed()
            for (unmerged in listOf(false, true)) {
                for (value in amounts) {
                    val leaked = hasText(value, substring = true) or hasContentDescription(value, substring = true) or
                        SemanticsMatcher("unmasked state description") {
                            it.config.getOrNull(SemanticsProperties.StateDescription)?.contains(value) == true
                        }
                    assertTrue("Hidden value in semantics", compose.onAllNodes(leaked, unmerged).fetchSemanticsNodes().isEmpty())
                }
            }
        }
        scroll.performScrollToNode(hasTestTag("home_visibility"))
        toggle.performClick()
        assertTrue(compose.onAllNodes(hasText(formatMoney(account.booked, locale), substring = true),
            useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun onlyTransferIsEnabledAndNonBookedStatusesAreTextual() {
        state.value = content.copy(transactions = listOf(
            transaction.copy(status = TransactionStatus.Pending, bookedAt = null),
            transaction.copy(key = 3, status = TransactionStatus.Unknown, merchant = null),
        ))
        render()
        val transfer = hasText("Transfer") and hasAnyAncestor(hasTestTag("home_scroll"))
        scroll.performScrollToNode(transfer)
        compose.onNode(transfer).assert(hasClickAction()).assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
        for (label in listOf("Payment", "QR", "More")) {
            val tile = hasText(label) and hasAnyAncestor(hasTestTag("home_scroll"))
            scroll.performScrollToNode(tile)
            compose.onNode(tile).assertIsNotEnabled().assert(!hasClickAction())
        }
        for (label in listOf("Pending", "Unknown status")) {
            val status = hasText(label, substring = true)
            scroll.performScrollToNode(status)
            compose.onNode(status).assertIsDisplayed()
        }
    }

    @Test
    fun keyboardReachesAndActivatesVisibility() {
        compose.setContent {
            VaultroidTheme {
                HomeScreen(state.value, vaultroidWidth(393.dp), onToggleAmounts = {
                    state.value = state.value.copy(amountsVisible = false)
                }, onRetry = {})
            }
        }
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        compose.waitForIdle()
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_TAB)
        toggle.assertIsFocused()
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_ENTER)
        toggle.assert(hasContentDescription("Show amounts"))
    }

    @Test
    fun stateVariantsKeepTheDashboardAndNavigationVisible() {
        val scale = mutableStateOf(1f)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale.value)) {
                VaultroidTheme {
                    ProtectedShell(rememberNavController(), onInteraction = { true }, onLogout = {},
                        homeContent = { _, width -> HomeScreen(state.value, width, {}, {}) })
                }
            }
        }
        fun verify(name: String, snapshot: HomeUiState, fontScale: Float = 1f, detail: String? = null) {
            compose.runOnIdle {
                state.value = snapshot
                scale.value = fontScale
            }
            compose.onNodeWithTag("home_welcome").assertIsDisplayed()
            compose.onNode(hasText("Home") and hasClickAction()).assertIsDisplayed()
            if (detail != null) {
                scroll.performScrollToNode(hasText(detail))
                compose.onNodeWithText(detail).assertIsDisplayed()
            }
            if (collectHomeEvidence) compose.onRoot().captureToImage().asAndroidBitmap().saveHomeEvidence("host-$name")
            if (detail != null) scroll.performScrollToIndex(0)
        }
        verify("loading", HomeUiState())
        verify("empty-accounts", HomeUiState(accountState = SectionState.Ready, historyState = SectionState.Ready))
        verify("error", HomeUiState(accountState = SectionState.Unavailable))
        verify("empty-history", content.copy(transactions = emptyList()), detail = "No transactions yet")
        verify("partial", content.copy(historyState = SectionState.Unavailable), detail = "Some transactions are unavailable.")
        verify("content", content)
        verify("hidden", content.copy(amountsVisible = false))
        verify("font-1.3", content, 1.3f)
        verify("font-2", content, 2f)
    }

    @Test
    fun resizingReflowsSectionsAndKeepsLongAmountsReadable() {
        val width = mutableStateOf(960.dp)
        val scale = mutableStateOf(1f)
        val amount = Money(Long.MIN_VALUE, CurrencyCode.KWD)
        compose.setContent {
            TestViewport(width.value, 1200.dp, scale.value) {
                VaultroidTheme {
                    HomeScreen(state.value, vaultroidWidth(width.value), onToggleAmounts = {}, onRetry = {})
                }
            }
        }
        val accounts = compose.onNodeWithTag("home_accounts").fetchSemanticsNode().boundsInRoot
        val history = compose.onNodeWithTag("home_transactions").fetchSemanticsNode().boundsInRoot
        assertTrue(accounts.right <= history.left)
        show(content.copy(totals = listOf(BalanceTotal(amount.currency, amount))))
        for ((size, font) in listOf(393 to 1f, 600 to 1.3f, 320 to 2f, 1200 to 1.3f)) {
            compose.runOnIdle {
                width.value = size.dp
                scale.value = font
            }
            val results = mutableListOf<TextLayoutResult>()
            compose.onNode(hasText(formatMoney(amount, locale), substring = true), useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
            val layout = results.single()
            assertFalse(
                "Monetary overflow at $size dp, bounds ${layout.size}, paragraph " +
                    "${layout.multiParagraph.width} x ${layout.multiParagraph.height}, lines ${layout.lineCount}",
                layout.hasVisualOverflow,
            )
        }
    }
}

// Optional exports are isolated in the instrumented application's private cache.
internal val collectHomeEvidence get() = InstrumentationRegistry.getArguments().getString("homeEvidence") == "true"

internal fun Bitmap.saveHomeEvidence(name: String) {
    val cache = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
    cache.resolve("home-$name.png").outputStream().use { check(compress(Bitmap.CompressFormat.PNG, 100, it)) }
}
