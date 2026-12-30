package io.github.harunnorhan.vaultroid

import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Failure
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Success
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode.EUR
import io.github.harunnorhan.vaultroid.core.domain.banking.Money
import io.github.harunnorhan.vaultroid.core.domain.banking.Transaction
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionCategory
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionHistoryCursor
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionHistoryPage
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionHistoryQuery
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionId
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionRepository
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionStatus
import io.github.harunnorhan.vaultroid.core.financialui.FinancialGrant
import io.github.harunnorhan.vaultroid.feature.accounts.AccountsViewModel
import io.github.harunnorhan.vaultroid.feature.home.HomeViewModel
import io.github.harunnorhan.vaultroid.feature.transactions.TransactionsViewModel
import io.github.harunnorhan.vaultroid.navigation.AccountTransactionHistory
import io.github.harunnorhan.vaultroid.navigation.ProtectedShell
import io.github.harunnorhan.vaultroid.navigation.TransactionDetails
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

class TransactionsNavigationTest {
    @get:Rule val compose = createComposeRule()
    private val width = mutableStateOf(393.dp)
    private lateinit var nav: NavHostController
    private val ended = CompletableDeferred<Unit>()
    private val grant = object : FinancialGrant {
        override fun isActive() = !ended.isCompleted
        override suspend fun isCurrent() = isActive()
        override suspend fun awaitInvalidation() = ended.await()
        override fun owns(account: Account) = account.ownerId == "owner"
    }
    private val daily = Account(AccountId("a/b", "null"), "owner", "Daily", EUR, Money(375, EUR), null, Instant.EPOCH)
    private val travel = daily.copy(id = AccountId("b\uD800", "null"), label = "Travel")
    private var accounts = listOf(daily, travel)
    private val first = Transaction(
        TransactionId(daily.id, "1?\u0000"), Money(-123, EUR), TransactionCategory.Purchase,
        TransactionStatus.Booked, "Cafe", null, Instant.EPOCH,
    )
    private val second = first.copy(id = TransactionId(travel.id, first.id.value), merchant = "Ferry")
    private val observers = mutableListOf<String>()
    private val queries = mutableListOf<AccountId?>()
    private val lookups = mutableListOf<TransactionId>()

    private fun <T> watch(label: String, value: T) = flow<BankingResult<T>> {
        observers.add(label)
        try {
            emit(Success(value))
            awaitCancellation()
        } finally {
            observers.remove(label)
        }
    }

    private val repository = object : AccountRepository, TransactionRepository {
        override fun observeAccounts() = watch("accounts", accounts)
        override fun observeTransactions(accountId: AccountId, limit: Int): Nothing = error("Independent history")
        override fun observePreview(accountId: AccountId?, limit: Int): Flow<BankingResult<BankingPreview>> {
            check(limit == 5)
            val scope = accounts.filter { accountId == null || it.id == accountId }
            val windows = scope.associate { account ->
                account.id to Success(listOf(first, second).filter { it.id.accountId == account.id })
            }
            return watch(if (accountId == null) "home" else scope.single().label, BankingPreview(accounts, windows))
        }

        override fun observeHistoryChanges() = watch("history", Unit)
        override suspend fun getHistoryPage(
            query: TransactionHistoryQuery,
            after: TransactionHistoryCursor?,
            pageSize: Int,
        ): BankingResult<TransactionHistoryPage> {
            val id = query.effectiveAccountId
            queries.add(id)
            val members = accounts.filter { id == null || it.id == id }
            if (id != null && members.isEmpty()) return Failure.NotFound
            val rows = listOf(first, second).filter { row -> members.any { it.id == row.id.accountId } }
            return Success(TransactionHistoryPage(rows, null, members))
        }

        override suspend fun getAccount(id: AccountId): BankingResult<Account> =
            accounts.singleOrNull { it.id == id }?.let { Success(it) } ?: Failure.NotFound

        override suspend fun getTransaction(id: TransactionId): BankingResult<Transaction> {
            lookups.add(id)
            return listOf(first, second).singleOrNull { it.id == id }?.let { Success(it) } ?: Failure.NotFound
        }
    }

    private val factory = viewModelFactory {
        initializer { HomeViewModel(repository, grant) }
        initializer { AccountsViewModel(repository, repository, grant) }
        initializer { TransactionsViewModel(repository, repository, grant) }
        initializer { AmountVisibilityViewModel(grant) }
    }

    @After
    fun revoke() = compose.runOnUiThread { ended.complete(Unit); Unit }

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

    private fun assertObservers(vararg expected: String) = compose.runOnIdle {
        assertEquals(expected.sorted(), observers.sorted())
    }

    private fun click(label: String) = compose.onNode(hasText(label) and hasClickAction()).performClick()

    private fun inList(list: String, tag: String, text: String? = null) = run {
        val target = if (text == null) hasTestTag(tag) else hasTestTag(tag) and hasText(text)
        compose.onNodeWithTag(list).performScrollToNode(target)
        compose.onNode(target)
    }

    private fun historyRow(label: String) = inList("transaction_history", "history_transaction", label)

