package io.github.harunnorhan.vaultroid.core.domain.banking

import java.util.Collections

/** Membership, balances and requested per-account windows from one ledger snapshot. */
class BankingPreview(
    accounts: List<Account>,
    histories: Map<AccountId, BankingResult<List<Transaction>>>,
) {
    val accounts: List<Account> = Collections.unmodifiableList(accounts.toList())
    val histories: Map<AccountId, BankingResult<List<Transaction>>> =
        Collections.unmodifiableMap(histories.mapValues { (_, result) ->
            when (result) {
                is BankingResult.Failure -> result
                is BankingResult.Success -> BankingResult.Success(Collections.unmodifiableList(result.value.toList()))
            }
        })

    override fun toString() = "BankingPreview(redacted)"
}
