package io.github.harunnorhan.vaultroid.feature.accounts

import io.github.harunnorhan.vaultroid.core.domain.banking.Account
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountId
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode
import io.github.harunnorhan.vaultroid.core.domain.banking.Transaction
import io.github.harunnorhan.vaultroid.core.financialui.bookedTotals
import io.github.harunnorhan.vaultroid.core.financialui.toRow
import java.util.Collections

internal const val PREVIEW_LIMIT = 5

internal fun accountList(
    accounts: Collection<Account>,
    emphasized: CurrencyCode?,
    keyFor: (AccountId) -> Long,
): AccountListUiState {
    val ordered = accounts.sortedWith(compareBy({ it.id.bankId }, { it.id.value }))
    return AccountListUiState(
        status = AccountsStatus.Ready,
        accounts = Collections.unmodifiableList(ordered.map { it.toRow(keyFor(it.id)) }),
        totals = bookedTotals(ordered),
        emphasized = emphasized?.takeIf { code -> ordered.any { it.currency == code } },
    )
}

// The repository orders by full Instant, then opaque ID, before applying the limit.
internal fun List<Transaction>.isValidPreview(id: AccountId): Boolean =
    size <= PREVIEW_LIMIT && all { it.id.accountId == id } && map { it.id }.toSet().size == size
