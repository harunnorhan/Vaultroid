package io.github.harunnorhan.vaultroid.core.domain.banking

/** Both accounts must already belong to the repository's authorized provider and owner. */
object TransferRules {
    fun validate(source: Account?, destination: Account?, amount: Money): TransferFailure? {
        if (source == null || destination == null) return TransferFailure.MissingAccount
        if (source.ownerId != destination.ownerId) return TransferFailure.UnauthorizedAccount
        if (source.id == destination.id) return TransferFailure.SameAccount
        if (source.currency != destination.currency || source.currency != amount.currency) {
            return TransferFailure.CurrencyMismatch
        }
        if (amount.minorUnits <= 0L) return TransferFailure.InvalidAmount
        val available = source.availableBalance ?: return TransferFailure.UnknownAvailableBalance
        if (source.bookedBalance < amount) return TransferFailure.InsufficientBookedFunds
        if (available < amount) return TransferFailure.InsufficientAvailableFunds
        // A positive debit bounded by both source balances cannot overflow.
        return try {
            destination.bookedBalance + amount
            destination.availableBalance?.plus(amount)
            null
        } catch (_: ArithmeticException) {
            TransferFailure.ArithmeticOverflow
        }
    }
}
