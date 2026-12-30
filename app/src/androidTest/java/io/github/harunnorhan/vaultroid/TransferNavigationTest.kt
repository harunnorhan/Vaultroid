package io.github.harunnorhan.vaultroid

import androidx.compose.runtime.SideEffect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.test.espresso.Espresso.pressBack
import io.github.harunnorhan.vaultroid.banking.AmountVisibilityViewModel
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidTheme
import io.github.harunnorhan.vaultroid.core.domain.banking.Account
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountId
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountRepository
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingPreview
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Failure
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Success
import io.github.harunnorhan.vaultroid.core.domain.banking.ConfirmationMode
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode.TRY
import io.github.harunnorhan.vaultroid.core.domain.banking.Money
import io.github.harunnorhan.vaultroid.core.domain.banking.Transaction
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionHistoryCursor
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionHistoryQuery
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionId
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionRepository
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferCommand
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferDecision
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferOperation
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferOperationId
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferRepository
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferStatus
import io.github.harunnorhan.vaultroid.core.financialui.FinancialGrant
import io.github.harunnorhan.vaultroid.feature.home.HomeViewModel
import io.github.harunnorhan.vaultroid.feature.transfer.TransferViewModel
import io.github.harunnorhan.vaultroid.navigation.ProtectedShell
import io.github.harunnorhan.vaultroid.navigation.TransferFromAccount
import io.github.harunnorhan.vaultroid.navigation.TransferReceipt
import io.github.harunnorhan.vaultroid.navigation.TransferRecovery
import io.github.harunnorhan.vaultroid.navigation.TransferResult
import io.github.harunnorhan.vaultroid.navigation.TransferReview
import java.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.flowOf
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Protected host with a synthetic repository. The gate separates admission from outcome delivery. */
class TransferNavigationTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var nav: NavHostController
    private val revoked = CompletableDeferred<Unit>()
    private val grant = object : FinancialGrant {
        override fun isActive() = !revoked.isCompleted
        override suspend fun isCurrent() = isActive()
        override suspend fun awaitInvalidation() = revoked.await()
        override fun owns(account: Account) = account.ownerId == "navigation-owner"
    }
    private val first = Account(
        AccountId("a/b", "shared"), "navigation-owner", "Daily", TRY,
        Money(12_345, TRY), Money(12_300, TRY), Instant.EPOCH,
    )
    private val second = first.copy(id = AccountId("other", "shared"), label = "Holiday", availableBalance = null)
    private val members = listOf(first, second)
    private val prepared = TransferOperation(
        TransferCommand(TransferOperationId.random(), first.id, second.id, Money(900, TRY)),
        Instant.EPOCH, TransferStatus.Prepared,
    )
    private val confirmations = mutableListOf<Pair<TransferCommand, ConfirmationMode>>()
    private val lookups = mutableListOf<TransferOperationId>()
    private val delivery = CompletableDeferred<BankingResult<TransferDecision>>()
    private var missing = false
    private val banking = object : AccountRepository, TransactionRepository, TransferRepository {
        override fun observeAccounts() = flowOf(Success(members))
        override suspend fun getAccount(id: AccountId): Nothing = error("Unexpected single-account read")
        override fun observePreview(accountId: AccountId?, limit: Int) = flowOf(Success(BankingPreview(
            members, members.associate { it.id to Success(emptyList<Transaction>()) },
        )))
        override fun observeTransactions(accountId: AccountId, limit: Int): Nothing = error("Unscoped preview")
        override suspend fun getTransaction(id: TransactionId): Nothing = error("Unexpected transaction")
        override fun observeHistoryChanges(): Nothing = error("Unexpected history")
        override suspend fun getHistoryPage(
            query: TransactionHistoryQuery,
            after: TransactionHistoryCursor?,
            pageSize: Int,
        ): Nothing = error("Unexpected history")

        override suspend fun confirm(command: TransferCommand, mode: ConfirmationMode): BankingResult<TransferDecision> {
            confirmations.add(command to mode)
            return delivery.await()
        }
        override suspend fun operation(id: TransferOperationId): BankingResult<TransferOperation> {
            lookups.add(id)
            return if (!missing && id == prepared.command.operationId) Success(prepared) else Failure.NotFound
        }
        override suspend fun operations(after: TransferOperationId?, limit: Int) = Success(listOf(prepared))
    }
    private val factory = viewModelFactory {
        initializer { HomeViewModel(banking, grant) }
        initializer { TransferViewModel(banking, banking, grant) }
        initializer { AmountVisibilityViewModel(grant) }
    }

    @After
    fun revoke() = compose.runOnUiThread { revoked.complete(Unit); Unit }

    private fun render() = StateRestorationTester(compose).also { restoration ->
        restoration.setContent {
            val controller = rememberNavController()
            SideEffect { nav = controller }
            TestViewport(393.dp, 840.dp, 1f) {
                VaultroidTheme {
                    ProtectedShell(controller, onInteraction = grant::isActive, onLogout = {}, banking = factory)
                }
            }
        }
    }

    private fun click(text: String) =
        compose.onNode(hasText(text) and hasClickAction()).performScrollTo().performClick()

    private fun clickTag(tag: String) = compose.onNodeWithTag(tag).performScrollTo().performClick()

    private fun confirmation() = checkNotNull(
        compose.onNodeWithTag("transfer_confirm").performScrollTo()
            .fetchSemanticsNode().config[SemanticsActions.OnClick].action,
    )

    private fun review() {
        click("Transfer")
        clickTag("transfer_source")
        clickTag("transfer_destination")
        click("1")
        clickTag("transfer_review")
        compose.onNodeWithText("Transfer review").assertExists()
        compose.runOnIdle { assertTrue(confirmations.isEmpty()) }
    }

    @Test
    fun editAndHideInvalidateReviewAndBackWarnsBeforeLeavingAnAdmittedTransfer() {
        render()
        review()
        val beforeEdit = confirmation()
        pressBack()
        click("2")
        clickTag("transfer_review")
        val beforeHide = confirmation()
        compose.onNodeWithTag("transfer_visibility").performClick()
        compose.onNodeWithTag("transfer_confirm").assertDoesNotExist()
        compose.runOnIdle { beforeHide() }
        compose.onNodeWithTag("transfer_visibility").performClick()
        val confirm = confirmation()
        compose.runOnIdle {
            beforeEdit()
            beforeHide()
            assertTrue(confirmations.isEmpty())
            confirm()
            confirm()
        }
        compose.onNodeWithText("Checking the outcome in your Demo ledger.").assertExists()
        pressBack()
        compose.onNodeWithText("Leave this transfer?").assertIsDisplayed()
        compose.onNodeWithText("Stay").performClick()
        compose.onNodeWithText("Checking the outcome in your Demo ledger.").assertExists()
        pressBack()
        compose.onNodeWithText("The transfer may still complete. Check Transfer activity before submitting again.")
            .assertExists()
        compose.onNodeWithText("Leave").performClick()
        compose.onNodeWithTag("home_scroll").assertIsDisplayed()
        compose.runOnIdle {
            confirm()
            val (command, mode) = confirmations.single()
            assertEquals(ConfirmationMode.New, mode)
            assertEquals(Money(1_200, TRY), command.amount)
            assertEquals(first.id, command.source)
            assertEquals(second.id, command.destination)
        }
    }

    @Test
    fun restoredRecoveryReloadsPreparedReviewAndRequiresExplicitResume() {
        val restoration = render()
        click("Transfer")
        clickTag("transfer_activity")
        clickTag("transfer_operation")
        compose.onNodeWithText("Review prepared transfer").assertExists()
        compose.runOnIdle { assertEquals(listOf(prepared.command.operationId), lookups) }
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("Review prepared transfer").assertExists()
        compose.runOnIdle { assertTrue(confirmations.isEmpty()) }
        val resume = confirmation()
        compose.runOnIdle {
            resume()
            resume()
            delivery.complete(Failure.Unavailable)
        }
        compose.onNodeWithText("Outcome unknown").assertExists()
        compose.runOnIdle { missing = true }
        click("Check status")
        compose.onNodeWithText("Outcome unknown").assertExists()
        compose.onNodeWithTag("transfer_confirm").assertDoesNotExist()
        compose.runOnIdle {
            resume()
            assertEquals(listOf(prepared.command to ConfirmationMode.ResumePrepared), confirmations)
            assertTrue(lookups.size >= 2 && lookups.all { it == prepared.command.operationId })
        }
        pressBack()
        compose.onNodeWithTag("home_scroll").assertIsDisplayed()
    }

    @Test
    fun restoredReviewWithoutCommandAndInvalidRoutesFailClosedWithoutLookupOrExecution() {
        val restoration = render()
        compose.runOnIdle { nav.navigate(TransferReview) }
        restoration.emulateSavedInstanceStateRestore()
        fun assertBlocked() {
            compose.onNodeWithText("Unable to verify transfer").assertExists()
            compose.onNodeWithTag("transfer_confirm").assertDoesNotExist()
            pressBack()
            compose.onNodeWithTag("home_scroll").assertIsDisplayed()
        }
        assertBlocked()
        // An account identifier without the originating Account Details entry grants no preselection.
        compose.runOnIdle { nav.navigate(TransferFromAccount(first.id)) }
        assertBlocked()
        compose.runOnIdle { nav.navigate(TransferResult("bad")) }
        assertBlocked()
        compose.runOnIdle { nav.navigate(TransferRecovery("bad")) }
        assertBlocked()
        compose.runOnIdle { nav.navigate(TransferReceipt("bad")) }
        assertBlocked()
        compose.runOnIdle {
            assertTrue(lookups.isEmpty())
            assertTrue(confirmations.isEmpty())
        }
    }
}
