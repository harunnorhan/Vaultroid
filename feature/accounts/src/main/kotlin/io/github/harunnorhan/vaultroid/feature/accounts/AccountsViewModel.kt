package io.github.harunnorhan.vaultroid.feature.accounts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.harunnorhan.vaultroid.core.domain.banking.Account
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountId
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountRepository
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Failure
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Success
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode
import io.github.harunnorhan.vaultroid.core.domain.banking.Transaction
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionId
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionRepository
import io.github.harunnorhan.vaultroid.core.financialui.FinancialGrant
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

/** One owner for the protected Accounts graph. All work and state changes are coordinated on Main. */
class AccountsViewModel(
    private val accounts: AccountRepository,
    private val transactions: TransactionRepository,
    grant: FinancialGrant,
) : ViewModel() {
    private val mutableState = MutableStateFlow(AccountsUiState())
    val state: StateFlow<AccountsUiState> = mutableState.asStateFlow()

    // Object identity distinguishes two visits to A even when a rapid A → B → A reuses the same ID.
    private class Selection(val id: AccountId?) {
        var missing = id == null
        var history: Job? = null
        val keys = mutableMapOf<TransactionId, Long>()

        fun clearHistory() {
            val previous = history
            history = null
            keys.clear()
            previous?.cancel()
        }
    }

    private var selection: Selection? = null
    private var members = emptyMap<AccountId, Account>()
    private val accountKeys = mutableMapOf<AccountId, Long>()
    private var nextKey = 0L
    private var accountJob: Job? = null
    private var activeGrant: FinancialGrant? = grant
    private var observing = true
    private val watcher = viewModelScope.launch(start = CoroutineStart.LAZY) {
        // Repository cancellation alone does not revoke previously published UI, especially offscreen.
        grant.awaitInvalidation()
        deactivate()
    }

    init {
        watcher.start()
        if (activeGrant != null) observeAccounts()
    }

    fun canRender() = observing && activeGrant?.isActive() == true

    /** Transactions may cover this graph without popping it. Keep only the original grant watcher. */
    fun setActive(active: Boolean) {
        if (activeGrant == null || active == observing) return
        observing = active
        if (active) {
            observeAccounts()
        } else {
            stopObservations()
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
        selection?.clearHistory()
        selection = next
        publishList(state.value.list, AccountDetailsUiState())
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
                    publishList(AccountListUiState(emphasized = snapshot.list.emphasized))
                    observeAccounts()
                }
                AccountsStatus.Ready -> {
                    val current = selection ?: return@launch
                    val status = snapshot.details.historyStatus
                    if (status != AccountsStatus.Unavailable && status != AccountsStatus.Stale) return@launch
                    current.clearHistory()
                    publishList(snapshot.list, snapshot.details.copy(transactions = emptyList()))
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

    private fun observeAccounts() {
        val previous = accountJob
        val next = viewModelScope.launch(start = CoroutineStart.LAZY) {
            val owner = coroutineContext.job
            if (!authorized() || accountJob !== owner) return@launch
            accounts.observeAccounts().collect { result ->
                if (accountJob !== owner || !authorized() || accountJob !== owner) return@collect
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
        if (!snapshot.all(grant::owns)) return accountFailure(Failure.Forbidden)
        val authorized = snapshot.associateBy { it.id }
        if (authorized.size != snapshot.size) return accountFailure(Failure.InvalidData)
        members = authorized
        accountKeys.keys.retainAll(members.keys)
        val list = accountList(members.values, state.value.list.emphasized) { id ->
            accountKeys.getOrPut(id) { nextKey++ }
        }
        publishList(list)
    }

    private fun accountFailure(failure: Failure) {
        if (failure == Failure.Unauthorized) return deactivate()
        selection?.clearHistory()
        members = emptyMap()
        accountKeys.clear()
        val previous = state.value.list
        val list = when {
            failure.transient && previous.accounts.isNotEmpty() -> previous.copy(status = AccountsStatus.Stale)
            failure.restricted -> AccountListUiState(AccountsStatus.Restricted)
            else -> AccountListUiState(AccountsStatus.Unavailable)
        }
        publishList(list)
    }

    private fun publishList(list: AccountListUiState, previous: AccountDetailsUiState = state.value.details) {
        if (!canRender()) return deactivate()
        val current = selection
        val details = when {
            current == null -> AccountDetailsUiState()
            current.missing || list.status == AccountsStatus.Restricted -> missing(current)
            list.status == AccountsStatus.Ready -> resolve(current, previous)
            list.status == AccountsStatus.Stale && previous.account != null -> previous.copy(
                status = AccountsStatus.Stale,
                historyStatus = AccountsStatus.Unselected,
                transactions = emptyList(),
            )
            list.status == AccountsStatus.Loading -> AccountDetailsUiState(AccountsStatus.Loading)
            else -> AccountDetailsUiState(AccountsStatus.Unavailable)
        }
        val failed = list.status == AccountsStatus.Stale || list.status == AccountsStatus.Unavailable
        val version = state.value.retryVersion
        mutableState.value = AccountsUiState(list, details, if (failed) version + 1 else version)
        if (current != null && selection === current && details.status == AccountsStatus.Ready && current.history == null) {
            observeHistory(current)
        }
    }

    private fun missing(current: Selection): AccountDetailsUiState {
        current.missing = true
        current.clearHistory()
        return AccountDetailsUiState(AccountsStatus.Missing)
    }

    private fun resolve(current: Selection, previous: AccountDetailsUiState): AccountDetailsUiState {
        val account = members[current.id] ?: return missing(current)
        val row = account.toRow(accountKeys.getValue(account.id))
        return previous.copy(
            status = AccountsStatus.Ready,
            account = row,
            updatedAt = account.updatedAt,
            historyStatus = if (current.history == null) AccountsStatus.Loading else previous.historyStatus,
        )
    }

    private fun observeHistory(current: Selection) {
        val id = current.id ?: return
        val next = viewModelScope.launch(start = CoroutineStart.LAZY) {
            val owner = coroutineContext.job
            fun ownsHistory() = current === selection && current.history === owner && id in members
            if (!authorized() || !ownsHistory()) return@launch
            transactions.observeTransactions(id, PREVIEW_LIMIT).collect { result ->
                if (!ownsHistory() || !authorized() || !ownsHistory()) return@collect
                when {
                    result == Failure.Unauthorized -> deactivate()
                    result == Failure.NotFound || result == Failure.Forbidden -> {
                        if (members.size == 1) return@collect accountFailure(Failure.Forbidden)
                        val list = state.value.list
                        val removed = checkNotNull(state.value.details.account)
                        val remaining = list.accounts.filterNot { it.key == removed.key }
                        members = members - id
                        accountKeys.remove(id)
                        publishList(
                            list.copy(
                                accounts = Collections.unmodifiableList(remaining),
                                totals = list.totals.withoutAccount(removed, remaining),
                                emphasized = list.emphasized?.takeIf { code -> remaining.any { it.booked.currency == code } },
                            ),
                        )
                    }
                    result is Failure && result.transient && state.value.details.transactions.isNotEmpty() -> {
                        val previous = state.value
                        mutableState.value = previous.copy(
                            details = previous.details.copy(historyStatus = AccountsStatus.Stale),
                            retryVersion = previous.retryVersion + 1,
                        )
                    }
                    result is Failure && result.restricted -> publishHistory(current, AccountsStatus.Restricted)
                    result is Success && result.value.isValidPreview(id) ->
                        publishHistory(current, AccountsStatus.Ready, result.value)
                    else -> publishHistory(current, AccountsStatus.Unavailable)
                }
            }
        }
        current.history = next
        next.start()
    }

    private fun publishHistory(current: Selection, status: AccountsStatus, entries: List<Transaction> = emptyList()) {
        current.keys.keys.retainAll(entries.map { it.id }.toSet())
        val rows = entries.map { it.toRow(current.keys.getOrPut(it.id) { nextKey++ }) }
        val previous = state.value
        mutableState.value = previous.copy(
            details = previous.details.copy(historyStatus = status, transactions = Collections.unmodifiableList(rows)),
            retryVersion = if (status == AccountsStatus.Unavailable) previous.retryVersion + 1 else previous.retryVersion,
        )
    }

    fun deactivate() {
        if (activeGrant == null) return
        activeGrant = null
        stopObservations()
        mutableState.value = AccountsUiState(
            AccountListUiState(AccountsStatus.Invalidated),
            AccountDetailsUiState(AccountsStatus.Invalidated),
        )
        watcher.cancel()
    }

    private fun stopObservations() {
        observing = false
        val previous = accountJob
        accountJob = null
        selection?.clearHistory()
        selection = null
        members = emptyMap()
        accountKeys.clear()
        previous?.cancel()
    }

    override fun onCleared() = deactivate()
}

private val Failure.transient: Boolean
    get() = this == Failure.Offline || this == Failure.Timeout || this == Failure.Unavailable || this == Failure.RateLimited

private val Failure.restricted: Boolean
    get() = this == Failure.Forbidden || this == Failure.NotFound || this == Failure.NotConfigured
