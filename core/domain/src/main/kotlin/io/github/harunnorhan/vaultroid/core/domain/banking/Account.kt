package io.github.harunnorhan.vaultroid.core.domain.banking

import java.time.Instant

/** Both parts are opaque and scoped to the active provider. */
data class AccountId(
    val bankId: String,
    val value: String,
) {
    init {
        require(bankId.isNotBlank()) { "Bank ID must be nonblank" }
        require(value.isNotBlank()) { "Account ID must be nonblank" }
    }

    override fun toString(): String = "AccountId(redacted)"
}

/**
 * A provider snapshot. Both balances are authoritative and may be negative.
 * A null [availableBalance] means the provider did not supply one.
 */
data class Account(
    val id: AccountId,
    val ownerId: String,
    val label: String,
    val currency: CurrencyCode,
    val bookedBalance: Money,
    val availableBalance: Money?,
    val updatedAt: Instant,
) {
    init {
        require(ownerId.isNotBlank()) { "Owner ID must be nonblank" }
        require(label.isNotBlank()) { "Account label must be nonblank" }
        require(bookedBalance.currency == currency) { "Booked balance must use the account currency" }
        require(availableBalance == null || availableBalance.currency == currency) {
            "Available balance must use the account currency"
        }
    }

    override fun toString(): String = "Account(redacted)"
}
