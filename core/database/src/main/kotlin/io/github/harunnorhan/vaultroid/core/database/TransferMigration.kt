package io.github.harunnorhan.vaultroid.core.database

import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

internal val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE transfer_operations (
                provider TEXT NOT NULL, ownerId TEXT NOT NULL, operationId TEXT NOT NULL,
                sourceBankId TEXT NOT NULL, sourceAccountId TEXT NOT NULL,
                destinationBankId TEXT NOT NULL, destinationAccountId TEXT NOT NULL,
                currency TEXT NOT NULL, amountMinor INTEGER NOT NULL, fingerprint BLOB NOT NULL,
                status TEXT NOT NULL, createdSeconds INTEGER NOT NULL, createdNanos INTEGER NOT NULL,
                completedSeconds INTEGER, completedNanos INTEGER, failure TEXT,
                sourceLabel TEXT, destinationLabel TEXT, debitId BLOB, creditId BLOB,
                PRIMARY KEY (provider, ownerId, operationId),
                FOREIGN KEY (provider, ownerId, sourceBankId, sourceAccountId)
                    REFERENCES accounts(provider, ownerId, bankId, accountId) ON UPDATE NO ACTION ON DELETE NO ACTION,
                FOREIGN KEY (provider, ownerId, destinationBankId, destinationAccountId)
                    REFERENCES accounts(provider, ownerId, bankId, accountId) ON UPDATE NO ACTION ON DELETE NO ACTION,
                FOREIGN KEY (provider, ownerId, sourceBankId, sourceAccountId, debitId)
                    REFERENCES transactions(provider, ownerId, bankId, accountId, transactionId)
                    ON UPDATE NO ACTION ON DELETE NO ACTION,
                FOREIGN KEY (provider, ownerId, destinationBankId, destinationAccountId, creditId)
                    REFERENCES transactions(provider, ownerId, bankId, accountId, transactionId)
                    ON UPDATE NO ACTION ON DELETE NO ACTION
            )
        """)
        db.execSQL("""
            CREATE UNIQUE INDEX index_transfer_operations_debit
            ON transfer_operations(provider, ownerId, sourceBankId, sourceAccountId, debitId)
        """)
        db.execSQL("""
            CREATE UNIQUE INDEX index_transfer_operations_credit
            ON transfer_operations(provider, ownerId, destinationBankId, destinationAccountId, creditId)
        """)
        db.execSQL("""
            CREATE INDEX index_transfer_operations_recovery
            ON transfer_operations(provider, ownerId, createdSeconds DESC, createdNanos DESC, operationId DESC)
        """)
        db.execSQL("""
            CREATE TABLE demo_resets (
                provider TEXT NOT NULL, ownerId TEXT NOT NULL, ticket TEXT NOT NULL,
                PRIMARY KEY (provider, ownerId)
            )
        """)
        TransferIntegrity.install(db)
    }
}

// Room's exported schema does not include triggers. Share their exact definitions on both creation paths.
internal object TransferIntegrity : RoomDatabase.Callback() {
    override fun onCreate(db: SupportSQLiteDatabase) = install(db)

    override fun onOpen(db: SupportSQLiteDatabase) {
        for (statement in triggers) {
            val name = statement.substringAfter("CREATE TRIGGER ").substringBefore('\n')
            db.query("SELECT sql FROM sqlite_master WHERE type='trigger' AND name=?", arrayOf(name)).use {
                if (!it.moveToFirst() || it.getString(0) != statement) throw InvalidBankingData()
            }
        }
    }

    fun install(db: SupportSQLiteDatabase) = triggers.forEach { db.execSQL(it) }

    // The transaction key is a big-endian UTF-16 BLOB. All characters in a v1 leg ID are
    // ASCII, so prefix each byte's hex with 00. This avoids converting NUL-containing BLOBs to text.
    private fun legHex(suffix: String): String {
        val prefix = "demo-transfer:v1:"
        val id = "('$prefix' || NEW.operationId || ':$suffix')"
        return (1..(prefix.length + 36 + 2)).joinToString(" || ", "(", ")") {
            "'00' || hex(substr($id, $it, 1))"
        }
    }

    private fun linked(row: String) = """
        EXISTS (
            SELECT 1 FROM transfer_operations o
            WHERE o.provider = $row.provider AND o.ownerId = $row.ownerId
              AND ((o.sourceBankId = $row.bankId AND o.sourceAccountId = $row.accountId AND o.debitId = $row.transactionId)
                OR (o.destinationBankId = $row.bankId AND o.destinationAccountId = $row.accountId
                    AND o.creditId = $row.transactionId))
        )
    """.trimIndent().replace("\n", "\n        ")

    private val triggers = listOf(
        """
        CREATE TRIGGER transfer_prepare_only
        BEFORE INSERT ON transfer_operations
        WHEN NEW.status <> 'PREPARED'
          OR EXISTS (SELECT 1 FROM transfer_operations o WHERE o.provider = NEW.provider
              AND o.ownerId = NEW.ownerId AND o.operationId = NEW.operationId)
          OR typeof(NEW.provider) <> 'text' OR typeof(NEW.ownerId) <> 'text'
          OR typeof(NEW.operationId) <> 'text' OR length(CAST(NEW.operationId AS BLOB)) <> 36
          OR NEW.operationId NOT GLOB '????????-????-4???-[89ab]???-????????????'
          OR length(replace(NEW.operationId, '-', '')) <> 32
          OR replace(NEW.operationId, '-', '') GLOB '*[^0-9a-f]*'
          OR typeof(NEW.sourceBankId) <> 'text' OR typeof(NEW.sourceAccountId) <> 'text'
          OR typeof(NEW.destinationBankId) <> 'text' OR typeof(NEW.destinationAccountId) <> 'text'
          OR typeof(NEW.currency) <> 'text' OR NEW.currency NOT IN ('JPY', 'TRY', 'EUR', 'USD', 'KWD')
          OR NEW.amountMinor <= 0 OR typeof(NEW.amountMinor) <> 'integer'
          OR typeof(NEW.fingerprint) <> 'blob' OR length(NEW.fingerprint) <> 33
          OR substr(NEW.fingerprint, 1, 1) <> X'01'
          OR typeof(NEW.createdSeconds) <> 'integer' OR typeof(NEW.createdNanos) <> 'integer'
          OR NEW.createdSeconds NOT BETWEEN -31557014167219200 AND 31556889864403199
          OR NEW.createdNanos NOT BETWEEN 0 AND 999999999
          OR (NEW.sourceBankId = NEW.destinationBankId AND NEW.sourceAccountId = NEW.destinationAccountId)
          OR NEW.completedSeconds IS NOT NULL OR NEW.completedNanos IS NOT NULL
          OR NEW.failure IS NOT NULL OR NEW.sourceLabel IS NOT NULL OR NEW.destinationLabel IS NOT NULL
          OR NEW.debitId IS NOT NULL OR NEW.creditId IS NOT NULL
        BEGIN
            SELECT RAISE(ABORT, 'Invalid transfer preparation');
        END
        """.trimIndent(),
        """
        CREATE TRIGGER transfer_terminal_transition
        BEFORE UPDATE ON transfer_operations
        WHEN OLD.status <> 'PREPARED'
          OR NEW.provider IS NOT OLD.provider OR NEW.ownerId IS NOT OLD.ownerId
          OR NEW.operationId IS NOT OLD.operationId
          OR NEW.sourceBankId IS NOT OLD.sourceBankId OR NEW.sourceAccountId IS NOT OLD.sourceAccountId
          OR NEW.destinationBankId IS NOT OLD.destinationBankId
          OR NEW.destinationAccountId IS NOT OLD.destinationAccountId
          OR NEW.currency IS NOT OLD.currency OR NEW.amountMinor IS NOT OLD.amountMinor
          OR NEW.fingerprint IS NOT OLD.fingerprint
          OR NEW.createdSeconds IS NOT OLD.createdSeconds OR NEW.createdNanos IS NOT OLD.createdNanos
          OR NEW.status NOT IN ('SUCCEEDED', 'REJECTED')
          OR typeof(NEW.completedSeconds) <> 'integer' OR typeof(NEW.completedNanos) <> 'integer'
          OR NEW.completedSeconds NOT BETWEEN -31557014167219200 AND 31556889864403199
          OR NEW.completedNanos NOT BETWEEN 0 AND 999999999
          OR (NEW.status = 'REJECTED' AND (
                typeof(NEW.failure) <> 'text'
                OR NEW.failure NOT IN ('CurrencyMismatch', 'UnknownAvailableBalance',
                    'InsufficientBookedFunds', 'InsufficientAvailableFunds', 'ArithmeticOverflow')
                OR NEW.debitId IS NOT NULL OR NEW.creditId IS NOT NULL
                OR NEW.sourceLabel IS NOT NULL OR NEW.destinationLabel IS NOT NULL))
          OR (NEW.status = 'SUCCEEDED' AND (
                NEW.failure IS NOT NULL
                OR typeof(NEW.sourceLabel) <> 'text' OR typeof(NEW.destinationLabel) <> 'text'
                OR typeof(NEW.debitId) <> 'blob' OR typeof(NEW.creditId) <> 'blob'
                OR hex(NEW.debitId) <> ${legHex("D")} OR hex(NEW.creditId) <> ${legHex("C")}
                OR NOT EXISTS (
                    SELECT 1 FROM transactions d
                    JOIN transactions c ON c.provider = d.provider AND c.ownerId = d.ownerId
                    WHERE d.provider = NEW.provider AND d.ownerId = NEW.ownerId
                      AND d.bankId = NEW.sourceBankId AND d.accountId = NEW.sourceAccountId
                      AND d.transactionId = NEW.debitId
                      AND c.bankId = NEW.destinationBankId AND c.accountId = NEW.destinationAccountId
                      AND c.transactionId = NEW.creditId
                      AND typeof(d.amountMinor) = 'integer' AND typeof(c.amountMinor) = 'integer'
                      AND typeof(d.bookedSeconds) = 'integer' AND typeof(c.bookedSeconds) = 'integer'
                      AND typeof(d.bookedNanos) = 'integer' AND typeof(c.bookedNanos) = 'integer'
                      AND d.providerReference IS NULL AND c.providerReference IS NULL
                      AND d.merchant IS NULL AND c.merchant IS NULL
                      AND d.amountMinor = -NEW.amountMinor AND c.amountMinor = NEW.amountMinor
                      AND d.currency = NEW.currency AND c.currency = NEW.currency
                      AND d.category = 'Transfer' AND c.category = 'Transfer'
                      AND d.status = 'Booked' AND c.status = 'Booked'
                      AND d.bookedSeconds = NEW.completedSeconds AND c.bookedSeconds = NEW.completedSeconds
                      AND d.bookedNanos = NEW.completedNanos AND c.bookedNanos = NEW.completedNanos
                )))
        BEGIN
            SELECT RAISE(ABORT, 'Invalid transfer transition');
        END
        """.trimIndent(),
        """
        CREATE TRIGGER transfer_reset_only
        BEFORE DELETE ON transfer_operations
        WHEN NOT EXISTS (SELECT 1 FROM demo_resets r WHERE r.provider = OLD.provider AND r.ownerId = OLD.ownerId)
        BEGIN
            SELECT RAISE(ABORT, 'Transfer deletion requires a scoped reset');
        END
        """.trimIndent(),
        """
        CREATE TRIGGER transfer_linked_entry_immutable
        BEFORE UPDATE ON transactions
        WHEN ${linked("OLD")} OR ${linked("NEW")}
        BEGIN
            SELECT RAISE(ABORT, 'Linked transfer entry is immutable');
        END
        """.trimIndent(),
        """
        CREATE TRIGGER transfer_linked_entry_no_replacement
        BEFORE INSERT ON transactions
        WHEN ${linked("NEW")}
        BEGIN
            SELECT RAISE(ABORT, 'Linked transfer entry cannot be replaced');
        END
        """.trimIndent(),
    )
}
