package io.github.harunnorhan.vaultroid.feature.transfer

import io.github.harunnorhan.vaultroid.core.domain.banking.AccountId
import io.github.harunnorhan.vaultroid.core.domain.banking.Money
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferFailure
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferOperationId
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferStatus
import io.github.harunnorhan.vaultroid.core.financialui.AccountRow
import java.time.Instant
import java.util.Locale

sealed interface TransferDestination {
    data object Draft : TransferDestination
    data class FromAccount(val id: AccountId?) : TransferDestination
    data object Review : TransferDestination
    data class Result(val id: TransferOperationId?) : TransferDestination
    data object Activity : TransferDestination
    data class Recovery(val id: TransferOperationId?) : TransferDestination
    data class Receipt(val id: TransferOperationId?) : TransferDestination
}

data class TransferSummary(val source: String, val destination: String, val amount: Money, val fee: Money) {
    override fun toString() = "TransferSummary(redacted)"
}

data class TransferItem(val key: Long, val amount: Money, val createdAt: Instant, val status: TransferStatus) {
    override fun toString() = "TransferItem(redacted)"
}

sealed interface TransferUiState {
    data object Loading : TransferUiState
    data object Unavailable : TransferUiState
    data object Invalidated : TransferUiState
    data object Missing : TransferUiState

    data class Draft(
        val sources: List<AccountRow>,
        val source: AccountRow? = null,
        val destinations: List<AccountRow> = emptyList(),
        val destination: AccountRow? = null,
        val digits: String = "",
        val problem: TransferFailure? = null,
        val ready: Boolean = false,
    ) : TransferUiState {
        override fun toString() = "Draft(redacted)"
    }

    data class Review(
        val summary: TransferSummary,
        val prepared: Boolean,
        val revision: Long,
        val problem: TransferFailure? = null,
    ) : TransferUiState {
        override fun toString() = "Review(redacted)"
    }

    data object Submitting : TransferUiState
    data object Uncertain : TransferUiState
    data object Prepared : TransferUiState

    data class Success(val amount: Money) : TransferUiState {
        override fun toString() = "Success(redacted)"
    }

    data class Rejected(val reason: TransferFailure) : TransferUiState

    data class Receipt(
        val summary: TransferSummary,
        val completedAt: Instant,
        val reference: String,
    ) : TransferUiState {
        override fun toString() = "Receipt(redacted)"
    }

    data class Activity(
        val items: List<TransferItem>,
        val previous: Boolean,
        val more: Boolean,
    ) : TransferUiState {
        override fun toString() = "Activity(redacted)"
    }
}

sealed interface TransferAction {
    data object Back : TransferAction
    data object Done : TransferAction
    data object Toggle : TransferAction
    data class SelectSource(val key: Long?) : TransferAction
    data class SelectDestination(val key: Long?) : TransferAction
    data class Input(val character: Char, val locale: Locale) : TransferAction {
        override fun toString() = "Input(redacted)"
    }
    data object Delete : TransferAction
    data object Review : TransferAction
    data object Confirm : TransferAction
    data object Receipt : TransferAction
    data object Activity : TransferAction
    data object Next : TransferAction
    data object Previous : TransferAction
    data class SelectOperation(val key: Long) : TransferAction
    data object OpenPrepared : TransferAction
    data object Retry : TransferAction
}
