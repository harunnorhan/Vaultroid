package io.github.harunnorhan.vaultroid.banking

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavBackStackEntry
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountRepository
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionRepository
import io.github.harunnorhan.vaultroid.feature.auth.DemoSession
import io.github.harunnorhan.vaultroid.feature.auth.DemoSessionReader
import io.github.harunnorhan.vaultroid.feature.home.HomeGrant
import io.github.harunnorhan.vaultroid.feature.home.HomeViewModel
import javax.inject.Inject

internal class HomeViewModelFactory @Inject constructor(
    private val accounts: AccountRepository,
    private val transactions: TransactionRepository,
    private val reader: DemoSessionReader,
) {
    fun get(entry: NavBackStackEntry, session: DemoSession): HomeViewModel {
        val factory = viewModelFactory {
            initializer { HomeViewModel(accounts, transactions, grantFor(session)) }
        }
        return ViewModelProvider(entry, factory)[HomeViewModel::class]
    }

    // Pin the grant that opened this stack, even if the same identity signs in again.
    private fun grantFor(session: DemoSession) = object : HomeGrant {
        override fun isActive() = reader.capture() === session
        override suspend fun isCurrent() = reader.isCurrent(session) && isActive()
        override suspend fun awaitInvalidation() = reader.awaitInvalidation(session)
    }
}
