package io.github.harunnorhan.vaultroid.feature.home

import io.github.harunnorhan.vaultroid.core.domain.banking.Account
import io.github.harunnorhan.vaultroid.core.domain.banking.Money
import io.github.harunnorhan.vaultroid.core.domain.banking.Transaction
import java.util.Collections

internal const val RECENT_LIMIT = 5

// Extend the per-account repository ordering to a total order without normalizing opaque IDs.
private val recentOrder = compareByDescending<Transaction> { it.bookedAt }
    .thenBy { it.id.value }
    .thenBy { it.id.accountId.bankId }
    .thenBy { it.id.accountId.value }

internal fun recentTransactions(candidates: List<Transaction>): List<Transaction> =
    candidates.sortedWith(recentOrder).take(RECENT_LIMIT)

internal fun Transaction.toRow(key: Long) = TransactionRow(
    key = key,
    amount = amount,
    category = category,
    status = status,
    merchant = merchant?.takeUnless { it.isBlank() },
    bookedAt = bookedAt,
    direction = direction,
)

internal fun Account.toRow(key: Long) = AccountRow(key, label, bookedBalance, availableBalance)

/** Keep the first account's currency first, independently of its value. */
internal fun bookedTotals(accounts: List<Account>): List<BalanceTotal> {
    val totals = accounts.groupBy { it.currency }.map { (currency, group) ->
        val amount = try {
            group.fold(Money.zero(currency)) { total, account -> total + account.bookedBalance }
        } catch (_: ArithmeticException) {
            // A later negative balance can bring an intermediate overflow back into range.
            val exact = group.sumOf { it.bookedBalance.toDecimal() }
            try {
                Money.fromDecimal(exact, currency)
            } catch (_: ArithmeticException) {
                null
            }
        }
        BalanceTotal(currency, amount)
    }
    return Collections.unmodifiableList(totals)
}
