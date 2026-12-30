package io.github.harunnorhan.vaultroid

import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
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
import io.github.harunnorhan.vaultroid.core.domain.banking.ConfirmationMode
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode.EUR
import io.github.harunnorhan.vaultroid.core.domain.banking.Money
import io.github.harunnorhan.vaultroid.core.domain.banking.Transaction
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionHistoryCursor
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionHistoryQuery
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionId
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionRepository
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferCommand
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferOperation
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferOperationId
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferRepository
import io.github.harunnorhan.vaultroid.core.financialui.FinancialGrant
import io.github.harunnorhan.vaultroid.feature.accounts.AccountsViewModel
import io.github.harunnorhan.vaultroid.feature.home.HomeViewModel
import io.github.harunnorhan.vaultroid.feature.transfer.TransferViewModel
import io.github.harunnorhan.vaultroid.navigation.AccountDetails
import io.github.harunnorhan.vaultroid.navigation.ProtectedShell
import java.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AccountsNavigationTest {
    @get:Rule val compose = createComposeRule()
    private val width = mutableStateOf(393.dp)
    private lateinit var nav: NavHostController
    private val revoked = CompletableDeferred<Unit>()
    private var watchers = 0
    private val grant = object : FinancialGrant {
        override fun isActive() = !revoked.isCompleted
        override suspend fun isCurrent() = isActive()
        override suspend fun awaitInvalidation() {
            watchers++
            try {
                revoked.await()
            } finally {
                watchers--
            }
        }
        override fun owns(account: Account) = account.ownerId == "owner"
    }
    private val first = Account(
        AccountId("a/b", "null"), "owner", "Daily", EUR, Money(1357, EUR), null, Instant.EPOCH,
    )
    private val second = first.copy(id = AccountId("b\uD800", "null"), label = "Holiday")
    private var lists = 0
    private val histories = mutableListOf<AccountId>()
    private val repository = object : AccountRepository, TransactionRepository {
        override fun observeAccounts() = flow {
            lists++
            try {
                emit(BankingResult.Success(listOf(first, second)))
                awaitCancellation()
            } finally {
                lists--
            }
        }

        override fun observeTransactions(accountId: AccountId, limit: Int): Nothing = error("Independent history")
        override fun observePreview(accountId: AccountId?, limit: Int): Flow<BankingResult<BankingPreview>> = flow {
            check(limit == 5)
            val accounts = listOf(first, second)
            val ids = accounts.map { it.id }.filter { accountId == null || it == accountId }
            lists++
            histories.addAll(ids)
            try {
                emit(BankingResult.Success(BankingPreview(accounts, ids.associateWith {
                    BankingResult.Success(emptyList<Transaction>())
                })))
                awaitCancellation()
            } finally {
                lists--
                ids.forEach(histories::remove)
            }
        }

        override suspend fun getAccount(id: AccountId): Nothing = error("Redundant lookup")
        override suspend fun getTransaction(id: TransactionId): Nothing = error("Unexpected lookup")
        override fun observeHistoryChanges(): Nothing = error("Unexpected history observation")
        override suspend fun getHistoryPage(
            query: TransactionHistoryQuery,
            after: TransactionHistoryCursor?,
            pageSize: Int,
        ): Nothing = error("Unexpected history page")
    }

    private val transfers = object : TransferRepository {
        override suspend fun confirm(command: TransferCommand, mode: ConfirmationMode): Nothing =
            error("Navigation cannot authorize a transfer")
        override suspend fun operation(id: TransferOperationId): Nothing = error("No operation was selected")
        override suspend fun operations(after: TransferOperationId?, limit: Int) =
            BankingResult.Success(emptyList<TransferOperation>())
    }

    private val factory = viewModelFactory {
        initializer { TransferViewModel(repository, transfers, grant) }
        initializer { HomeViewModel(repository, grant) }
        initializer { AccountsViewModel(repository, repository, grant) }
        initializer { AmountVisibilityViewModel(grant) }
    }

    @After
    fun revoke() = compose.runOnUiThread { revoked.complete(Unit); Unit }

    private fun render() = StateRestorationTester(compose).also { restoration ->
        restoration.setContent {
            val controller = rememberNavController()
            SideEffect { nav = controller }
            TestViewport(width.value, 960.dp, 1f) {
                VaultroidTheme {
                    ProtectedShell(controller, onInteraction = grant::isActive, onLogout = {}, banking = factory)
                }
            }
        }
    }

    private fun assertObservers(vararg expected: AccountId) = compose.runOnIdle {
        assertEquals(1, lists)
        assertEquals(expected.toList(), histories)
    }

    private fun click(label: String) = compose.onNode(hasText(label) and hasClickAction()).performScrollTo().performClick()

    @Test
    fun directEntryRejectsDuplicateCallbacksAndRestoresOnlyAnAuthorizedSelection() {
        val restoration = render()
        assertObservers(first.id, second.id)
        compose.onNodeWithTag("home_visibility").performClick()
        val card = compose.onNode(hasText("Holiday") and hasClickAction()).performScrollTo()
        val old = checkNotNull(card.fetchSemanticsNode().config[SemanticsActions.OnClick].action)
        compose.runOnIdle {
            old()
            old()
        }
        assertObservers(second.id)
        compose.onNodeWithContentDescription("Show amounts").assertIsDisplayed()
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithContentDescription("Show amounts").assertIsDisplayed()
        compose.onNodeWithText("Holiday").assertIsDisplayed()
        assertObservers(second.id)
        pressBack()
        compose.onNodeWithTag("home_scroll").assertIsDisplayed()
        assertObservers(first.id, second.id)
        compose.runOnIdle { old() }
        compose.onNodeWithTag("home_scroll").assertIsDisplayed()
    }

    @Test
    fun resizeAndSwitchKeepOneSelectedHistoryAndBackClearsTheSelection() {
        render()
        click("View all")
        assertObservers()
        click("Daily")
        assertObservers(first.id)
        compose.runOnIdle { width.value = 1200.dp }
        compose.onNodeWithTag("account_list").assertIsDisplayed()
        compose.onNodeWithTag("account_details").assertIsDisplayed()
        click("Holiday")
        assertObservers(second.id)
        compose.onNode(hasText("Holiday") and hasClickAction()).assertIsSelected()
        compose.runOnIdle { width.value = 320.dp }
        compose.onNodeWithTag("account_list").assertDoesNotExist()
        compose.onNodeWithText("Holiday").assertIsDisplayed()
        pressBack()
        assertObservers()
        compose.runOnIdle { width.value = 1200.dp }
        compose.onNodeWithText("Select an account").assertIsDisplayed()
        click("Daily")
        click("Home")
        compose.onNodeWithTag("home_scroll").assertIsDisplayed()
        click("View all")
        click("Holiday")
        click("Profile")
        compose.runOnIdle {
            assertEquals(0, lists)
            assertTrue(histories.isEmpty())
        }
        click("Home")
        compose.onNodeWithTag("home_scroll").assertIsDisplayed()
        assertObservers(first.id, second.id)
    }

    @Test
    fun transferCoversBothGraphsButKeepsTheirOriginalGrantWatchersUntilRevocation() {
        render()
        assertObservers(first.id, second.id)
        compose.onNodeWithTag("home_visibility").performClick()
        click("Transfer")
        compose.onNodeWithContentDescription("Show amounts").assertIsDisplayed()
        compose.onNodeWithTag("transfer_scroll").assertIsDisplayed()
        assertObservers() // The draft alone observes membership.
        compose.runOnIdle { assertEquals(3, watchers) } // Home, visibility and Transfer.
        click("Transfer activity")
        compose.onNodeWithText("No transfer activity yet").assertExists()
        compose.runOnIdle {
            assertEquals(0, lists)
            assertTrue(histories.isEmpty())
            assertEquals(3, watchers)
        }
        pressBack()
        assertObservers()
        pressBack()
        assertObservers(first.id, second.id)

        click("Holiday")
        assertObservers(second.id)
        compose.onNodeWithTag("account_details").performScrollToNode(hasText("Send"))
        click("Send")
        assertObservers()
        compose.onNodeWithContentDescription("Show amounts").assertIsDisplayed()
        // The route must preserve this account's opaque identity and unknown availability.
        compose.onNodeWithText("Holiday").assertExists()
        compose.onNodeWithText("This account has no known available balance. Choose another source.").assertExists()
        compose.runOnIdle { assertEquals(4, watchers) } // Accounts is covered too.
        pressBack()
        assertObservers(second.id)
        compose.onNodeWithTag("account_details").performScrollToNode(hasText("Send"))
        click("Send")
        compose.runOnIdle { revoked.complete(Unit) }
        compose.runOnIdle {
            assertEquals(0, lists)
            assertTrue(histories.isEmpty())
            assertEquals(0, watchers)
        }
        compose.onNodeWithTag("transfer_scroll").assertDoesNotExist()
        compose.onNodeWithText("Holiday").assertDoesNotExist()
    }

    @Test
    fun malformedAndForeignRoutesCannotStartHistoryOrRenderAccountDetails() {
        render()
        for (route in listOf(AccountDetails("bad", "_QQ"), AccountDetails(AccountId("foreign", "null")))) {
            compose.runOnIdle { nav.navigate(route) }
            compose.onNodeWithText("Account unavailable").assertIsDisplayed()
            compose.onNodeWithText("Daily").assertDoesNotExist()
            assertObservers()
            pressBack()
        }
    }
}
