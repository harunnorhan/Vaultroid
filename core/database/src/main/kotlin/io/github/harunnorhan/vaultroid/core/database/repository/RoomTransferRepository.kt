package io.github.harunnorhan.vaultroid.core.database.repository

import androidx.room.withTransaction
import io.github.harunnorhan.vaultroid.core.database.BankingSessionAccess.WriteGrant
import io.github.harunnorhan.vaultroid.core.database.BankingWriteGuard
import io.github.harunnorhan.vaultroid.core.database.InvalidBankingData
import io.github.harunnorhan.vaultroid.core.database.MissingBankingRecord
import io.github.harunnorhan.vaultroid.core.database.VaultroidDatabase
import io.github.harunnorhan.vaultroid.core.database.admit
import io.github.harunnorhan.vaultroid.core.database.entity.TransferOperationEntity
import io.github.harunnorhan.vaultroid.core.database.mapper.decodeIdentity
import io.github.harunnorhan.vaultroid.core.database.mapper.encodeIdentity
import io.github.harunnorhan.vaultroid.core.database.mapper.encodeTransactionId
import io.github.harunnorhan.vaultroid.core.database.mapper.prepared
import io.github.harunnorhan.vaultroid.core.database.mapper.toDomain
import io.github.harunnorhan.vaultroid.core.database.mapper.toEntity
import io.github.harunnorhan.vaultroid.core.domain.banking.Account
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountId
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult
import io.github.harunnorhan.vaultroid.core.domain.banking.ConfirmationMode
import io.github.harunnorhan.vaultroid.core.domain.banking.Money
import io.github.harunnorhan.vaultroid.core.domain.banking.Transaction
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionCategory
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionId
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionStatus
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferCommand
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferDecision
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferFailure
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferOperation
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferOperationId
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferRepository
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferRules
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferStatus
import java.time.Instant
import java.util.Collections

internal class RoomTransferRepository(
    private val guard: BankingWriteGuard,
    private val database: () -> VaultroidDatabase,
) : TransferRepository {
    override suspend fun confirm(command: TransferCommand, mode: ConfirmationMode) = guard.write { grant ->
        val db = database()
        val ledger = TransferLedger(db, grant.provider, encodeIdentity(grant.ownerId))
        // Only this invocation's new preparation or an explicit recovery can cross the commit boundary.
        val existing = db.withTransaction { ledger.prepare(grant, command, mode) }
        existing ?: db.withTransaction { ledger.execute(grant, command) }
    }

    override suspend fun operation(id: TransferOperationId) = guard.read { grant ->
        val db = database()
        db.withTransaction {
            TransferLedger(db, grant.provider, encodeIdentity(grant.ownerId)).load(id) ?: throw MissingBankingRecord()
        }
    }

    override suspend fun operations(
        after: TransferOperationId?,
        limit: Int,
    ): BankingResult<List<TransferOperation>> {
        require(limit in 1..50)
        return guard.read { grant ->
            val db = database()
            db.withTransaction {
                val ledger = TransferLedger(db, grant.provider, encodeIdentity(grant.ownerId))
                val cursor = after?.let { ledger.load(it) ?: throw MissingBankingRecord() }
                Collections.unmodifiableList(ledger.page(cursor, limit))
            }
        }
    }
}

/** Invoked once per generation inside the store's startup transaction, before exposing any rows. */
internal suspend fun VaultroidDatabase.verifyTransferIntegrity(provider: String, ownerId: String) {
    // Validate membership even when no operations survived. Ordinary v1 transaction payloads
    // retain their per-window failure policy, but broken parent keys or lost transfer links block reuse.
    accounts().list(provider, ownerId).forEach { it.toDomain() }
    if (operations().hasOrphan(provider, ownerId, encodeTransactionId("demo-transfer:v1:"))) throw InvalidBankingData()
    val ledger = TransferLedger(this, provider, ownerId)
    var last: TransferOperation? = null
    do {
        val batch = ledger.page(last, 32)
        last = batch.lastOrNull()
    } while (batch.size == 32)
}

// All identifiers passed to DAOs are scoped and losslessly encoded. No owner comes from a command.
private class TransferLedger(private val db: VaultroidDatabase, private val provider: String, private val owner: String) {
    private val operations = db.operations()

    suspend fun prepare(grant: WriteGrant, command: TransferCommand, mode: ConfirmationMode): TransferDecision? {
        val existing = load(command.operationId)
        if (existing != null) {
            if (existing.command != command) return TransferFailure.IdempotencyConflict
            if (existing.status != TransferStatus.Prepared || mode != ConfirmationMode.ResumePrepared) return existing
            return null
        }
        if (mode == ConfirmationMode.ResumePrepared) throw MissingBankingRecord()
        val source = account(command.source)
        val destination = account(command.destination)
        // Funds and availability may have changed since review. Only the execution transaction
        // decides these failures, so a retry cannot silently succeed after a later deposit.
        when (val failure = TransferRules.validate(source, destination, command.amount)) {
            null, TransferFailure.UnknownAvailableBalance, TransferFailure.InsufficientBookedFunds,
            TransferFailure.InsufficientAvailableFunds, TransferFailure.ArithmeticOverflow -> Unit
            else -> return failure
        }
        val prepared = command.prepared(provider, grant.ownerId, Instant.now())
        grant.admit()
        operations.insert(prepared)
        grant.admit()
        return null
    }

