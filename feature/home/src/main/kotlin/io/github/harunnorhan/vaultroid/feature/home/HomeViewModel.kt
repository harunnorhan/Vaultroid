package io.github.harunnorhan.vaultroid.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountId
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingPreview
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Failure
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Success
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode
import io.github.harunnorhan.vaultroid.core.domain.banking.Transaction
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionId
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionRepository
import io.github.harunnorhan.vaultroid.core.financialui.FinancialGrant
import io.github.harunnorhan.vaultroid.core.financialui.bookedTotals
import io.github.harunnorhan.vaultroid.core.financialui.toRow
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
    private val transactions: TransactionRepository,
    grant: FinancialGrant,
) : ViewModel() {
    private val mutableState = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = mutableState.asStateFlow()

    private val accountKeys = mutableMapOf<AccountId, Long>()
    private val entryKeys = mutableMapOf<TransactionId, Long>()
    private var nextKey = 0L
    private var observation: Job? = null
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

    internal fun canRender(snapshot: HomeUiState) = observing && canRender() && state.value == snapshot

    /** Called on Main by the navigation owner. An outgoing composition can outlive its destination. */
    fun setActive(active: Boolean) {
        if (activeGrant == null || active == observing) return
        observing = active
        if (active) {
            observe()
        } else {
            stopObservation()
            mutableState.value = HomeUiState()
        }
    }

    internal fun accountIdFor(key: Long): AccountId? {
        if (!observing || !canRender() || state.value.accountState != SectionState.Ready) return null
        return accountKeys.entries.firstOrNull { it.value == key }?.key
    }

    internal fun transactionIdFor(key: Long): TransactionId? {
        if (!observing || !canRender() || state.value.accountState != SectionState.Ready) return null
        return entryKeys.entries.firstOrNull { it.value == key }?.key
    }

    fun retry(snapshot: HomeUiState) {
        viewModelScope.launch {
            if (state.value !== snapshot || !authorized() || state.value !== snapshot) return@launch
            mutableState.value = when {
                snapshot.accountState == SectionState.Stale || snapshot.accountState == SectionState.Unavailable ->
                    snapshot.copy(accountState = SectionState.Loading)
                snapshot.accountState == SectionState.Ready && snapshot.historyState == SectionState.Unavailable ->
                    snapshot.copy(historyState = SectionState.Loading)
                else -> return@launch
            }
            observe()
        }
    }

    private suspend fun authorized(): Boolean {
        currentCoroutineContext().ensureActive()
        val current = activeGrant?.isCurrent() ?: return false
        currentCoroutineContext().ensureActive()
        if (!current || !canRender()) invalidate()
        return observing && activeGrant != null
    }

    private fun observe() {
        val previous = observation
        val next = viewModelScope.launch(start = CoroutineStart.LAZY) {
            val owner = coroutineContext.job
            if (!authorized() || observation !== owner) return@launch
            transactions.observePreview(limit = RECENT_LIMIT).collect { result ->
                if (observation !== owner || !authorized() || observation !== owner) return@collect
                when (result) {
                    is Success -> publish(result.value)
                    is Failure -> accountFailure(result)
                }
            }
        }
        observation = next
        previous?.cancel()
        next.start()
    }

    private fun publish(preview: BankingPreview) {
        val grant = activeGrant ?: return
        if (!preview.accounts.all(grant::owns)) return accountFailure(Failure.Forbidden)
        val membership = preview.accounts.map { it.id }.toSet()
        if (membership.size != preview.accounts.size || preview.histories.keys != membership) {
            return accountFailure(Failure.InvalidData)
        }
        val entries = mutableListOf<Transaction>()
        var history = SectionState.Ready
        val deniedCurrencies = mutableSetOf<CurrencyCode>()
        val accounts = preview.accounts.filter { account ->
            val result = preview.histories.getValue(account.id)
            when {
                result == Failure.Unauthorized -> return invalidate()
                result == Failure.Forbidden || result == Failure.NotFound -> {
                    deniedCurrencies.add(account.currency)
                    if (history == SectionState.Ready) history = SectionState.Restricted
                    return@filter false
                }
                result is Failure && result.restricted -> {
                    if (history == SectionState.Ready) history = SectionState.Restricted
                }
                result is Success && result.value.size <= RECENT_LIMIT &&
                    result.value.all { it.id.accountId == account.id && it.amount.currency == account.currency } &&
                    result.value.distinctBy { it.id }.size == result.value.size -> entries.addAll(result.value)
                else -> history = SectionState.Unavailable
            }
            true
        }
        if (accounts.isEmpty() && deniedCurrencies.isNotEmpty()) return accountFailure(Failure.Forbidden)
        val recent = recentTransactions(entries)
        accountKeys.keys.retainAll(accounts.map { it.id }.toSet())
        entryKeys.keys.retainAll(recent.map { it.id }.toSet())
        // A denied window cannot certify the remaining subtotal for its currency.
        val totals = bookedTotals(accounts).map { if (it.currency in deniedCurrencies) it.copy(amount = null) else it }
        val previous = state.value
        mutableState.value = HomeUiState(
            accounts = Collections.unmodifiableList(accounts.map { it.toRow(accountKeys.getOrPut(it.id) { nextKey++ }) }),
            totals = Collections.unmodifiableList(totals),
            transactions = Collections.unmodifiableList(recent.map { it.toRow(entryKeys.getOrPut(it.id) { nextKey++ }) }),
            accountState = SectionState.Ready,
            historyState = history,
            retryVersion = previous.retryVersion + if (history == SectionState.Unavailable) 1 else 0,
        )
    }

    private fun accountFailure(failure: Failure) {
        if (failure == Failure.Unauthorized) return invalidate()
        accountKeys.clear()
        entryKeys.clear()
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

    private fun stopObservation() {
        observing = false
        val previous = observation
        observation = null
        accountKeys.clear()
        entryKeys.clear()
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
        stopObservation()
        watcher.cancel()
    }

    override fun onCleared() = invalidate()
}

private val Failure.restricted: Boolean
    get() = this == Failure.Forbidden || this == Failure.NotFound || this == Failure.NotConfigured

private val Failure.isTransient: Boolean
    get() = this == Failure.Offline || this == Failure.Unavailable || this == Failure.Timeout ||
        this == Failure.RateLimited
