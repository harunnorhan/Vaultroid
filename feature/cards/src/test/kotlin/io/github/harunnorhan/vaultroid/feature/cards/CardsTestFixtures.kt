package io.github.harunnorhan.vaultroid.feature.cards

import io.github.harunnorhan.vaultroid.core.domain.banking.Account
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountId
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Success
import io.github.harunnorhan.vaultroid.core.domain.banking.Card
import io.github.harunnorhan.vaultroid.core.domain.banking.CardId
import io.github.harunnorhan.vaultroid.core.domain.banking.CardRepository
import io.github.harunnorhan.vaultroid.core.domain.banking.CardStatus
import io.github.harunnorhan.vaultroid.core.domain.banking.CardStatusDecision
import io.github.harunnorhan.vaultroid.core.domain.banking.CardType
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode.EUR
import io.github.harunnorhan.vaultroid.core.domain.banking.Money
import io.github.harunnorhan.vaultroid.core.financialui.FinancialGrant
import java.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.onStart

private val account = Account(
    AccountId("bank", "checking"), "member", "Checking", EUR, Money(234_567, EUR), null, Instant.EPOCH,
)
internal val physical = Card(
    CardId("one"), "First", "0045", CardType.Physical, CardStatus.Active, account, Instant.EPOCH, 0,
)
internal val virtual = physical.copy(id = CardId("two"), type = CardType.Virtual, label = "Second", displaySuffix = "0763")
internal val frozen = physical.copy(status = CardStatus.Frozen, revision = 1, updatedAt = Instant.ofEpochSecond(60))

internal class CardsGrant : FinancialGrant {
    val ended = CompletableDeferred<Unit>()
    var active = true
    override fun isActive() = active && !ended.isCompleted
    override suspend fun isCurrent() = isActive()
    override suspend fun awaitInvalidation() = ended.await()
    override fun owns(account: Account) = account.ownerId == "member"
}

internal class CardsStore : CardRepository {
    val updates = MutableSharedFlow<BankingResult<List<Card>>>(extraBufferCapacity = 10)
    var snapshot: BankingResult<List<Card>> = Success(listOf(physical, virtual))
    var calls = 0
    var reads = 0
    var lookup: BankingResult<Card> = Success(frozen)
    var change: suspend (CardId, CardStatus, Long) -> BankingResult<CardStatusDecision> =
        { _, _, _ -> Success(CardStatusDecision(frozen, CardStatusDecision.Outcome.Applied)) }

    override fun observeCards() = updates.onStart { emit(snapshot) }

    override suspend fun setCardStatus(id: CardId, target: CardStatus, expectedRevision: Long): BankingResult<CardStatusDecision> {
        calls++
        return change(id, target, expectedRevision)
    }

    override suspend fun getCard(id: CardId): BankingResult<Card> {
        check(id == physical.id)
        reads++
        return lookup
    }
}
