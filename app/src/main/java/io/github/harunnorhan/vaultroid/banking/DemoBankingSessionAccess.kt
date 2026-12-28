package io.github.harunnorhan.vaultroid.banking

import dagger.hilt.android.scopes.ActivityRetainedScoped
import io.github.harunnorhan.vaultroid.core.database.BankingSessionAccess
import io.github.harunnorhan.vaultroid.core.database.DemoBankingStore
import io.github.harunnorhan.vaultroid.feature.auth.DemoSessionReader
import javax.inject.Inject

@ActivityRetainedScoped
internal class DemoBankingSessionAccess @Inject constructor(
    private val reader: DemoSessionReader,
) : BankingSessionAccess {
    override fun capture(): BankingSessionAccess.Grant? {
        val session = reader.capture() ?: return null
        return object : BankingSessionAccess.Grant {
            override val provider = DemoBankingStore.PROVIDER
            override val ownerId = session.identity.subjectId

            override suspend fun isCurrent(): Boolean = reader.isCurrent(session) && reader.capture() === session
            override suspend fun awaitInvalidation() = reader.awaitInvalidation(session)
        }
    }
}
