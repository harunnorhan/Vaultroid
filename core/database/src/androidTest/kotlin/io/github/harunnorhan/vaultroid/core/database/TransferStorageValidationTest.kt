package io.github.harunnorhan.vaultroid.core.database

import android.database.sqlite.SQLiteConstraintException
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.harunnorhan.vaultroid.core.database.mapper.encodeTransactionId
import io.github.harunnorhan.vaultroid.core.database.mapper.prepared
import io.github.harunnorhan.vaultroid.core.database.repository.verifyTransferIntegrity
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Failure
import io.github.harunnorhan.vaultroid.core.domain.banking.ConfirmationMode.New
import io.github.harunnorhan.vaultroid.core.domain.banking.ConfirmationMode.ResumePrepared
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith

// Shared behavioral checks against both the migrated database and a fresh v2 production database.
internal fun assertTransferTriggers(db: SupportSQLiteDatabase) {
    TransferIntegrity.onOpen(db)
    fun rejected(sql: String) {
        try {
            db.execSQL(sql)
            fail("Inconsistent financial record was accepted")
        } catch (_: SQLiteConstraintException) {
            // An ABORT constraint must fail the statement.
        }
    }
    for (id in listOf("from", "to")) {
        db.execSQL("INSERT INTO accounts VALUES ('demo', 'test', 'bank', '$id', 'Label', 'TRY', 5, 5, 0, 0)")
    }
    val operation = "12345678-1234-4123-8123-1234567890ab"
    val insert = """
        INSERT INTO transfer_operations (
            provider, ownerId, operationId, sourceBankId, sourceAccountId, destinationBankId, destinationAccountId,
            currency, amountMinor, fingerprint, status, createdSeconds, createdNanos
        ) VALUES ('demo', 'test', '$operation', 'bank', 'from', 'bank', 'to', 'TRY',
            5, CAST(X'01' || zeroblob(32) AS BLOB), 'PREPARED', 1, 2)
    """
    rejected(insert.replace("'PREPARED'", "'SUCCEEDED'"))
    rejected(insert.replace("5, CAST", "0, CAST"))
    rejected(insert.replace(operation, "alias"))
    db.execSQL(insert)
    val update = "UPDATE transfer_operations SET "
    rejected(update + "status='REJECTED', failure='StorageFailure', completedSeconds=6, completedNanos=2")
    rejected(update + "amountMinor=10, status='REJECTED', failure='CurrencyMismatch', completedSeconds=6, completedNanos=2")
    fun key(side: String) = encodeTransactionId("demo-transfer:v1:$operation:$side")
        .joinToString("", "X'", "'") { "%02x".format(it) }
    val debit = key("D")
    val credit = key("C")
    val from = "INSERT INTO transactions VALUES ('demo','test','bank','from',$debit,-5,'TRY','Transfer','Booked',NULL,NULL,6,2)"
    db.execSQL(from)
    db.execSQL("INSERT INTO transactions VALUES ('demo','test','bank','to',$credit,4,'TRY','Transfer','Booked',NULL,NULL,6,2)")
    val success = update + """
        status='SUCCEEDED', debitId=$debit, creditId=$credit, completedSeconds=6, completedNanos=2,
        sourceLabel='From', destinationLabel='To'
    """
    rejected(success)
    db.execSQL("UPDATE transactions SET amountMinor=5 WHERE ownerId='test' AND accountId='to'")
    db.execSQL(from.replace(debit, "X'01'"))
    rejected(success.replace(debit, "X'01'"))
    rejected(success.replace("completedNanos=2", "completedNanos=3"))
    db.execSQL(success)
    rejected(update + "status='PREPARED'")
    rejected(update + "sourceLabel='Changed'")
    rejected("UPDATE transactions SET status='Unknown' WHERE ownerId='test'")
    rejected(from.replace("INSERT INTO", "INSERT OR REPLACE INTO").replace(",-5,", ",-6,"))
    val replace = insert.replace("INSERT INTO", "INSERT OR REPLACE INTO")
    rejected(replace)
    val second = "12345678-1234-4123-8123-1234567890ac"
    db.execSQL(insert.replace(operation, second))
    db.execSQL(update + "status='REJECTED', failure='CurrencyMismatch', completedSeconds=6, completedNanos=2 WHERE operationId='$second'")
    rejected(replace.replace(operation, second))
    rejected("DELETE FROM transfer_operations WHERE ownerId='test'")
}

