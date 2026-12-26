package io.github.harunnorhan.vaultroid.auth

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.harunnorhan.vaultroid.core.data.auth.DemoAuthRepository
import io.github.harunnorhan.vaultroid.core.domain.auth.AuthRepository
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal object AuthModule {
    @Provides
    @Singleton
    fun provideAuthRepository(): AuthRepository = DemoAuthRepository()
}
