package io.github.harunnorhan.vaultroid.feature.transactions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.harunnorhan.vaultroid.core.domain.banking.Account
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountId
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountRepository
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Failure
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Success
import io.github.harunnorhan.vaultroid.core.domain.banking.Transaction
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionCategory
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionHistoryCursor
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionHistoryPage
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionHistoryQuery
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionId
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionRepository
import io.github.harunnorhan.vaultroid.core.domain.banking.transactionHistoryOrder
import io.github.harunnorhan.vaultroid.core.financialui.FinancialGrant
import io.github.harunnorhan.vaultroid.core.financialui.toRow
import java.time.ZoneId
import java.util.Collections
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.launch

/** One live protected graph. Events, generation changes and publication are serialized on Main. */
class TransactionsViewModel(
    private val accounts: AccountRepository,
    private val transactions: TransactionRepository,
    grant: FinancialGrant,
) : ViewModel() {
    private val mutableState = MutableStateFlow(TransactionsUiState())
    val state = mutableState.asStateFlow()
    private val current get() = state.value
    private val history get() = current.history
    private var active: FinancialGrant? = grant
    private var route: TransactionsDestination? = null
    private var observation: Job? = null
    private var ready = false
    private var dataset = 0L
    private var queryVersion = 0L
    private var selection = 0L
    private var typing: Job? = null
    private var page: Job? = null
    private var lookup: Job? = null
    private var query: TransactionHistoryQuery? = null
    private var cursor: TransactionHistoryCursor? = null
    private var labels = emptyMap<TransactionCategory, String>()
    private var narrowed: AccountId? = null
    private var nextKey = 0L
    private val accountKeys = mutableMapOf<AccountId, Long>()
    private var members = emptyMap<AccountId, HistoryAccountOption>()
    private val ids = mutableMapOf<Long, TransactionId>()
    private val rowKeys = mutableMapOf<TransactionId, Long>()
    private var last: Transaction? = null
    internal var anchor = 0 to 0
        private set
    private val watcher = viewModelScope.launch(start = CoroutineStart.LAZY) {
        grant.awaitInvalidation()
        deactivate()
    }

    init { watcher.start() }

    internal fun canRender(destination: TransactionsDestination, snapshot: TransactionsUiState) =
        active?.isActive() == true && route == destination && current === snapshot

    private suspend fun authorized(): Boolean {
        currentCoroutineContext().ensureActive()
        val grant = active ?: return false
        val permitted = grant.isCurrent()
        currentCoroutineContext().ensureActive()
        if (!permitted || active !== grant || !grant.isActive()) deactivate()
        return active != null
    }

    private fun publish(
        list: TransactionHistoryUiState = history,
        details: TransactionDetailsUiState = current.details,
    ) {
        if (active?.isActive() != true) return deactivate()
        val destination = route ?: return
        mutableState.value = TransactionsUiState(
            list, details, destination.details, !destination.history, current.revision + 1,
        )
    }

    fun show(destination: TransactionsDestination) {
        if (active?.isActive() != true) return deactivate()
        val old = route
        if (old == destination) return
        val changedScope = old == null || old.history != destination.history ||
            old.fixed != destination.fixed || old.accountId != destination.accountId
        route = destination
        stopDetails()
        if (changedScope) {
            stopObservation()
            clearPages()
            narrowed = null
            accountKeys.clear()
            publish(
                TransactionHistoryUiState(
                    status = if (destination.validScope) HistoryStatus.Loading else HistoryStatus.Restricted,
                    fixed = destination.fixed, generation = queryVersion,
                ),
                initialDetails(destination),
            )
            if (destination.validScope && (destination.history || destination.validSelection)) observe()
        } else {
            publish(history.copy(draft = null), initialDetails(destination))
            if (ready && destination.validSelection) loadDetails()
        }
    }

    private fun initialDetails(destination: TransactionsDestination) = TransactionDetailsUiState(
        when {
            !destination.details -> DetailStatus.Unselected
            !destination.validScope || !destination.validSelection -> DetailStatus.Missing
            else -> DetailStatus.Loading
        },
    )

    private fun observe() {
        val next = viewModelScope.launch(start = CoroutineStart.LAZY) {
            val owner = coroutineContext.job
            if (!authorized() || observation !== owner) return@launch
            transactions.observeHistoryChanges().collect { result ->
                if (!authorized() || observation !== owner) return@collect
                val destination = route ?: return@collect
                dataset++
                stopDetails()
                discardResults()
                members = emptyMap()
                accountKeys.keys.retainAll(listOfNotNull(narrowed))
                ready = result is Success
                val empty = history.copy(
                    items = emptyList(), accounts = emptyList(), draft = null, append = AppendStatus.Idle,
                    generation = history.generation + 1,
                )
                anchor = 0 to 0
                if (result is Failure) {
                    if (result == Failure.Unauthorized) return@collect deactivate()
                    publish(
                        empty.copy(status = if (result.denied) HistoryStatus.Restricted else HistoryStatus.Unavailable),
                        TransactionDetailsUiState(if (result.denied) DetailStatus.Restricted else DetailStatus.Unavailable),
                    )
                } else {
                    val status = if (empty.invalidSearch) HistoryStatus.NoMatches else HistoryStatus.Loading
                    publish(empty.copy(status = status), initialDetails(destination))
                    // The first Room signal is also the initial load. Pending typing owns the next query.
                    if (destination.history && typing == null && !history.invalidSearch) startQuery()
                    if (destination.validSelection) loadDetails()
                }
            }
        }
        observation = next
        next.start()
    }

    internal fun environment(zone: ZoneId, categories: Map<TransactionCategory, String>) {
        val changed = zone != history.zone || (history.search.isNotBlank() && labels != categories)
        labels = categories
        if (changed && active?.isActive() == true) {
            if (route?.history == true && route?.validScope == true) {
                changeQuery(history.copy(zone = zone), debounce = typing != null)
            } else publish(history.copy(zone = zone))
        }
    }

    internal fun rememberScroll(generation: Long, index: Int, offset: Int) {
        if (active?.isActive() == true && generation == history.generation) anchor = index to offset
    }

    internal fun transactionFor(key: Long): TransactionId? =
        ids[key]?.takeIf { active?.isActive() == true && it.accountId in members && history.status == HistoryStatus.Content }

    fun dismissFilters(snapshot: TransactionsUiState) {
        if (current === snapshot && history.draft != null) publish(history.copy(draft = null))
    }

    internal fun act(action: TransactionsAction, snapshot: TransactionsUiState) {
        if (active?.isActive() != true || route?.validScope != true) return
        if (current !== snapshot) return
        when (action) {
            TransactionsAction.OpenFilters -> publish(history.copy(draft = history.filters))
            is TransactionsAction.EditDraft -> if (history.draft != null) publish(history.copy(draft = action.filters))
            TransactionsAction.Apply -> history.draft?.let(::applyFilters)
            is TransactionsAction.Filter -> applyFilters(action.filters)
            TransactionsAction.Reset -> {
                narrowed = null
                changeQuery(history.copy(search = "", invalidSearch = false, filters = HistoryFilters(), draft = null))
            }
            is TransactionsAction.Search -> {
                val term = TransactionHistoryQuery.normalizeSearch(action.value)
                val next = history.copy(search = action.value, invalidSearch = term == null)
                if (term != null && term == TransactionHistoryQuery.normalizeSearch(history.search)) publish(next)
                else changeQuery(next, debounce = !term.isNullOrEmpty())
            }
            TransactionsAction.SubmitSearch -> if (typing != null) changeQuery(history)
            TransactionsAction.Retry -> if (history.status == HistoryStatus.Unavailable) {
                if (ready) changeQuery(history) else retryObservation()
            }
            TransactionsAction.RetryDetails -> if (current.details.status == DetailStatus.Unavailable && lookup == null) {
                if (ready) loadDetails() else retryObservation()
            }
            TransactionsAction.Append, TransactionsAction.RetryAppend -> {
                val expected = if (action == TransactionsAction.Append) AppendStatus.Idle else AppendStatus.Failed
                if (history.append == expected && cursor != null && page == null) loadPage()
            }
            else -> Unit
        }
    }

    private fun retryObservation() {
        stopObservation()
        publish(history.copy(status = HistoryStatus.Loading), initialDetails(checkNotNull(route)))
        observe()
    }

    private fun applyFilters(filters: HistoryFilters) {
        val destination = route ?: return
        val selected = filters.accountKey?.let { key ->
            members.entries.singleOrNull { it.value.key == key }?.key ?: return
        }
        if (filters.toQuery(destination, selected, "", labels, history.zone) == null) return
        narrowed = selected
        changeQuery(history.copy(filters = filters, draft = null))
    }

    private fun changeQuery(next: TransactionHistoryUiState, debounce: Boolean = false) {
        clearPages()
        // A failed observer has no producer. Edits still update the draft, but only Retry restarts it.
        if (!ready && (history.status == HistoryStatus.Unavailable || history.status == HistoryStatus.Restricted)) {
            publish(next.copy(status = history.status))
            return
        }
        // A timezone or language change can rebuild the list while details stay selected.
        val selected = route?.transactionId
        val key = current.details.item?.row?.key
        if (selected != null && key != null) rowKeys[selected] = key
        anchor = 0 to 0
        publish(next.copy(
            status = if (next.invalidSearch) HistoryStatus.NoMatches else HistoryStatus.Loading,
            items = emptyList(), append = AppendStatus.Idle, generation = history.generation + 1,
        ))
        if (next.invalidSearch) return
        if (!debounce) return startQuery()
        val version = queryVersion
        typing = viewModelScope.launch {
            delay(300)
            if (!authorized() || queryVersion != version || typing !== coroutineContext.job) return@launch
            typing = null
            startQuery()
        }
    }

    private fun startQuery() {
        val destination = route ?: return
        if (!ready || !destination.history || !destination.validScope || history.invalidSearch || typing != null) return
        query = history.filters.toQuery(destination, narrowed, history.search, labels, history.zone)
            ?: return pageError(Failure.InvalidData, false)
        loadPage()
    }

    private fun loadPage() {
        val request = query ?: return
        val after = cursor
        val version = queryVersion
        val data = dataset
        if (page != null || !ready) return
        if (after != null) publish(history.copy(append = AppendStatus.Loading))
        val next = viewModelScope.launch(start = CoroutineStart.LAZY) {
            val owner = coroutineContext.job
            fun valid() = page === owner && version == queryVersion && data == dataset && request === query
            if (!authorized() || !valid()) return@launch
            val result = transactions.getHistoryPage(request, after, PAGE_SIZE)
            if (!authorized() || !valid()) return@launch
            page = null
            when (result) {
                is Failure -> pageError(result, after != null)
                is Success -> acceptPage(request, result.value, after != null)
            }
        }
        page = next
        next.start()
    }

    private fun acceptPage(request: TransactionHistoryQuery, result: TransactionHistoryPage, append: Boolean) {
        val entries = result.transactions
        val limit = request.effectiveAccountId
        if (!append) {
            val scope = route?.accountId
            val allowed = result.accounts
            if (allowed.any { active?.owns(it) != true || (scope != null && it.id != scope) } ||
                allowed.distinctBy { it.id }.size != allowed.size
            ) return pageError(Failure.Forbidden, false)
            members = allowed.associate { it.id to it.option() }
            accountKeys.keys.retainAll(members.keys)
        }
        if (limit != null && limit !in members) return pageError(Failure.NotFound, false)
        var previous = last
        val seen = hashSetOf<TransactionId>()
        for (entry in entries) {
            if (entry.id.accountId !in members || (limit != null && limit != entry.id.accountId)) {
                return pageError(Failure.Forbidden, false)
            }
            if (!seen.add(entry.id) || rowKeys[entry.id]?.let(ids::containsKey) == true ||
                (previous != null && transactionHistoryOrder.compare(previous, entry) >= 0)
            ) return pageError(Failure.InvalidData, false)
            previous = entry
        }
        val more = result.next
        if (entries.size > PAGE_SIZE || (more != null &&
            (entries.size != PAGE_SIZE || more.query != request || more.id != previous?.id || more.bookedAt != previous.bookedAt))
        ) return pageError(Failure.InvalidData, false)
        val rows = entries.map { entry ->
            val key = rowKeys.getOrPut(entry.id) { nextKey++ }
            ids[key] = entry.id
            HistoryItem(entry.toRow(key), members.getValue(entry.id.accountId))
        }
        val items = (history.items as? HistoryItems ?: HistoryItems()).append(rows)
        last = previous
        cursor = more
        publish(history.copy(
            items = items, accounts = Collections.unmodifiableList(members.values.toList()),
            status = when {
                items.isNotEmpty() -> HistoryStatus.Content
                history.filters != HistoryFilters() || request.search.isNotEmpty() -> HistoryStatus.NoMatches
                else -> HistoryStatus.Empty
            },
            append = if (more == null) AppendStatus.EndReached else AppendStatus.Idle,
        ))
    }

    private fun pageError(failure: Failure, append: Boolean) {
        if (failure == Failure.Unauthorized) return deactivate()
        if (failure.denied) return denyAccess(failure)
        if (append && failure.transient) return publish(history.copy(append = AppendStatus.Failed))
        discardResults()
        members = emptyMap()
        publish(history.copy(
            status = HistoryStatus.Unavailable,
            items = emptyList(), accounts = emptyList(), append = AppendStatus.Idle, draft = null,
        ))
    }

    // A lookup can discover a removal before the Room invalidation reaches the graph. Retire both
    // owners synchronously, including a buffered append or detail, before exposing either pane.
    private fun denyAccess(failure: Failure) {
        stopDetails()
        clearPages()
        members = emptyMap()
        accountKeys.keys.retainAll(listOfNotNull(narrowed))
        anchor = 0 to 0
        val detail = when {
            route?.details != true -> DetailStatus.Unselected
            failure == Failure.NotFound -> DetailStatus.Missing
            else -> DetailStatus.Restricted
        }
        publish(
            history.copy(
                status = HistoryStatus.Restricted, items = emptyList(), accounts = emptyList(),
                draft = null, append = AppendStatus.Idle, generation = history.generation + 1,
            ),
            TransactionDetailsUiState(detail),
        )
    }

    private fun Account.option() = HistoryAccountOption(accountKeys.getOrPut(id) { nextKey++ }, label, currency)

    private fun loadDetails() {
        val destination = route ?: return
        val id = destination.transactionId ?: return
        if (!destination.validScope || !destination.validSelection || !ready) return
        if (destination.history && history.status == HistoryStatus.Restricted) {
            if (current.details.status == DetailStatus.Loading) {
                publish(details = TransactionDetailsUiState(DetailStatus.Restricted))
            }
            return
        }
        val data = dataset
        val version = ++selection
        publish(details = TransactionDetailsUiState(DetailStatus.Loading))
        val next = viewModelScope.launch(start = CoroutineStart.LAZY) {
            val owner = coroutineContext.job
            fun valid() = data == dataset && version == selection && lookup === owner && route == destination
            if (!authorized() || !valid()) return@launch
            val found = accounts.getAccount(id.accountId)
            if (!authorized() || !valid()) return@launch
            if (found is Failure) return@launch detailError(found, accountMissing = true)
            val account = (found as Success).value
            if (account.id != id.accountId || active?.owns(account) != true) return@launch detailError(Failure.Forbidden)
            val result = transactions.getTransaction(id)
            if (!authorized() || !valid()) return@launch
            lookup = null
            when (result) {
                is Failure -> detailError(result)
                is Success -> {
                    val entry = result.value
                    if (entry.id != id) return@launch detailError(Failure.Forbidden)
                    val key = rowKeys.getOrPut(entry.id) { nextKey++ }
                    val item = HistoryItem(entry.toRow(key), account.option())
                    publish(details = TransactionDetailsUiState(DetailStatus.Ready, item))
                }
            }
        }
        lookup = next
        next.start()
    }

    private fun detailError(failure: Failure, accountMissing: Boolean = false) {
        lookup = null
        if (failure == Failure.Unauthorized) return deactivate()
        if (failure.denied) {
            denyAccess(failure)
            // Refresh an otherwise accessible list without widening its scope or retrying the selection.
            if (failure == Failure.NotFound && route?.history == true &&
                (!accountMissing || (route?.fixed == false && narrowed == null))
            ) changeQuery(history)
        } else publish(details = TransactionDetailsUiState(DetailStatus.Unavailable))
    }

    private fun stopDetails() {
        selection++
        lookup?.cancel()
        lookup = null
    }

    private fun discardResults() {
        page?.cancel()
        page = null
        cursor = null
        query = null
        ids.clear()
        rowKeys.clear()
        last = null
    }

    private fun clearPages() {
        queryVersion++
        typing?.cancel()
        typing = null
        discardResults()
    }

    private fun stopObservation() {
        ready = false
        observation?.cancel()
        observation = null
    }

    fun deactivate() {
        if (active == null) return
        active = null
        route = null
        stopObservation()
        stopDetails()
        clearPages()
        members = emptyMap()
        accountKeys.clear()
        narrowed = null
        anchor = 0 to 0
        mutableState.value = TransactionsUiState(
            TransactionHistoryUiState(status = HistoryStatus.Invalidated),
            TransactionDetailsUiState(DetailStatus.Invalidated),
        )
        watcher.cancel()
    }

    override fun onCleared() = deactivate()
}

private val Failure.denied get() = this == Failure.NotFound || this == Failure.Forbidden || this == Failure.NotConfigured
private val Failure.transient get() = this == Failure.Timeout || this == Failure.Offline ||
    this == Failure.RateLimited || this == Failure.Unavailable
