package io.github.harunnorhan.vaultroid.core.financialui

import io.github.harunnorhan.vaultroid.core.domain.banking.Account
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode
import io.github.harunnorhan.vaultroid.core.domain.banking.Money
import io.github.harunnorhan.vaultroid.core.domain.banking.Transaction
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionCategory
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionDirection
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionStatus
import java.time.Instant
import java.util.Collections

/** Row keys are grant-local ordinals. No provider identifiers enter the Compose saveable-state registry. */
data class AccountRow(val key: Long, val label: String, val booked: Money, val available: Money?) {
    override fun toString() = "AccountRow(redacted)"
}

/** Null when a sum overflows or its membership needs reconfirmation. */
data class BalanceTotal(val currency: CurrencyCode, val amount: Money?)

/** A history read may deny access before the next complete account snapshot arrives. */
fun List<BalanceTotal>.withoutAccount(removed: AccountRow, remaining: List<AccountRow>): List<BalanceTotal> {
    val currency = removed.booked.currency
    return Collections.unmodifiableList(mapNotNull { total ->
        when {
            total.currency != currency -> total
            remaining.any { it.booked.currency == currency } -> total.copy(amount = null)
            else -> null
        }
    })
}

data class TransactionRow(
    val key: Long,
    val amount: Money,
    val category: TransactionCategory,
    val status: TransactionStatus,
    val merchant: String?,
    val bookedAt: Instant?,
    val direction: TransactionDirection,
) {
    override fun toString() = "TransactionRow(redacted)"
}

fun Transaction.toRow(key: Long) = TransactionRow(
    key = key,
    amount = amount,
    category = category,
    status = status,
    merchant = merchant?.takeUnless { it.isBlank() },
    bookedAt = bookedAt,
    direction = direction,
)

fun Account.toRow(key: Long) = AccountRow(key, label, bookedBalance, availableBalance)

/** Keep the first account's currency first, independently of its value. */
fun bookedTotals(accounts: List<Account>): List<BalanceTotal> {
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
