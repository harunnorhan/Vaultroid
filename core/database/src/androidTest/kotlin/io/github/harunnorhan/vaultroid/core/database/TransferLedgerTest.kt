package io.github.harunnorhan.vaultroid.core.database

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.harunnorhan.vaultroid.core.database.mapper.prepared
import io.github.harunnorhan.vaultroid.core.database.mapper.toEntity
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountId
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Failure
import io.github.harunnorhan.vaultroid.core.domain.banking.ConfirmationMode.New
import io.github.harunnorhan.vaultroid.core.domain.banking.ConfirmationMode.ResumePrepared
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode
import io.github.harunnorhan.vaultroid.core.domain.banking.Money
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionCategory
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionStatus
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferCommand
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferFailure
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferOperationId
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferStatus
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TransferLedgerTest {
    @Test
    fun everydayToSavingsConservesBookedTryPreservesUnknownAvailabilityAndExactlyNineOriginalEntries() = ledgerTest {
        val before = accounts()
        val original = history()
        assertEquals(seed.accounts.toSet(), before.values.toSet())
        assertEquals(seed.transactions.toSet(), original.toSet())
        assertEquals(9, original.size)
        val request = command()
        val result = execute(request)
        val after = accounts()
        assertEquals(before.keys, after.keys)
        val source = after.getValue(from)
        val destination = after.getValue(to)
        assertEquals(62_000L, source.bookedBalance.minorUnits)
        assertEquals(60_000L, source.availableBalance?.minorUnits)
        assertEquals(65_000L, destination.bookedBalance.minorUnits)
        assertNull(destination.availableBalance)
        for (snapshot in listOf(before, after)) {
            val total = snapshot.values.filter { it.currency == CurrencyCode.TRY }.sumOf { it.bookedBalance.minorUnits }
            assertEquals(127_000L, total)
        }
        assertEquals(before - from - to, after - from - to)
        val all = history()
        assertEquals(11, all.size)
        assertTrue(all.containsAll(original))
        val added = all - original.toSet()
        assertEquals(2, added.size)
        assertEquals(-request.amount, added.single { it.id == request.debitId }.amount)
        assertEquals(request.amount, added.single { it.id == request.creditId }.amount)
        assertTrue(added.all { it.category == TransactionCategory.Transfer && it.status == TransactionStatus.Booked })
        assertTrue(added.all { it.bookedAt == result.completedAt })
        assertEquals(result.completedAt, source.updatedAt)
        assertEquals(result.completedAt, destination.updatedAt)
        assertEquals(TransferStatus.Succeeded, result.status)
        assertEquals(result, repository().operation(request.operationId).verified())
        val receipt = requireNotNull(result.receipt)
        assertEquals(source.label, receipt.sourceLabel)
        assertEquals(destination.label, receipt.destinationLabel)
        assertEquals(Money.zero(CurrencyCode.TRY), receipt.fee)
    }

    @Test
    fun differentBanksMatchingOpaqueAccountValuesAndKnownAvailabilityWorkAcrossAllExponents() = ledgerTest {
        for (code in listOf(CurrencyCode.JPY, CurrencyCode.USD, CurrencyCode.KWD)) {
            fun account(bank: String, available: Long) = seed.accounts.first().copy(
                id = AccountId(bank, "shared-\uD800-" + code.name),
                currency = code, bookedBalance = Money(300, code), availableBalance = Money(available, code),
            )
            val source = account("bank-\u0000", 200)
            val destination = account("~bank", 275)
            db.accounts().insertAll(listOf(source, destination).map { it.toEntity(provider) })
            val request = TransferCommand(TransferOperationId.random(), source.id, destination.id, Money(200, code))
            assertEquals(TransferStatus.Succeeded, execute(request).status)
            val rows = accounts()
            assertEquals(Money(100, code), rows.getValue(source.id).bookedBalance)
            assertEquals(Money(0, code), rows.getValue(source.id).availableBalance)
            assertEquals(Money(500, code), rows.getValue(destination.id).bookedBalance)
            assertEquals(Money(475, code), rows.getValue(destination.id).availableBalance)
        }
    }

    @Test
    fun failedPreflightCannotPrepareAndAConfirmedRejectionIsTerminal() = ledgerTest {
        val request = command()
        val repo = repository()
        assertEquals(TransferFailure.CurrencyMismatch, repo.confirm(request.copy(destination = seed.accounts[2].id), New).verified())
        assertEquals(TransferFailure.MissingAccount, repo.confirm(request.copy(destination = AccountId("absent", "id")), New).verified())
        assertTrue(repo.operations().verified().isEmpty())

        db.operations().insert(request.prepared(provider, owner, Instant.EPOCH))
        execute(command(61_000))
        val before = accounts()
        val entries = history()
        val rejected = execute(request, ResumePrepared)
        assertEquals(TransferStatus.Rejected, rejected.status)
        assertNull(rejected.receipt)
        assertEquals(TransferFailure.InsufficientAvailableFunds, rejected.failure)
        assertEquals(rejected, execute(request, New))
        assertEquals(rejected, execute(request, ResumePrepared))
        assertEquals(before, accounts())
        assertEquals(entries, history())
    }

    @Test
    fun currencyChangeAfterPreparationProducesAVerifiedTerminalRejection() = ledgerTest {
        val request = command()
        db.operations().insert(request.prepared(provider, owner, Instant.EPOCH))
        sql.execSQL("UPDATE accounts SET currency='EUR' WHERE accountId='savings'")
        val rejected = execute(request, ResumePrepared)
        assertEquals(TransferStatus.Rejected, rejected.status)
        assertEquals(TransferFailure.CurrencyMismatch, rejected.failure)
        sql.execSQL("UPDATE accounts SET currency='TRY' WHERE accountId='savings'")
        assertEquals(rejected, execute(request, New))
        assertEquals(rejected, execute(request, ResumePrepared))
        assertEquals(seed.accounts.toSet(), accounts().values.toSet())
        assertEquals(seed.transactions.toSet(), history().toSet())
    }

    @Test
    fun changedEligibilityAtFirstConfirmationPersistsEvenWhenTheAccountRecovers() = ledgerTest {
        val rejected = listOf(
            command(85_001) to TransferFailure.InsufficientAvailableFunds,
            command(87_001) to TransferFailure.InsufficientBookedFunds,
            command().copy(source = to, destination = from) to TransferFailure.UnknownAvailableBalance,
        ).map { (request, reason) ->
            execute(request).also {
                assertEquals(TransferStatus.Rejected, it.status)
                assertEquals(reason, it.failure)
                assertNull(it.receipt)
            }
        }
        assertEquals(seed.accounts.toSet(), accounts().values.toSet())
        assertEquals(seed.transactions.toSet(), history().toSet())
        sql.execSQL("UPDATE accounts SET bookedMinor=100000, availableMinor=100000 WHERE currency='TRY'")
        reopen()
        val replenished = accounts()
        assertEquals(rejected.toSet(), repository().operations().verified().toSet())
        for (result in rejected) {
            assertEquals(result, execute(result.command, New))
            assertEquals(result, execute(result.command, ResumePrepared))
        }
        assertEquals(replenished, accounts())
        assertEquals(seed.transactions.toSet(), history().toSet())
    }

    @Test
    fun overflowOfEitherDestinationBalanceRejectsWithoutMutatingAccountsOrTransactions() = ledgerTest {
        for ((booked, available) in listOf(Long.MAX_VALUE to null, 0L to Long.MAX_VALUE)) {
            sql.execSQL("UPDATE accounts SET bookedMinor=?, availableMinor=? WHERE accountId='savings'", arrayOf(booked, available))
            val before = accounts()
            val request = command(1)
            val rejected = execute(request)
            assertEquals(TransferStatus.Rejected, rejected.status)
            assertEquals(TransferFailure.ArithmeticOverflow, rejected.failure)
            assertEquals(before, accounts())
            assertEquals(seed.transactions.toSet(), history().toSet())
            sql.execSQL("UPDATE accounts SET bookedMinor=0, availableMinor=0 WHERE accountId='savings'")
            assertEquals(rejected, execute(request))
            assertEquals(0L, accounts().getValue(to).bookedBalance.minorUnits)
            assertEquals(seed.transactions.toSet(), history().toSet())
        }
    }

    @Test
    fun operationAndBothAccountKeysAreScopedAcrossOwnersAndProviders() = ledgerTest {
        val request = command()
        val result = execute(request)
        val foreign = LedgerGrant("other")
        val other = repository(foreign)
        assertEquals(Failure.NotFound, other.operation(request.operationId))
        assertEquals(Failure.NotFound, other.operations(request.operationId))
        assertTrue(other.operations().verified().isEmpty())
        assertEquals(TransferFailure.MissingAccount, other.confirm(request, New).verified())
        assertEquals(Failure.NotConfigured, repository(LedgerGrant(provider = "other")).confirm(request, New))
        db.accounts().insertAll(seed.accounts.map { it.copy(ownerId = foreign.ownerId).toEntity(provider) })
        assertTrue(other.confirm(request, New).verified() is io.github.harunnorhan.vaultroid.core.domain.banking.TransferOperation)
        assertEquals(result, repository().operation(request.operationId).verified())
        assertEquals(11, history().size)
    }
}