@RunWith(AndroidJUnit4::class)
class TransferStorageValidationTest {
    @Test
    fun freshProductionDatabaseInstallsAndEnforcesAllOperationTriggers() = ledgerTest {
        assertTransferTriggers(sql)
    }

    @Test
    fun invalidTypesFingerprintsOrStatusCannotBeExecutedOrDisplayed() = ledgerTest {
        sql.execSQL("DROP TRIGGER transfer_terminal_transition")
        sql.execSQL("DROP TRIGGER transfer_reset_only")
        for (mutation in listOf(
            "amountMinor=1.5", "completedSeconds=X'00'", "createdNanos=-1", "fingerprint=zeroblob(33)",
            "status='UNKNOWN'", "failure='InsufficientAvailableFunds'", "sourceLabel='unexpected'",
        )) {
            val request = command()
            db.operations().insert(request.prepared(provider, owner, Instant.EPOCH))
            sql.execSQL("UPDATE transfer_operations SET $mutation WHERE operationId=?", arrayOf(request.operationId.value))
            assertEquals(Failure.InvalidData, repository().operation(request.operationId))
            assertEquals(Failure.InvalidData, repository().confirm(request, ResumePrepared))
            assertEquals(Failure.InvalidData, repository().operations())
            db.operations().deletePartition(provider, owner)
        }
        assertEquals(9, history().size)
    }

    @Test
    fun corruptedLinkedEntryBlocksReceiptReplayAndStartup() = ledgerTest {
        val request = command()
        execute(request)
        sql.execSQL("DROP TRIGGER transfer_linked_entry_immutable")
        sql.execSQL("UPDATE transactions SET amountMinor=-1 WHERE transactionId=?", arrayOf(encodeTransactionId(request.debitId.value)))
        assertEquals(Failure.InvalidData, repository().operation(request.operationId))
        assertEquals(Failure.InvalidData, repository().confirm(request, New))
        assertInvalidLedger()
    }

    @Test
    fun orphanTransferEntriesCannotBeMistakenForPristineFixtures() = ledgerTest {
        execute(command())
        sql.execSQL("DROP TRIGGER transfer_reset_only")
        db.operations().deletePartition(provider, owner)
        assertInvalidLedger()
    }

    @Test
    fun startupRejectsMalformedAccountsAndTransactionIdentitiesEvenWithoutOperations() = ledgerTest {
        sql.execSQL("UPDATE accounts SET availableMinor=X'30' WHERE accountId='everyday'")
        assertInvalidLedger()
        sql.execSQL("UPDATE accounts SET availableMinor=85000 WHERE accountId='everyday'")
        db.withTransaction { db.verifyTransferIntegrity(provider, owner) }
        sql.execSQL("UPDATE transactions SET transactionId=X'01' WHERE accountId='savings'")
        assertInvalidLedger()
    }

    @Test
    fun successfulOperationRequiresBothAccountCurrenciesToMatchItsLedger() = ledgerTest {
        val request = command()
        execute(request)
        sql.execSQL("UPDATE accounts SET currency='EUR' WHERE accountId='savings'")
        assertInvalidLedger()
        assertEquals(Failure.InvalidData, repository().operation(request.operationId))
    }

    private suspend fun TransferFixture.assertInvalidLedger() {
        try {
            db.withTransaction { db.verifyTransferIntegrity(provider, owner) }
            fail("Invalid ledger accepted")
        } catch (_: InvalidBankingData) {
            // Startup must fail closed before authorizing protected observations.
        }
    }
}
