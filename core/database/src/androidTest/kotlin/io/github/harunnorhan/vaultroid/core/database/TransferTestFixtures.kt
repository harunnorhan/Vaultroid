package io.github.harunnorhan.vaultroid.core.database

import androidx.test.platform.app.InstrumentationRegistry
import io.github.harunnorhan.vaultroid.core.database.demo.DemoBankingFixtures
import io.github.harunnorhan.vaultroid.core.database.demo.DemoDataInitializer
import io.github.harunnorhan.vaultroid.core.database.mapper.toDomain
import io.github.harunnorhan.vaultroid.core.database.repository.RoomTransferRepository
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult
import io.github.harunnorhan.vaultroid.core.domain.banking.ConfirmationMode
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode.TRY
import io.github.harunnorhan.vaultroid.core.domain.banking.Money
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferCommand
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferOperation
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferOperationId
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferRepository
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

internal class LedgerGrant(
    override val ownerId: String = "demo-reviewer",
    override val provider: String = "demo",
) : BankingSessionAccess.WriteGrant {
    @Volatile var current = true
    val ended = CompletableDeferred<Unit>()
    var admission: suspend () -> Boolean = { true }
    override suspend fun isCurrent() = current && !ended.isCompleted
    override suspend fun awaitInvalidation() = ended.await()
    override suspend fun canWrite() = admission()
}

internal class TransferFixture {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val name = "transfer-${UUID.randomUUID()}.db"
    var db = VaultroidDatabase.open(context, name)
    val grant = LedgerGrant()
    val owner = grant.ownerId
    val provider = grant.provider
    val seed = DemoBankingFixtures(owner)
    val from = seed.accounts.first().id
    val to = seed.accounts[1].id
    val sql get() = db.openHelper.writableDatabase

    fun reopen() {
        db.close()
        db = VaultroidDatabase.open(context, name)
    }

    fun command(amount: Long = 25_000) = TransferCommand(TransferOperationId.random(), from, to, Money(amount, TRY))

    fun repository(access: LedgerGrant = grant, database: VaultroidDatabase = db): TransferRepository =
        RoomTransferRepository(BankingWriteGuard(access)) { database }

    suspend fun accounts() = db.accounts().list(provider, owner).map { it.toDomain() }.associateBy { it.id }

    suspend fun history() = db.transactions().let { dao ->
        db.accounts().list(provider, owner).flatMap {
            dao.snapshot(provider, owner, it.bankId, it.accountId, 100)
        }.mapNotNull { it.transaction?.toDomain() }
    }

    suspend fun execute(
        command: TransferCommand,
        mode: ConfirmationMode = ConfirmationMode.New,
    ) = repository().confirm(command, mode).verified() as TransferOperation
}

internal fun <T> BankingResult<T>.verified(): T = when (this) {
    is BankingResult.Success -> value
    is BankingResult.Failure -> error("Expected verified result, received ${name}")
}

internal fun ledgerTest(block: suspend TransferFixture.() -> Unit) = runBlocking {
    val fixture = TransferFixture()
    try {
        withTimeout(30_000) {
            DemoDataInitializer(fixture.db).initialize(fixture.grant)
            fixture.block()
        }
    } finally {
        fixture.db.close()
    }
}
