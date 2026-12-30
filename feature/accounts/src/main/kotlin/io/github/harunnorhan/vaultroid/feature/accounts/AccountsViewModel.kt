package io.github.harunnorhan.vaultroid.feature.accounts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.harunnorhan.vaultroid.core.domain.banking.Account
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountId
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountRepository
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingPreview
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Failure
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Success
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode
import io.github.harunnorhan.vaultroid.core.domain.banking.Transaction
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionId
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionRepository
import io.github.harunnorhan.vaultroid.core.financialui.FinancialGrant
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

/** One owner for the protected Accounts graph. All work and state changes are coordinated on Main. */
class AccountsViewModel(
    private val accounts: AccountRepository,
    private val transactions: TransactionRepository,
    grant: FinancialGrant,
) : ViewModel() {
    private val mutableState = MutableStateFlow(AccountsUiState())
    val state: StateFlow<AccountsUiState> = mutableState.asStateFlow()

    private class Selection(val id: AccountId?) {
        var missing = id == null
        val keys = mutableMapOf<TransactionId, Long>()
    }

    private var selection: Selection? = null
    private var members = emptyMap<AccountId, Account>()
    private val accountKeys = mutableMapOf<AccountId, Long>()
    private var nextKey = 0L
    private var observation: Job? = null
    private var previewing: Selection? = null
    private var activeGrant: FinancialGrant? = grant
    private var observing = true
    private val watcher = viewModelScope.launch(start = CoroutineStart.LAZY) {
        // Repository cancellation alone does not revoke previously published UI, especially offscreen.
        grant.awaitInvalidation()
        deactivate()
    }

    init {
        watcher.start()
        if (activeGrant != null) observe(null)
    }

    fun canRender() = observing && activeGrant?.isActive() == true

    /** Nested features may cover this graph without popping it. Keep only the original grant watcher. */
    fun setActive(active: Boolean) {
        if (activeGrant == null || active == observing) return
        observing = active
        if (active) {
            observe(null)
        } else {
            stopObservation()
            mutableState.value = AccountsUiState()
        }
    }

    internal fun canRender(snapshot: AccountsUiState) = canRender() && state.value == snapshot

    fun matchesList() = canRender() && selection == null

    fun matchesSelection(id: AccountId?) = canRender() && selection != null && selection?.id == id

    fun accountId(key: Long): AccountId? {
        if (!canRender() || state.value.list.status != AccountsStatus.Ready) return null
        val id = accountKeys.entries.firstOrNull { it.value == key }?.key ?: return null
        val account = members[id] ?: return null
        return id.takeIf { activeGrant?.owns(account) == true }
    }

    internal fun transactionIdFor(key: Long): TransactionId? {
        val details = state.value.details
        if (details.status != AccountsStatus.Ready || details.historyStatus != AccountsStatus.Ready) return null
        val id = accountId(details.account?.key ?: return null) ?: return null
        return selection?.keys?.entries?.firstOrNull { it.value == key && it.key.accountId == id }?.key
    }

    fun showList() {
        if (canRender() && selection != null) select(null)
    }

    /** A null ID represents an invalid details route, distinct from an unselected list. */
    fun showDetails(id: AccountId?) {
        if (canRender() && !matchesSelection(id)) select(Selection(id))
    }

    /** Recomposition or reinsertion in the data source cannot reopen an invalidated selection. */
    fun reselect(key: Long) {
        val current = selection ?: return
        val id = accountId(key) ?: return
        if (current.missing && current.id == id) select(Selection(id))
    }

    private fun select(next: Selection?) {
        selection = next
        publish(state.value.list, AccountDetailsUiState())
    }

    fun emphasize(currency: CurrencyCode?) {
        val current = state.value
        if (!canRender() || current.list.status != AccountsStatus.Ready) return
        if (currency != null && current.list.totals.none { it.currency == currency }) return
        mutableState.value = current.copy(list = current.list.copy(emphasized = currency))
    }

    fun showInformation(show: Boolean) {
        val current = state.value
        if (!canRender() || current.details.account == null) return
        mutableState.value = current.copy(details = current.details.copy(showInformation = show))
    }

    fun retry(snapshot: AccountsUiState) {
        viewModelScope.launch {
            if (state.value !== snapshot || !authorized() || state.value !== snapshot) return@launch
            when (snapshot.list.status) {
                AccountsStatus.Unavailable, AccountsStatus.Stale -> {
                    publish(AccountListUiState(emphasized = snapshot.list.emphasized), AccountDetailsUiState())
                    observe(null)
                }
                AccountsStatus.Ready -> {
                    val current = selection ?: return@launch
                    val status = snapshot.details.historyStatus
                    if (status != AccountsStatus.Unavailable && status != AccountsStatus.Stale) return@launch
                    current.keys.clear()
                    publish(snapshot.list, snapshot.details)
                    observe(current)
                }
                else -> Unit
            }
        }
    }

    private suspend fun authorized(): Boolean {
        currentCoroutineContext().ensureActive()
        val current = activeGrant?.isCurrent() ?: return false
        currentCoroutineContext().ensureActive()
        if (!current || activeGrant?.isActive() != true) deactivate()
        return canRender()
    }

    // After membership is confirmed, replace the account-only observer with one transactional
    // preview. When details close or lose access, return to the account-only observer.
    private fun observe(request: Selection?) {
        val previous = observation
        val next = viewModelScope.launch(start = CoroutineStart.LAZY) {
            val owner = coroutineContext.job
            suspend fun valid() = observation === owner && authorized() && observation === owner
            if (!valid()) return@launch
            if (request == null) {
                accounts.observeAccounts().collect { result ->
                    if (!valid()) return@collect
                    when (result) {
                        is Success -> updateAccounts(BankingPreview(result.value, emptyMap()))
                        is Failure -> accountFailure(result)
                    }
                }
            } else {
                transactions.observePreview(checkNotNull(request.id), PREVIEW_LIMIT).collect { result ->
                    if (!valid() || request !== selection) return@collect
                    when (result) {
                        is Success -> updateAccounts(result.value)
                        is Failure -> accountFailure(result)
                    }
                }
            }
        }
        previewing = request
        observation = next
        previous?.cancel()
        next.start()
    }

    private fun updateAccounts(snapshot: BankingPreview) {
        val grant = activeGrant ?: return
        if (!snapshot.accounts.all(grant::owns)) return accountFailure(Failure.Forbidden)
        val authorized = snapshot.accounts.associateBy { it.id }
        if (authorized.size != snapshot.accounts.size) return accountFailure(Failure.InvalidData)
        val selected = previewing?.id
        val history = selected?.let(snapshot.histories::get)
        if (history == Failure.Unauthorized) return deactivate()
        if (snapshot.histories.keys.any { it != selected || it !in authorized }) return accountFailure(Failure.InvalidData)
        val denied = history == Failure.NotFound || history == Failure.Forbidden
        val removed = if (denied) authorized[selected] else null
        if (removed != null && authorized.size == 1) return accountFailure(Failure.Forbidden)
        members = if (removed != null) authorized - removed.id else authorized
        accountKeys.keys.retainAll(members.keys)
        val list = accountList(members.values, state.value.list.emphasized) { id ->
            accountKeys.getOrPut(id) { nextKey++ }
        }
        val safeList = if (removed == null) list else list.copy(
            totals = Collections.unmodifiableList(list.totals.map {
                if (it.currency == removed.currency) it.copy(amount = null) else it
            }),
        )
        val result = if (selected != null && selected in members && history == null) Failure.InvalidData else history
        publish(safeList, state.value.details, result)
    }

    private fun accountFailure(failure: Failure) {
        if (failure == Failure.Unauthorized) return deactivate()
        if (previewing != null) {
            previewing = null
            val failed = observation
            observation = null
            failed?.cancel()
        }
        selection?.keys?.clear()
        members = emptyMap()
        accountKeys.clear()
        val previous = state.value.list
        val list = when {
            failure.transient && previous.accounts.isNotEmpty() -> previous.copy(status = AccountsStatus.Stale)
            failure.restricted -> AccountListUiState(AccountsStatus.Restricted)
            else -> AccountListUiState(AccountsStatus.Unavailable)
        }
        publish(list, state.value.details)
    }

    private fun publish(
        list: AccountListUiState,
        previous: AccountDetailsUiState,
        history: BankingResult<List<Transaction>>? = null,
    ) {
        if (!canRender()) return deactivate()
        val current = selection
        val details = when {
            current == null -> AccountDetailsUiState()
            current.missing || list.status == AccountsStatus.Restricted -> missing(current)
            list.status == AccountsStatus.Ready -> resolve(current, previous, history)
            list.status == AccountsStatus.Stale && previous.account != null -> previous.copy(
                status = AccountsStatus.Stale,
                historyStatus = AccountsStatus.Unselected,
                transactions = emptyList(),
            )
            list.status == AccountsStatus.Loading -> AccountDetailsUiState(AccountsStatus.Loading)
            else -> AccountDetailsUiState(AccountsStatus.Unavailable)
        }
        val failed = list.status == AccountsStatus.Stale || list.status == AccountsStatus.Unavailable ||
            details.historyStatus == AccountsStatus.Stale || details.historyStatus == AccountsStatus.Unavailable
        val version = state.value.retryVersion
        mutableState.value = AccountsUiState(list, details, if (failed) version + 1 else version)
        if (selection !== current || !canRender()) return
        if (details.status == AccountsStatus.Ready && previewing !== current) {
            observe(current)
        } else if (previewing != null && details.status != AccountsStatus.Ready) {
            observe(null)
        }
    }

    private fun missing(current: Selection): AccountDetailsUiState {
        current.missing = true
        current.keys.clear()
        return AccountDetailsUiState(AccountsStatus.Missing)
    }

    private fun resolve(
        current: Selection,
        previous: AccountDetailsUiState,
        history: BankingResult<List<Transaction>>?,
    ): AccountDetailsUiState {
        val account = members[current.id] ?: return missing(current)
        val row = account.toRow(accountKeys.getValue(account.id))
        val status = when {
            history == null -> AccountsStatus.Loading
            history is Success && history.value.isValidPreview(account.id) &&
                history.value.all { it.amount.currency == account.currency } -> AccountsStatus.Ready
            history is Failure && history.restricted -> AccountsStatus.Restricted
            history is Failure && history.transient && previous.transactions.isNotEmpty() &&
                previous.account == row && previous.updatedAt == account.updatedAt -> AccountsStatus.Stale
            else -> AccountsStatus.Unavailable
        }
        val entries = if (history is Success && status == AccountsStatus.Ready) history.value else emptyList()
        current.keys.keys.retainAll(entries.map { it.id }.toSet())
        val rows = if (status == AccountsStatus.Stale) previous.transactions else {
            Collections.unmodifiableList(entries.map { it.toRow(current.keys.getOrPut(it.id) { nextKey++ }) })
        }
        return previous.copy(
            status = AccountsStatus.Ready,
            account = row,
            updatedAt = account.updatedAt,
            historyStatus = status,
            transactions = rows,
        )
    }

    fun deactivate() {
        if (activeGrant == null) return
        activeGrant = null
        stopObservation()
        mutableState.value = AccountsUiState(
            AccountListUiState(AccountsStatus.Invalidated),
            AccountDetailsUiState(AccountsStatus.Invalidated),
        )
        watcher.cancel()
    }

    private fun stopObservation() {
        observing = false
        val previous = observation
        observation = null
        selection = null
        previewing = null
        members = emptyMap()
        accountKeys.clear()
        previous?.cancel()
    }

    override fun onCleared() = deactivate()
}

private val Failure.transient: Boolean
    get() = this == Failure.Offline || this == Failure.Unavailable || this == Failure.Timeout || this == Failure.RateLimited

private val Failure.restricted: Boolean
    get() = this == Failure.Forbidden || this == Failure.NotFound || this == Failure.NotConfigured