    @Test
    fun directPreviewDetailsReturnToTheirSourceAndShareVisibility() {
        render()
        assertObservers("home")
        compose.onNodeWithTag("home_visibility").performClick()
        val row = inList("home_scroll", "home_transaction_row", "Ferry")
        val old = checkNotNull(row.fetchSemanticsNode().config[SemanticsActions.OnClick].action)
        compose.runOnIdle { old(); old() }
        assertObservers("history")
        compose.onNodeWithTag("transaction_details").assertIsDisplayed()
        compose.onNodeWithContentDescription("Show amounts").assertIsDisplayed()
        pressBack()
        assertObservers("home")
        compose.runOnIdle { old() }
        inList("home_scroll", "home_account_row", "Daily").performClick()
        assertObservers("Daily")
        inList("account_details", "account_transaction", "Cafe").performClick()
        assertObservers("history")
        compose.onNodeWithContentDescription("Show amounts").performClick()
        pressBack()
        assertObservers("Daily")
        compose.onNodeWithContentDescription("Hide amounts").assertIsDisplayed()
        compose.runOnIdle {
            assertTrue(queries.isEmpty())
            assertEquals(listOf(second.id, first.id), lookups)
        }
    }

    @Test
    fun accountHistoryRejectsCrossAccountSelectionAndRechecksMembershipOnBack() {
        render()
        inList("home_scroll", "home_account_row", "Daily").performClick()
        inList("account_details", "accounts_view_all_transactions").performClick()
        assertObservers("history")
        historyRow("Cafe").assertIsDisplayed()
        compose.onNodeWithText("Ferry").assertDoesNotExist()
        compose.onNodeWithTag("transaction_filters").performClick()
        compose.onNodeWithTag("transaction_history").assertDoesNotExist()
        pressBack()
        historyRow("Cafe").assertIsDisplayed()
        compose.runOnIdle { nav.navigate(TransactionDetails(second.id)) }
        compose.onNodeWithText("Transaction unavailable").assertIsDisplayed()
        pressBack()
        historyRow("Cafe").performClick()
        compose.onNodeWithTag("transaction_details").assertIsDisplayed()
        pressBack()
        compose.onNodeWithTag("transaction_history").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(listOf(daily.id), queries)
            assertEquals(listOf(first.id), lookups)
            accounts = listOf(travel)
        }
        pressBack()
        compose.onNodeWithText("Account unavailable").assertIsDisplayed()
        assertObservers("accounts")
    }

    @Test
    fun expandedSelectionReplacesInPlaceAndRestoresOnlyWithinTheLiveGraph() {
        val restoration = render()
        inList("home_scroll", "home_view_all_transactions").performClick()
        compose.runOnIdle { width.value = 1200.dp }
        compose.onNodeWithText("Select a transaction").assertIsDisplayed()
        historyRow("Cafe").performClick()
        historyRow("Cafe").assertIsSelected()
        historyRow("Ferry").performClick()
        historyRow("Ferry").assertIsSelected()
        compose.onNodeWithTag("transactions_visibility").performClick()
        restoration.emulateSavedInstanceStateRestore()
        assertObservers("history")
        historyRow("Ferry").assertIsSelected()
        compose.runOnIdle { width.value = 320.dp }
        compose.onNodeWithTag("transaction_history").assertDoesNotExist()
        compose.onNodeWithText("Ferry").assertIsDisplayed()
        pressBack()
        compose.onNodeWithTag("transaction_history").assertIsDisplayed()
        compose.onNodeWithTag("transaction_details").assertDoesNotExist()
        click("Profile")
        assertObservers()
        click("Home")
        assertObservers("home")
        inList("home_scroll", "home_visibility").assertIsDisplayed()
        compose.onNodeWithContentDescription("Show amounts").assertIsDisplayed()
    }

    @Test
    fun invalidRoutesNeverExpandScopeOrPerformDetailReads() {
        render()
        compose.runOnIdle { nav.navigate(AccountTransactionHistory("bad", "_QQ")) }
        compose.onNodeWithText("Transactions unavailable").assertIsDisplayed()
        assertObservers()
        pressBack()
        compose.runOnIdle { nav.navigate(TransactionDetails(first.id).copy(transaction = "_AGF")) }
        compose.onNodeWithText("Transaction unavailable").assertIsDisplayed()
        assertObservers()
        pressBack()
        inList("home_scroll", "home_account_row", "Daily").performClick()
        compose.runOnIdle { nav.navigate(AccountTransactionHistory(travel.id)) }
        compose.onNodeWithText("Transactions unavailable").assertIsDisplayed()
        compose.runOnIdle { nav.navigate(TransactionDetails(second.id)) }
        compose.onNodeWithText("Transaction unavailable").assertIsDisplayed()
        assertObservers()
        click("Home")
        assertObservers("home")
        val absent = AccountId("foreign", daily.id.value)
        compose.runOnIdle { nav.navigate(AccountTransactionHistory(absent)) }
        compose.onNodeWithText("Transactions unavailable").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(listOf(absent), queries)
            assertTrue(lookups.isEmpty())
        }
    }
}
