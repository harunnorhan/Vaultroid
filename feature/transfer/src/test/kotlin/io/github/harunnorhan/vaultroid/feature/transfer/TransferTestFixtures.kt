package io.github.harunnorhan.vaultroid.feature.transfer

import io.github.harunnorhan.vaultroid.core.domain.banking.Account
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountId
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountRepository
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Success
import io.github.harunnorhan.vaultroid.core.domain.banking.ConfirmationMode
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode.TRY
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode.USD
import io.github.harunnorhan.vaultroid.core.domain.banking.Money
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferCommand
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferDecision
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferOperation
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferOperationId
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferReceipt
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferRepository
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferStatus
import io.github.harunnorhan.vaultroid.core.financialui.FinancialGrant
import java.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow

internal class TransferTestFixtures : FinancialGrant, AccountRepository, TransferRepository {
    val source = Account(AccountId("a", "1"), "demo", "First", TRY, Money(15_000, TRY), Money(14_900, TRY), Instant.EPOCH)
    val destination = source.copy(id = AccountId("b", "1"), label = "Second", availableBalance = null)
    val other = source.copy(
        id = AccountId("a", "2"), label = "Reserve", currency = USD, bookedBalance = Money(10, USD),
        availableBalance = Money(10, USD),
    )
    val data = MutableStateFlow<BankingResult<List<Account>>>(Success(listOf(source, destination, other)))
    val invalidation = CompletableDeferred<Unit>()
    var current = true
    val sent = mutableListOf<Pair<TransferCommand, ConfirmationMode>>()
    val rows = mutableListOf<TransferOperation>()
    val requests = mutableListOf<TransferOperationId>()
    var write: suspend (TransferCommand) -> BankingResult<TransferDecision> = { Success(success(it)) }
    var observers = 0

    override fun owns(account: Account) = account.ownerId == "demo"
    override fun isActive() = !invalidation.isCompleted
    override suspend fun isCurrent() = isActive() && current
    override suspend fun awaitInvalidation() = invalidation.await()

    override fun observeAccounts() = flow {
        observers++
        try {
            coroutineScope { data.collect { emit(it) } }
        } finally {
            observers--
        }
    }
    override suspend fun getAccount(id: AccountId): Nothing = error("Unexpected lookup")

    fun request() = TransferCommand(TransferOperationId.random(), source.id, destination.id, Money(10_025, TRY))

    fun success(command: TransferCommand): TransferOperation {
        val at = Instant.ofEpochSecond(2, 45)
        val receipt = TransferReceipt(
            command, source.label, destination.label, Money.zero(TRY), at, command.debitId, command.creditId,
        )
        return TransferOperation(command, Instant.EPOCH, TransferStatus.Succeeded, at, receipt = receipt)
    }

    override suspend fun confirm(command: TransferCommand, mode: ConfirmationMode): BankingResult<TransferDecision> {
        sent += command to mode
        return write(command)
    }

    override suspend fun operation(id: TransferOperationId): BankingResult<TransferOperation> {
        requests += id
        return rows.singleOrNull { it.command.operationId == id }?.let { Success(it) }
            ?: BankingResult.Failure.NotFound
    }

    override suspend fun operations(
        after: TransferOperationId?,
        limit: Int,
    ): BankingResult<List<TransferOperation>> {
        check(limit in 1..50)
        val start = if (after == null) 0 else rows.indexOfFirst { it.command.operationId == after } + 1
        return Success(rows.drop(start).take(limit))
    }
}
