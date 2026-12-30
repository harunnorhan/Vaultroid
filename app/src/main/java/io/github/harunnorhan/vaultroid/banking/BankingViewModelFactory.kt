package io.github.harunnorhan.vaultroid.banking

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.harunnorhan.vaultroid.core.domain.banking.Account
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountRepository
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionRepository
import io.github.harunnorhan.vaultroid.core.financialui.FinancialGrant
import io.github.harunnorhan.vaultroid.feature.accounts.AccountsViewModel
import io.github.harunnorhan.vaultroid.feature.auth.DemoSession
import io.github.harunnorhan.vaultroid.feature.auth.DemoSessionReader
import io.github.harunnorhan.vaultroid.feature.home.HomeViewModel
import io.github.harunnorhan.vaultroid.feature.transactions.TransactionsViewModel
import javax.inject.Inject

internal class BankingViewModelFactory @Inject constructor(
    private val accounts: AccountRepository,
    private val transactions: TransactionRepository,
    private val reader: DemoSessionReader,
) {
    fun forGrant(session: DemoSession): ViewModelProvider.Factory {
        // Pin the original object, including across same-owner reauthentication.
        val grant = object : FinancialGrant {
            override fun isActive() = reader.capture() === session
            override suspend fun isCurrent() = reader.isCurrent(session) && isActive()
            override suspend fun awaitInvalidation() = reader.awaitInvalidation(session)
            override fun owns(account: Account) = account.ownerId == session.identity.subjectId
        }
        return viewModelFactory {
            initializer { HomeViewModel(accounts, transactions, grant) }
            initializer { AccountsViewModel(accounts, transactions, grant) }
            initializer { TransactionsViewModel(accounts, transactions, grant) }
            initializer { AmountVisibilityViewModel(grant) }
        }
    }
}
