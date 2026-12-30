package io.github.harunnorhan.vaultroid.banking

import dagger.hilt.android.scopes.ActivityRetainedScoped
import io.github.harunnorhan.vaultroid.core.database.BankingSessionAccess
import io.github.harunnorhan.vaultroid.core.database.DemoBankingStore
import io.github.harunnorhan.vaultroid.feature.auth.DemoSession
import io.github.harunnorhan.vaultroid.feature.auth.DemoSessionReader
import javax.inject.Inject

internal class BankingConsumer

@ActivityRetainedScoped
internal class DemoBankingSessionAccess @Inject constructor(
    private val reader: DemoSessionReader,
    private val consumer: BankingConsumer,
) : BankingSessionAccess {
    override fun capture() = reader.capture()?.let(::pin)

    fun pin(session: DemoSession) = object : BankingSessionAccess.WriteGrant {
        override val provider = DemoBankingStore.PROVIDER
        override val ownerId = session.identity.subjectId
        override val consumer = this@DemoBankingSessionAccess.consumer

        override suspend fun isCurrent() = reader.isCurrent(session) && reader.capture() === session
        override suspend fun canWrite() = reader.canWrite(session)
        override suspend fun awaitInvalidation() = reader.awaitInvalidation(session)
    }
}
