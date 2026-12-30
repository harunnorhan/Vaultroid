package io.github.harunnorhan.vaultroid.feature.transfer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.harunnorhan.vaultroid.core.domain.banking.Account
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountId
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountRepository
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Failure
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Success
import io.github.harunnorhan.vaultroid.core.domain.banking.ConfirmationMode
import io.github.harunnorhan.vaultroid.core.domain.banking.Money
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferCommand
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferDecision
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferFailure
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferOperation
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferOperationId
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferRepository
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferRules
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferStatus
import io.github.harunnorhan.vaultroid.core.financialui.FinancialGrant
import io.github.harunnorhan.vaultroid.core.financialui.toRow
import java.util.Collections
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.launch

/** Scoped to one visit to the protected graph. No editor or confirmation data enters saved state. */
class TransferViewModel(
    private val accounts: AccountRepository,
    private val transfers: TransferRepository,
    grant: FinancialGrant,
) : ViewModel() {
    private val mutableState = MutableStateFlow<TransferUiState>(TransferUiState.Loading)
    val state = mutableState.asStateFlow()
    private var live: FinancialGrant? = grant
    private var route: TransferDestination? = null
    private var work: Job? = null
    private var sequence = 0L
    private var members = emptyMap<Long, Account>()
    private var source: AccountId? = null
    private var destination: AccountId? = null
    private var editor = TransferAmountInput()
    private var command: TransferCommand? = null
    private var submitted: TransferOperationId? = null
    private var detail: TransferOperationId? = null
    private val cursors = mutableListOf<TransferOperationId>()
    private var rowIds = emptyMap<Long, TransferOperationId>()
    private val watcher = viewModelScope.launch(start = CoroutineStart.LAZY) {
        grant.awaitInvalidation()
        deactivate()
    }

    init {
        watcher.start()
    }

    internal fun canRender(destination: TransferDestination, snapshot: TransferUiState) =
        live?.isActive() == true && route == destination && state.value === snapshot

    private suspend fun current(owner: Job? = null): Boolean {
        val context = currentCoroutineContext()
        context.ensureActive()
        val grant = live ?: return false
        if (!grant.isCurrent() || !grant.isActive()) deactivate()
        context.ensureActive()
        return live === grant && work === (owner ?: context.job)
    }

    private fun start(block: suspend () -> Unit) {
        val previous = work
        val next = viewModelScope.launch(start = CoroutineStart.LAZY) {
            if (current()) block()
        }
        work = next
        previous?.cancel()
        next.start()
    }

    /** Called synchronously by the navigation owner, including restoration. Never initiates a write. */
    fun show(destination: TransferDestination) {
        if (live?.isActive() != true) return deactivate()
        if (route == destination) return
        val initial = route == null
        route = destination
        if (initial && destination is TransferDestination.FromAccount) source = destination.id
        if (destination is TransferDestination.Result && submitted != null && destination.id == submitted) {
            // Confirmation already owns the work, even if the local database returned immediately.
            submitted = null
            return
        }
        if (destination == TransferDestination.Review && command != null && state.value is TransferUiState.Review) return
        load(destination)
    }

    private fun load(target: TransferDestination) {
        command = null
        submitted = null
        detail = null
        rowIds = emptyMap()
        members = emptyMap()
        mutableState.value = TransferUiState.Loading
        start {
            when (target) {
                TransferDestination.Draft -> observeDraft()
                is TransferDestination.FromAccount -> {
                    if (target.id == null) missing() else observeDraft()
                }
                TransferDestination.Review -> missing() // Restored without a reviewed command.
                is TransferDestination.Receipt -> lookup(target.id, receipt = true)
                is TransferDestination.Result -> lookup(target.id)
                is TransferDestination.Recovery -> lookup(target.id, recover = true)
                TransferDestination.Activity -> history()
            }
        }
    }

    private fun missing() {
        mutableState.value = TransferUiState.Missing
    }

    private fun readError(failure: Failure) {
        when (failure) {
            Failure.Unauthorized -> deactivate()
            Failure.NotFound, Failure.InvalidData, Failure.Forbidden, Failure.NotConfigured -> missing()
            else -> mutableState.value = TransferUiState.Unavailable
        }
    }

    private fun verified(data: List<Account>): Boolean =
        data.all { live?.owns(it) == true } && data.distinctBy { it.id }.size == data.size

    private suspend fun observeDraft() {
        // The guard may emit from its own coroutineScope. Compare the original observation owner.
        val observer = currentCoroutineContext().job
        accounts.observeAccounts().collect { result ->
            if (!current(observer)) return@collect
            when (result) {
                is Failure -> {
                    members = emptyMap()
                    readError(result)
                }
                is Success -> {
                    if (!verified(result.value)) {
                        members = emptyMap()
                        return@collect missing()
                    }
                    members = result.value.associateBy { sequence++ }
                    publishDraft()
                }
            }
        }
    }

    private fun Account.sourceProblem() = when {
        availableBalance == null -> TransferFailure.UnknownAvailableBalance
        bookedBalance.minorUnits <= 0 -> TransferFailure.InsufficientBookedFunds
        requireNotNull(availableBalance).minorUnits <= 0L ->
            TransferFailure.InsufficientAvailableFunds
        else -> null
    }

    private fun member(id: AccountId?) = members.entries.singleOrNull { it.value.id == id }

    private fun publishDraft() {
        val from = member(source)
        val to = member(destination)
        val account = from?.value
        val available = members.filterValues { it.sourceProblem() == null }.map { (key, row) -> row.toRow(key) }
        val candidates = members.filterValues {
            account != null && account.sourceProblem() == null && it.id != source && it.currency == account.currency
        }.map { (key, row) -> row.toRow(key) }
        val amount = account?.let { editor.amount(it.currency) }
        val issue = when {
            source != null && from == null -> TransferFailure.MissingAccount
            account == null -> null
            account.sourceProblem() != null -> account.sourceProblem()
            destination == null -> null
            to == null -> TransferFailure.MissingAccount
            editor.error != null -> editor.error
            editor.digits.isEmpty() || editor.digits.endsWith('.') -> null
            amount == null -> TransferFailure.ArithmeticOverflow
            else -> TransferRules.validate(account, to.value, amount)
        }
        mutableState.value = TransferUiState.Draft(
            sources = Collections.unmodifiableList(available),
            source = from?.value?.toRow(from.key),
            destinations = Collections.unmodifiableList(candidates),
            destination = to?.value?.toRow(to.key),
            digits = editor.digits,
            problem = issue,
            ready = issue == null && amount != null && to != null,
        )
    }

    internal fun edit(action: TransferAction, snapshot: TransferUiState.Draft) {
        if (state.value !== snapshot || live?.isActive() != true) return
        when (action) {
            is TransferAction.SelectSource -> {
                if (action.key != null && snapshot.sources.none { it.key == action.key }) return
                source = members[action.key]?.id
                destination = null
                editor = TransferAmountInput()
            }
            is TransferAction.SelectDestination -> {
                if (action.key != null && snapshot.destinations.none { it.key == action.key }) return
                destination = members[action.key]?.id
                editor = TransferAmountInput()
            }
            is TransferAction.Input -> {
                val currency = snapshot.source?.booked?.currency ?: return
                if (snapshot.destination == null) return
                editor = editor.append(action.character, action.locale, currency)
            }
            TransferAction.Delete -> editor = editor.delete()
            else -> return
        }
        publishDraft()
    }

    internal fun review(snapshot: TransferUiState.Draft): Boolean {
        if (state.value !== snapshot || live?.isActive() != true || !snapshot.ready) return false
        val from = member(source)?.value ?: return false
        val to = member(destination)?.value ?: return false
        val amount = editor.amount(from.currency) ?: return false
        if (TransferRules.validate(from, to, amount) != null) return false
        work?.cancel()
        work = null
        val request = TransferCommand(TransferOperationId.random(), from.id, to.id, amount)
        setReview(request, from, to, false)
        return true
    }

    private fun setReview(request: TransferCommand, from: Account, to: Account, prepared: Boolean) {
        command = request
        val amount = request.amount
        mutableState.value = TransferUiState.Review(
            TransferSummary(from.label, to.label, amount, Money.zero(amount.currency)),
            prepared, sequence++, TransferRules.validate(from, to, amount),
        )
    }

    internal fun invalidateConfirmation() {
        val review = state.value as? TransferUiState.Review ?: return
        mutableState.value = review.copy(revision = sequence++)
    }

    /** Only the explicit tap on the current, visible review can consume this immutable command. */
    internal fun confirm(snapshot: TransferUiState.Review, visible: Boolean): TransferOperationId? {
        if (!visible || live?.isActive() != true || state.value !== snapshot || snapshot.problem != null) return null
        val request = command ?: return null
        val mode = if (snapshot.prepared) ConfirmationMode.ResumePrepared else ConfirmationMode.New
        if (snapshot.prepared && route != TransferDestination.Recovery(request.operationId)) return null
        if (!snapshot.prepared && route != TransferDestination.Review) return null
        command = null
        submitted = request.operationId
        detail = request.operationId
        members = emptyMap()
        editor = TransferAmountInput()
        mutableState.value = TransferUiState.Submitting
        start {
            try {
                val result = transfers.confirm(request, mode)
                if (current()) decide(request, result)
            } catch (cancelled: CancellationException) {
                // The writer may already have committed. A still-live owner must reconcile the ID.
                val attempt = currentCoroutineContext().job
                viewModelScope.launch {
                    if (work === attempt && live?.isCurrent() == true && live?.isActive() == true &&
                        work === attempt && state.value == TransferUiState.Submitting
                    ) mutableState.value = TransferUiState.Uncertain
                }
                throw cancelled
            }
        }
        return request.operationId
    }

    private fun decide(request: TransferCommand, result: BankingResult<TransferDecision>) {
        if (result == Failure.Unauthorized) return deactivate()
        if (result !is Success) {
            mutableState.value = TransferUiState.Uncertain
            return
        }
        when (val decision = result.value) {
            is TransferOperation -> {
                if (decision.command != request) return missing()
                outcome(decision)
            }
            TransferFailure.StorageFailure, TransferFailure.UncertainOutcome ->
                mutableState.value = TransferUiState.Uncertain
            is TransferFailure -> mutableState.value = TransferUiState.Rejected(decision)
        }
    }

    private fun outcome(operation: TransferOperation) {
        mutableState.value = when (operation.status) {
            TransferStatus.Prepared -> TransferUiState.Prepared
            TransferStatus.Succeeded -> TransferUiState.Success(requireNotNull(operation.receipt).command.amount)
            TransferStatus.Rejected -> TransferUiState.Rejected(requireNotNull(operation.failure))
        }
    }

    private suspend fun lookup(id: TransferOperationId?, receipt: Boolean = false, recover: Boolean = false) {
        if (id == null) return missing()
        val result = transfers.operation(id)
        if (!current()) return
        if (result is Failure) {
            if (!receipt && !recover && result !in setOf(Failure.Unauthorized, Failure.Forbidden, Failure.InvalidData)) {
                mutableState.value = TransferUiState.Uncertain
            } else readError(result)
            return
        }
        val record = (result as Success).value
        if (record.command.operationId != id) return missing()
        detail = id
        when {
            receipt -> {
                val verified = record.receipt ?: return missing()
                mutableState.value = TransferUiState.Receipt(
                    TransferSummary(verified.sourceLabel, verified.destinationLabel, verified.command.amount, verified.fee),
                    verified.completedAt, id.value,
                )
            }
            recover && record.status == TransferStatus.Prepared -> {
                val snapshot = accounts.observeAccounts().first()
                if (!current()) return
                if (snapshot is Failure) return readError(snapshot)
                val rows = (snapshot as Success).value
                if (!verified(rows)) return missing()
                val from = rows.singleOrNull { it.id == record.command.source } ?: return missing()
                val to = rows.singleOrNull { it.id == record.command.destination } ?: return missing()
                setReview(record.command, from, to, true)
            }
            else -> outcome(record)
        }
    }

    private suspend fun history() {
        val result = transfers.operations(cursors.lastOrNull(), PAGE_SIZE + 1)
        if (!current()) return
        if (result is Failure) return readError(result)
        val rows = (result as Success).value
        if (rows.size > PAGE_SIZE + 1 || rows.distinctBy { it.command.operationId }.size != rows.size) return missing()
        val page = rows.take(PAGE_SIZE).associateBy { sequence++ }
        rowIds = page.mapValues { it.value.command.operationId }
        val items = page.map { (key, record) ->
            TransferItem(key, record.command.amount, record.createdAt, record.status)
        }
        mutableState.value = TransferUiState.Activity(
            Collections.unmodifiableList(items), cursors.isNotEmpty(), rows.size > PAGE_SIZE,
        )
    }

    internal fun operationId(key: Long? = null) = if (key == null) detail else rowIds[key]

    internal fun page(next: Boolean) {
        val list = state.value as? TransferUiState.Activity ?: return
        if (next && list.more) {
            cursors += rowIds[list.items.last().key] ?: return
        } else if (!next && list.previous) {
            cursors.removeAt(cursors.lastIndex)
        } else return
        load(TransferDestination.Activity)
    }

    internal fun retry() {
        if (state.value == TransferUiState.Unavailable || state.value == TransferUiState.Uncertain) {
            route?.let(::load)
        }
    }

    fun deactivate() {
        live = null
        route = null
        work?.cancel()
        work = null
        watcher.cancel()
        members = emptyMap()
        source = null
        destination = null
        command = null
        submitted = null
        detail = null
        cursors.clear()
        rowIds = emptyMap()
        editor = TransferAmountInput()
        mutableState.value = TransferUiState.Invalidated
    }

    override fun onCleared() = deactivate()

    private companion object {
        const val PAGE_SIZE = 20
    }
}