    suspend fun execute(grant: WriteGrant, command: TransferCommand): TransferDecision {
        val id = command.operationId
        val stored = operations.find(provider, owner, id.value)?.operation ?: throw MissingBankingRecord()
        val operation = verify(stored)
        if (operation.command != command) return TransferFailure.IdempotencyConflict
        if (operation.status != TransferStatus.Prepared) return operation

        val source = account(command.source) ?: throw InvalidBankingData()
        val destination = account(command.destination) ?: throw InvalidBankingData()
        val amount = command.amount
        val failure = TransferRules.validate(source, destination, amount)
        val at = Instant.now()
        val changed = if (failure != null) {
            grant.admit()
            operations.reject(provider, owner, id.value, stored.fingerprint, at.epochSecond, at.nano.toLong(), failure.name)
        } else {
            val debit = command.leg(false, at)
            val credit = command.leg(true, at)
            val debited = source.adjusted(debit.amount, at)
            val credited = destination.adjusted(credit.amount, at)
            grant.admit()
            update(source, debited)
            update(destination, credited)
            val entries = listOf(debit, credit).map { it.toEntity(provider, grant.ownerId) }
            db.transactions().insertAll(entries)
            operations.succeed(
                provider, owner, id.value, stored.fingerprint, at.epochSecond, at.nano.toLong(),
                source.label, destination.label, entries[0].transactionId, entries[1].transactionId,
            )
        }
        if (changed != 1) throw InvalidBankingData()
        val result = load(id) ?: throw InvalidBankingData()
        val expected = if (failure == null) TransferStatus.Succeeded else TransferStatus.Rejected
        if (result.status != expected || result.command != command || result.failure != failure ||
            result.completedAt != at || result.createdAt != operation.createdAt
        ) throw InvalidBankingData()
        if (failure == null) {
            val receipt = result.receipt ?: throw InvalidBankingData()
            if (receipt.sourceLabel != source.label || receipt.destinationLabel != destination.label ||
                account(command.source) != source.adjusted(-amount, at) ||
                account(command.destination) != destination.adjusted(amount, at)
            ) throw InvalidBankingData()
        }
        grant.admit()
        return result
    }

    private fun Account.adjusted(delta: Money, at: Instant) = copy(
        bookedBalance = bookedBalance + delta,
        availableBalance = availableBalance?.plus(delta),
        updatedAt = at,
    )

    private suspend fun update(previous: Account, next: Account) {
        val changed = db.accounts().updateBalances(
            provider, owner, encodeIdentity(previous.id.bankId), encodeIdentity(previous.id.value), previous.currency.name,
            previous.bookedBalance.minorUnits, previous.availableBalance?.minorUnits,
            next.bookedBalance.minorUnits, next.availableBalance?.minorUnits,
            next.updatedAt.epochSecond, next.updatedAt.nano.toLong(),
        )
        if (changed != 1) throw InvalidBankingData()
    }

    suspend fun page(cursor: TransferOperation?, limit: Int) = operations.page(
        provider, owner, cursor?.createdAt?.epochSecond, cursor?.createdAt?.nano?.toLong(),
        cursor?.command?.operationId?.value, limit,
    ).map { verify(it.operation) }

    suspend fun load(id: TransferOperationId) = operations.find(provider, owner, id.value)?.let { verify(it.operation) }

    private suspend fun verify(row: TransferOperationEntity): TransferOperation {
        if (row.provider != provider || row.ownerId != owner) throw InvalidBankingData()
        val operation = row.toDomain()
        val command = operation.command
        val source = account(command.source) ?: throw InvalidBankingData()
        val destination = account(command.destination) ?: throw InvalidBankingData()
        val time = operation.receipt?.completedAt
        if (time != null && (source.currency != command.amount.currency || destination.currency != source.currency)) {
            throw InvalidBankingData()
        }
        if (entry(command.debitId) != time?.let { command.leg(false, it) } ||
            entry(command.creditId) != time?.let { command.leg(true, it) }
        ) throw InvalidBankingData()
        return operation
    }

    private suspend fun account(id: AccountId) =
        db.accounts().find(provider, owner, encodeIdentity(id.bankId), encodeIdentity(id.value))?.toDomain()?.also {
            if (it.id != id || it.ownerId != decodeIdentity(owner)) throw InvalidBankingData()
        }

    private suspend fun entry(id: TransactionId) = db.transactions().find(
        provider, owner, encodeIdentity(id.accountId.bankId), encodeIdentity(id.accountId.value),
        encodeTransactionId(id.value),
    )?.toDomain()

    private fun TransferCommand.leg(credit: Boolean, at: Instant) = Transaction(
        if (credit) creditId else debitId, if (credit) amount else -amount,
        TransactionCategory.Transfer, TransactionStatus.Booked, null, null, at,
    )
}
