package io.github.harunnorhan.vaultroid.banking

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.components.ActivityRetainedComponent
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.android.scopes.ActivityRetainedScoped
import dagger.hilt.components.SingletonComponent
import io.github.harunnorhan.vaultroid.core.database.DemoBankingStore
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountRepository
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionRepository
import io.github.harunnorhan.vaultroid.feature.auth.DemoSessionReader
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal object BankingStorageModule {
    @Provides
    @Singleton
    fun store(@ApplicationContext context: Context): DemoBankingStore = DemoBankingStore(context)
}

@Module
@InstallIn(ActivityRetainedComponent::class)
internal object BankingModule {
    @Provides
    @ActivityRetainedScoped
    fun consumer() = BankingConsumer()

    @Provides
    @ActivityRetainedScoped
    fun reader(store: DemoBankingStore, consumer: BankingConsumer) = DemoSessionReader(
        onGranted = { store.onGranted(it, consumer) },
        onReleased = { identity, logout -> store.onReleased(identity, consumer, logout) },
    )

    @Provides
    @ActivityRetainedScoped
    fun accounts(store: DemoBankingStore, access: DemoBankingSessionAccess): AccountRepository =
        store.accounts(access)

    @Provides
    @ActivityRetainedScoped
    fun transactions(store: DemoBankingStore, access: DemoBankingSessionAccess): TransactionRepository =
        store.transactions(access)
}
