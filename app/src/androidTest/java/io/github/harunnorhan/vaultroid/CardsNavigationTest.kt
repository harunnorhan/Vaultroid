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
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingPreview
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult
import io.github.harunnorhan.vaultroid.core.domain.banking.Card
import io.github.harunnorhan.vaultroid.core.domain.banking.CardId
import io.github.harunnorhan.vaultroid.core.domain.banking.CardRepository
import io.github.harunnorhan.vaultroid.core.domain.banking.CardStatus
import io.github.harunnorhan.vaultroid.core.domain.banking.CardStatusDecision
import io.github.harunnorhan.vaultroid.core.domain.banking.CardType
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode.EUR
import io.github.harunnorhan.vaultroid.core.domain.banking.Money
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionHistoryCursor
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionHistoryQuery
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionId
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionRepository
import io.github.harunnorhan.vaultroid.core.financialui.FinancialGrant
import io.github.harunnorhan.vaultroid.feature.cards.CardsViewModel
import io.github.harunnorhan.vaultroid.feature.home.HomeViewModel
import io.github.harunnorhan.vaultroid.navigation.CardDetails
import io.github.harunnorhan.vaultroid.navigation.ProtectedShell
import java.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.flow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class CardsNavigationTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var nav: NavHostController
    private val width = mutableStateOf(393.dp)
    private val revoked = CompletableDeferred<Unit>()
    private var watchers = 0
    private var previews = 0
    private var observations = 0
    private var writes = 0
    private val grant = object : FinancialGrant {
        override fun isActive() = !revoked.isCompleted
        override suspend fun isCurrent() = isActive()
        override fun owns(account: Account) = account.ownerId == "owner"
        override suspend fun awaitInvalidation() {
            watchers++
            try {
                revoked.await()
            } finally {
                watchers--
            }
        }
    }
    private val account = Account(AccountId("bank", "daily"), "owner", "Daily", EUR, Money(1357, EUR), null, Instant.EPOCH)
    private val physical = Card(
        CardId("one"), "Daily debit", "1042", CardType.Physical, CardStatus.Active, account, Instant.EPOCH, 0L,
    )
    private val virtual = physical.copy(id = CardId("two"), label = "Travel debit", displaySuffix = "7306", type = CardType.Virtual)
    private val repository = object : TransactionRepository, CardRepository {
        override fun observePreview(accountId: AccountId?, limit: Int) = flow {
            previews++
            try {
                emit(BankingResult.Success(BankingPreview(
                    listOf(account), mapOf(account.id to BankingResult.Success(emptyList())),
                )))
                awaitCancellation()
            } finally {
                previews--
            }
        }

        override fun observeCards() = flow {
            observations++
            try {
                emit(BankingResult.Success(listOf(physical, virtual)))
                awaitCancellation()
            } finally {
                observations--
            }
        }

        override suspend fun setCardStatus(id: CardId, target: CardStatus, expectedRevision: Long): BankingResult<CardStatusDecision> {
            writes++
            assertEquals(physical.id, id)
            assertEquals(CardStatus.Frozen, target)
            assertEquals(0L, expectedRevision)
            val saved = physical.copy(status = target, revision = 1L)
            return BankingResult.Success(CardStatusDecision(saved, CardStatusDecision.Outcome.Applied))
        }

        override suspend fun getCard(id: CardId): Nothing = error("Unexpected reconciliation")
        override fun observeTransactions(accountId: AccountId, limit: Int): Nothing = error("Unexpected history")
        override suspend fun getTransaction(id: TransactionId): Nothing = error("Unexpected lookup")
        override fun observeHistoryChanges(): Nothing = error("Unexpected history observation")
        override suspend fun getHistoryPage(
            query: TransactionHistoryQuery, after: TransactionHistoryCursor?, pageSize: Int,
        ): Nothing = error("Unexpected history page")
    }
    private val factory = viewModelFactory {
        initializer { HomeViewModel(repository, grant) }
        initializer { CardsViewModel(repository, grant) }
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

    private fun observers(home: Int, cards: Int, grants: Int) = compose.runOnIdle {
        assertEquals(home, previews)
        assertEquals(cards, observations)
        assertEquals(grants, watchers)
    }

    private fun action(label: String) = compose.onNode(hasText(label) and hasClickAction())
    private fun click(label: String) {
        val node = action(label)
        if (label != "Cards" && label != "Profile") node.performScrollTo()
        node.performClick()
    }

    @Test
    fun detailsShareOneObservationThroughResizeRestorationAndTabSwitches() {
        val restoration = render()
        observers(1, 0, 2)
        compose.onNodeWithTag("home_visibility").performClick()
        click("Cards")
        click("Virtual debit")
        click("Card details")
        action("Cards").assertIsSelected()
        observers(0, 1, 3)
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithText(VIRTUAL_ALIAS).assertIsDisplayed()
        compose.runOnIdle { width.value = 1200.dp }
        compose.onNodeWithTag("cards_overview").assertIsDisplayed()
        compose.onNodeWithTag("cards_details").assertIsDisplayed()
        action("Virtual debit").assertIsSelected()
        observers(0, 1, 3)
        compose.runOnIdle { width.value = 393.dp }
        compose.onNodeWithTag("cards_overview").assertDoesNotExist()
        click("Freeze card")
        click("Profile")
        observers(0, 0, 3)
        click("Cards")
        observers(0, 1, 3)
        action("Virtual debit").assertIsSelected()
        compose.onNodeWithTag("cards_confirm").assertDoesNotExist()
        click("Card details")
        pressBack()
        action("Virtual debit").assertIsSelected()
        pressBack()
        compose.onNodeWithContentDescription("Show amounts").assertIsDisplayed()
        click("Cards")
        compose.runOnIdle { revoked.complete(Unit) }
        observers(0, 0, 0)
        compose.onNodeWithTag("cards_overview").assertDoesNotExist()
    }

    @Test
    fun obsoleteConfirmationCannotSubmitAfterReturningToTheSameCard() {
        render()
        click("Cards")
        fun review() = checkNotNull(compose.onNodeWithTag("cards_confirm").performScrollTo()
            .fetchSemanticsNode().config[SemanticsActions.OnClick].action)
        click("Freeze card")
        val obsolete = review()
        click("Virtual debit")
        click("Physical debit")
        click("Freeze card")
        val current = review()
        compose.runOnIdle {
            obsolete()
            assertEquals(0, writes)
            current()
            current()
        }
        compose.onNodeWithText("Temporarily frozen").assertExists()
        compose.runOnIdle { assertEquals(1, writes) }
    }

    @Test
    fun malformedOrMissingDetailNeverSubstitutesAnAuthorizedCard() {
        render()
        click("Cards")
        for (route in listOf(CardDetails("bad"), CardDetails(CardId("missing")))) {
            compose.runOnIdle { nav.navigate(route) }
            compose.onNodeWithText("Card unavailable").assertIsDisplayed()
            compose.onNodeWithText(PHYSICAL_ALIAS).assertDoesNotExist()
            compose.onNodeWithText(VIRTUAL_ALIAS).assertDoesNotExist()
            compose.onNodeWithText("Freeze card").assertDoesNotExist()
            pressBack()
            compose.onNodeWithTag("cards_overview").assertIsDisplayed()
        }
        compose.runOnIdle { assertTrue(writes == 0) }
    }
}
