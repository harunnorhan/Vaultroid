package io.github.harunnorhan.vaultroid.banking

import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.components.ActivityComponent
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountRepository
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionRepository

@EntryPoint
@InstallIn(ActivityComponent::class)
interface BankingTestEntryPoint {
    fun accounts(): AccountRepository
    fun transactions(): TransactionRepository
}
