package io.github.harunnorhan.vaultroid.feature.cards

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Failure
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Success
import io.github.harunnorhan.vaultroid.core.domain.banking.Card
import io.github.harunnorhan.vaultroid.core.domain.banking.CardId
import io.github.harunnorhan.vaultroid.core.domain.banking.CardRepository
import io.github.harunnorhan.vaultroid.core.domain.banking.CardStatus
import io.github.harunnorhan.vaultroid.core.domain.banking.CardStatusDecision.Outcome
import io.github.harunnorhan.vaultroid.core.financialui.FinancialGrant
import java.util.Collections
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.launch

/** Main-thread owner for both Cards destinations. Neither the grant nor snapshots are saveable. */
class CardsViewModel(
    private val repository: CardRepository,
    private val grant: FinancialGrant,
) : ViewModel() {
    private val mutableState = MutableStateFlow(CardsUiState())
    val state = mutableState.asStateFlow()
    private val current get() = state.value
    private var members = emptyMap<CardId, Card>()
    private val keys = mutableMapOf<CardId, Long>()
    private var sequence = 0L
    private var selected: CardId? = null
    private var active = false
    private var invalidated = false
    private var observer: Job? = null
    private var operation: Job? = null

    private class Review(val card: Card, val generation: Long, val action: CardAction.Confirming)
    private var review: Review? = null

    init {
        viewModelScope.launch {
            grant.awaitInvalidation()
            invalidate()
        }
    }

    /** Reattaching the listener after rotation preserves the same in-memory selection and review. */
    fun show(details: Boolean, id: CardId?) {
        if (invalidated || !grant.isActive()) return
        if (active && current.details == details && (!details || selected == id)) return
        val refresh = !active || !current.canSelect || current.content != CardsContent.Ready
        active = true
        clearAction()
        if (details) selected = id
        if (!details && selected !in members && members.isNotEmpty()) selected = null
        mutableState.value = CardsUiState(details = details, generation = ++sequence)
        if (refresh) observe() else render()
    }

    /** A saved tab retains only its selection key and the independent grant watcher. */
    fun pause() {
        active = false
        observer?.cancel()
        observer = null
        clearAction()
        members = emptyMap()
        keys.clear()
        mutableState.value = CardsUiState(generation = ++sequence)
    }

    private fun invalidate() {
        invalidated = true
        pause()
        selected = null
        mutableState.value = CardsUiState(CardsContent.Invalidated)
    }

    private fun clearAction() {
        operation?.cancel()
        operation = null
        review = null
    }

    internal fun canRender(snapshot: CardsUiState) =
        active && !invalidated && grant.isActive() && current === snapshot

    internal fun matches(details: Boolean, id: CardId?) = current.details == details && (!details || selected == id)

    internal fun cardId(key: Long): CardId? = members.values.firstOrNull {
        keys[it.id] == key && grant.owns(it.account)
    }?.id

    internal fun select(snapshot: CardsUiState, key: Long) {
        if (!canRender(snapshot) || !snapshot.canSelect || snapshot.details) return
        val id = cardId(key) ?: return
        if (id == selected) return
        selected = id
        review = null
        render(CardAction.Idle, ++sequence)
    }

    internal fun request(snapshot: CardsUiState) {
        if (!canRender(snapshot) || snapshot.content != CardsContent.Ready ||
            review != null || operation != null || snapshot.action == CardAction.Unresolved
        ) return
        val card = members[selected] ?: return
        if (!grant.owns(card.account) || card.revision == null || snapshot.selected?.canChangeStatus != true) return
        val target = if (card.status == CardStatus.Active) CardStatus.Frozen else CardStatus.Active
        val action = CardAction.Confirming(target, ++sequence)
        review = Review(card, snapshot.generation, action)
        mutableState.value = snapshot.copy(action = action)
    }

    internal fun cancel(snapshot: CardsUiState) {
        if (!canRender(snapshot) || snapshot.action !is CardAction.Confirming) return
        review = null
        mutableState.value = snapshot.copy(action = CardAction.Idle)
    }

    internal fun confirm(snapshot: CardsUiState) {
        val request = review ?: return
        if (!canRender(snapshot) || operation != null || request.action !== snapshot.action ||
            request.generation != snapshot.generation || request.card != members[selected]
        ) return
        // Consume the unique review on Main before even the first suspension.
        review = null
        startOperation(request.card, request.action.target)
    }

    internal fun retry(snapshot: CardsUiState) {
        if (!canRender(snapshot) || operation != null) return
        when {
            snapshot.action == CardAction.Unresolved -> members[selected]?.let { startOperation(it, null) }
            snapshot.content == CardsContent.Error || snapshot.content == CardsContent.Unavailable -> {
                mutableState.value = CardsUiState(details = snapshot.details, generation = ++sequence)
                observe()
            }
        }
    }

    private suspend fun authorized(): Boolean {
        if (invalidated) return false
        if (!grant.isCurrent() || !grant.isActive()) {
            invalidate()
            return false
        }
        return active
    }

    private fun observe() {
        observer?.cancel()
        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            val owner = currentCoroutineContext().job
            if (!authorized() || owner !== observer) return@launch
            repository.observeCards().collect { result ->
                if (!authorized() || owner !== observer) return@collect
                when (result) {
                    is Success -> update(result.value)
                    is Failure -> fail(result)
                }
            }
        }
        observer = job
        job.start()
    }

    private fun update(cards: List<Card>) {
        if (cards.any { !grant.owns(it.account) }) return fail(Failure.Forbidden)
        val next = cards.associateBy { it.id }
        if (next.size != cards.size) return fail(Failure.InvalidData)
        // An invalidation read can have started before a newer write result reached Main.
        if (cards.any { it.olderThan(members[it.id]) }) return
        val before = members[selected]
        members = next
        var action = current.action
        if (before != null && before != next[selected]) {
            if (selected !in next) {
                clearAction()
                action = CardAction.Idle
            } else if (operation == null && action != CardAction.Unresolved) {
                review = null
                action = CardAction.Changed
            }
        }
        render(action)
    }

    private fun Card.olderThan(other: Card?): Boolean =
        other?.revision?.let { known -> (revision ?: -1L) < known } == true

    private fun render(action: CardAction = CardAction.Idle, generation: Long = current.generation) {
        if (selected == null && !current.details) selected = members.keys.firstOrNull()
        val content = when {
            !current.details && members.isEmpty() -> CardsContent.Empty
            selected !in members -> CardsContent.Missing
            else -> CardsContent.Ready
        }
        val rows = members.values.map { card ->
            CardUi(
                keys.getOrPut(card.id) { ++sequence }, card.label, card.maskedAlias, card.type, card.status,
                card.account.label, card.account.currency, card.updatedAt, card.revision != null,
            )
        }
        mutableState.value = CardsUiState(
            content, Collections.unmodifiableList(rows), keys[selected], current.details, action, generation,
        )
    }

    /** Only explicit confirmation has a target. A retry after uncertain delivery is always read-only. */
    private fun startOperation(card: Card, target: CardStatus?) {
        mutableState.value = current.copy(action = if (target == null) CardAction.Reconciling else CardAction.Submitting)
        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            val owner = currentCoroutineContext().job
            suspend fun valid() = authorized() && operation === owner && selected == card.id
            if (!valid()) return@launch
            if (target != null) {
                if (members[card.id] != card) {
                    finish(CardAction.Changed)
                    return@launch
                }
                val result = receive { repository.setCardStatus(card.id, target, requireNotNull(card.revision)) }
                if (!valid()) return@launch
                when (result) {
                    is Success -> {
                        val decision = result.value
                        val action = when (decision.outcome) {
                            Outcome.Applied -> CardAction.Applied
                            Outcome.AlreadyAtTarget, Outcome.StaleRevision -> CardAction.Changed
                            Outcome.Unsupported -> return@launch fail(Failure.NotConfigured)
                        }
                        accept(decision.card, action)
                        return@launch
                    }
                    Failure.NotFound, Failure.Unauthorized, Failure.InvalidData, Failure.NotConfigured ->
                        return@launch fail(result as Failure)
                    else -> mutableState.value = current.copy(action = CardAction.Reconciling)
                }
            }
            val lookup = receive { repository.getCard(card.id) }
            if (!valid()) return@launch
            when (lookup) {
                is Success -> {
                    // State can be verified after an interruption. Attribution cannot.
                    val unchanged = target != null && lookup.value.revision == card.revision && lookup.value.status != target
                    accept(lookup.value, if (unchanged) CardAction.Failed else CardAction.Changed)
                }
                Failure.Unavailable, Failure.Timeout, Failure.Offline, Failure.RateLimited -> finish(CardAction.Unresolved)
                else -> fail(lookup as Failure)
            }
        }
        operation = job
        job.start()
    }

    // Lost delivery can cancel just the provider call. Never swallow cancellation of our owner.
    private suspend fun <T> receive(call: suspend () -> BankingResult<T>): BankingResult<T> = try {
        call()
    } catch (_: CancellationException) {
        currentCoroutineContext().ensureActive()
        Failure.Unavailable
    }

    private fun accept(card: Card, action: CardAction) {
        if (card.id != selected || !grant.owns(card.account)) return fail(Failure.InvalidData)
        if (card.olderThan(members[card.id])) return finish(CardAction.Changed)
        members = members + (card.id to card)
        finish(action)
    }

    private fun finish(action: CardAction) {
        operation = null
        render(action)
    }

    private fun fail(failure: Failure) {
        clearAction()
        members = emptyMap()
        val content = when (failure) {
            Failure.Unauthorized -> return invalidate()
            Failure.NotFound -> CardsContent.Missing
            Failure.InvalidData, Failure.Forbidden, Failure.NotConfigured -> CardsContent.Unavailable
            else -> CardsContent.Error
        }
        mutableState.value = CardsUiState(content, details = current.details, generation = ++sequence)
    }

    override fun onCleared() = invalidate()
}
