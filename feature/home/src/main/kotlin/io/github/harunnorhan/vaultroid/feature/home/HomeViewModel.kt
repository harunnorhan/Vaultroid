package io.github.harunnorhan.vaultroid.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.harunnorhan.vaultroid.core.domain.banking.Account
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountId
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountRepository
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Failure
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Success
import io.github.harunnorhan.vaultroid.core.domain.banking.Transaction
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionId
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionRepository
import io.github.harunnorhan.vaultroid.core.financialui.FinancialGrant
import io.github.harunnorhan.vaultroid.core.financialui.bookedTotals
import io.github.harunnorhan.vaultroid.core.financialui.toRow
import io.github.harunnorhan.vaultroid.core.financialui.withoutAccount
import java.util.Collections
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.launch

class HomeViewModel(
    private val accounts: AccountRepository,
    private val transactions: TransactionRepository,
    grant: FinancialGrant,
) : ViewModel() {
    private val mutableState = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = mutableState.asStateFlow()

    // All observations and state updates are serialized on Main. Room dispatches its own reads.
    private class History(val accountKey: Long) {
        var job: Job? = null
        var status = SectionState.Loading
        var entries = emptyList<Transaction>()
        val keys = mutableMapOf<TransactionId, Long>()
    }

    private val histories = mutableMapOf<AccountId, History>()
    private var awaitingMembership = false
    private var accountJob: Job? = null
    private var nextKey = 0L
    private var activeGrant: FinancialGrant? = grant
    private var observing = false
    private val watcher = viewModelScope.launch(start = CoroutineStart.LAZY) {
        // The repository may end by cancellation alone. Watch even when another tab is visible.
        grant.awaitInvalidation()
        invalidate()
    }

    init {
        watcher.start()
    }

    fun canRender(): Boolean = activeGrant?.isActive() == true

    internal fun canRender(snapshot: HomeUiState) = canRender() && state.value == snapshot

    /** Called on Main by the navigation owner. An outgoing composition can outlive its destination. */
    fun setActive(active: Boolean) {
        if (activeGrant == null || active == observing) return
        observing = active
        if (active) {
            observeAccounts()
        } else {
            stopObservations()
            mutableState.value = HomeUiState()
        }
    }

    // Resolve a grant-local key only after the host has validated this user interaction.
    internal fun accountIdFor(key: Long): AccountId? {
        if (!observing || !canRender() || state.value.accountState != SectionState.Ready) return null
        return histories.entries.firstOrNull {
            it.value.accountKey == key && it.value.status != SectionState.Restricted
        }?.key
    }

    internal fun transactionIdFor(key: Long): TransactionId? {
        val current = state.value
        if (!observing || !canRender() || current.accountState != SectionState.Ready) return null
        // Per-account windows can still contain an item that has left the merged preview.
        if (current.transactions.none { it.key == key }) return null
        return histories.values.firstNotNullOfOrNull { history ->
            history.keys.entries.firstOrNull { it.value == key }?.key
        }
    }

    fun retry(snapshot: HomeUiState) {
        viewModelScope.launch {
            if (!authorized() || state.value !== snapshot) return@launch
            when (snapshot.accountState) {
                SectionState.Stale, SectionState.Unavailable -> {
                    mutableState.value = snapshot.copy(accountState = SectionState.Loading)
                    observeAccounts()
                }
                SectionState.Ready -> {
                    val failed = histories.filterValues { it.status == SectionState.Unavailable }
                    if (failed.isEmpty()) return@launch
                    failed.values.forEach { it.status = SectionState.Loading }
                    publishHistory(snapshot)
                    failed.forEach { (id, history) -> observeHistory(id, history) }
                }
                else -> Unit
            }
        }
    }

    private suspend fun authorized(): Boolean {
        currentCoroutineContext().ensureActive()
        val current = activeGrant?.isCurrent() ?: return false
        currentCoroutineContext().ensureActive()
        if (!current || !canRender()) invalidate()
        return observing && activeGrant != null
    }

    private fun observeAccounts() {
        val previous = accountJob
        // Register the job first, including when a repository emits immediately.
        val next = viewModelScope.launch(start = CoroutineStart.LAZY) {
            val owner = coroutineContext.job
            if (!authorized() || accountJob !== owner) return@launch
            accounts.observeAccounts().collect { result ->
                if (!authorized() || accountJob !== owner) return@collect
                when (result) {
                    is Success -> updateAccounts(result.value)
                    is Failure -> accountFailure(result)
                }
            }
        }
        accountJob = next
        previous?.cancel()
        next.start()
    }

    private fun updateAccounts(snapshot: List<Account>) {
        val grant = activeGrant ?: return
        if (snapshot.any { !grant.owns(it) }) return accountFailure(Failure.Forbidden)
        val membership = snapshot.map { it.id }.toSet()
        if (membership.size != snapshot.size) return accountFailure(Failure.InvalidData)
        awaitingMembership = false
        for (removed in histories.keys - membership) histories.remove(removed)?.job?.cancel()
        val added = membership - histories.keys
        for (id in added) histories[id] = History(nextKey++)
        val rows = snapshot.map { it.toRow(histories.getValue(it.id).accountKey) }
        publishHistory(
            state.value.copy(
                accounts = Collections.unmodifiableList(rows),
                totals = bookedTotals(snapshot),
                accountState = SectionState.Ready,
            ),
        )
        for (id in added) {
            val history = histories[id] ?: continue
            observeHistory(id, history)
        }
    }

    private fun accountFailure(failure: Failure) {
        if (failure == Failure.Unauthorized) return invalidate()
        clearHistory()
        val previous = state.value
        val stale = failure.isTransient && previous.accounts.isNotEmpty()
        val status = if (failure.restricted) SectionState.Restricted else SectionState.Unavailable
        mutableState.value = HomeUiState(
            accounts = if (stale) previous.accounts else emptyList(),
            totals = if (stale) previous.totals else emptyList(),
            accountState = if (stale) SectionState.Stale else status,
            historyState = status,
            retryVersion = previous.retryVersion + 1,
        )
    }

    private fun observeHistory(id: AccountId, history: History) {
        val previous = history.job
        val next = viewModelScope.launch(start = CoroutineStart.LAZY) {
            val owner = coroutineContext.job
            fun ownsHistory() = histories[id] === history && history.job === owner
            if (!authorized() || !ownsHistory()) return@launch
            transactions.observeTransactions(id, RECENT_LIMIT).collect { result ->
                if (!authorized() || !ownsHistory()) return@collect
                if (result == Failure.Unauthorized) return@collect invalidate()
                if (result == Failure.NotFound || result == Failure.Forbidden) {
                    return@collect removeInaccessibleAccount(id, history)
                }
                val entries = if (result is Success) result.value else emptyList()
                val ids = entries.map { it.id }.toSet()
                history.status = when {
                    result is Failure && result.restricted -> SectionState.Restricted
                    result is Failure || ids.size != entries.size || ids.any { it.accountId != id } ->
                        SectionState.Unavailable
                    else -> SectionState.Ready
                }
                history.entries = if (history.status == SectionState.Ready) entries.take(RECENT_LIMIT) else emptyList()
                history.keys.keys.retainAll(history.entries.map { it.id }.toSet())
                publishHistory(state.value)
            }
        }
        history.job = next
        previous?.cancel()
        next.start()
    }

    // The history query can see a removal before the list invalidation arrives. Never retain
    // that balance in a stale snapshot or present a partial sum as the full currency total.
    private fun removeInaccessibleAccount(id: AccountId, history: History) {
        if (histories.size == 1) return accountFailure(Failure.Forbidden)
        histories.remove(id)
        history.job?.cancel()
        awaitingMembership = true
        val current = state.value
        val removed = current.accounts.single { it.key == history.accountKey }
        val remaining = current.accounts.filterNot { it.key == history.accountKey }
        publishHistory(
            current.copy(
                accounts = Collections.unmodifiableList(remaining),
                totals = current.totals.withoutAccount(removed, remaining),
            ),
        )
    }

    private fun publishHistory(current: HomeUiState) {
        if (!canRender()) return invalidate()
        val sources = histories.values
        val status = when {
            sources.any { it.status == SectionState.Unavailable } -> SectionState.Unavailable
            awaitingMembership || sources.any { it.status == SectionState.Restricted } -> SectionState.Restricted
            sources.any { it.status == SectionState.Loading } -> SectionState.Loading
            else -> SectionState.Ready
        }
        val rows = recentTransactions(sources.flatMap { it.entries }).map { entry ->
            val keys = histories.getValue(entry.id.accountId).keys
            entry.toRow(keys.getOrPut(entry.id) { nextKey++ })
        }
        mutableState.value = current.copy(
            transactions = Collections.unmodifiableList(rows),
            historyState = status,
            retryVersion = if (status == SectionState.Unavailable) current.retryVersion + 1 else current.retryVersion,
        )
    }

    private fun clearHistory() {
        awaitingMembership = false
        val removed = histories.values.toList()
        histories.clear()
        removed.forEach { it.job?.cancel() }
    }

    private fun stopObservations() {
        observing = false
        val previous = accountJob
        accountJob = null
        clearHistory()
        previous?.cancel()
    }

    private fun invalidate() {
        if (activeGrant == null) return
        activeGrant = null
        mutableState.value = HomeUiState(
            accountState = SectionState.Invalidated,
            historyState = SectionState.Invalidated,
            amountsVisible = false,
        )
        stopObservations()
        watcher.cancel()
    }

    override fun onCleared() = invalidate()
}

private val Failure.restricted: Boolean
    get() = this == Failure.Forbidden || this == Failure.NotFound || this == Failure.NotConfigured

private val Failure.isTransient: Boolean
    get() = this == Failure.Offline || this == Failure.Unavailable || this == Failure.Timeout ||
        this == Failure.RateLimited
