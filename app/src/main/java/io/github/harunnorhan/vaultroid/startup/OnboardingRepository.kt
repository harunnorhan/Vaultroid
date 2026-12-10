package io.github.harunnorhan.vaultroid.startup

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first

internal interface OnboardingRepository {
    suspend fun isComplete(): Boolean
    suspend fun complete()
}

internal class OnboardingPreferences(private val dataStore: DataStore<Preferences>) : OnboardingRepository {
    override suspend fun isComplete(): Boolean = dataStore.data.first()[ONBOARDING_COMPLETED] ?: false

    override suspend fun complete() {
        dataStore.edit { it[ONBOARDING_COMPLETED] = true }
    }

    private companion object {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
    }
}

internal fun createOnboardingDataStore(
    file: File,
    scope: CoroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
): DataStore<Preferences> = PreferenceDataStoreFactory.create(
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
    scope = scope,
    produceFile = { file },
)

@Module
@InstallIn(SingletonComponent::class)
internal object OnboardingModule {
    @Provides
    @Singleton
    fun provideOnboardingRepository(@ApplicationContext context: Context): OnboardingRepository =
        OnboardingPreferences(createOnboardingDataStore(File(context.noBackupFilesDir, "onboarding.preferences_pb")))
}
