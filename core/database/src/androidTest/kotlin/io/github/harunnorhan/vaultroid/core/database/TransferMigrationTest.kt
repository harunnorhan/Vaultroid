package io.github.harunnorhan.vaultroid.core.database

import android.database.Cursor
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.harunnorhan.vaultroid.core.database.mapper.encodeIdentity
import io.github.harunnorhan.vaultroid.core.database.mapper.encodeTransactionId
import java.io.File
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TransferMigrationTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    @get:Rule val helper = MigrationTestHelper(instrumentation, VaultroidDatabase::class.java)

    @Test
    fun realV1WithOpaqueIdsAndNullableFinancialRowsSurvivesHelperAndProductionUpgrade() {
        val name = "legacy-" + UUID.randomUUID() + ".db"
        val context = instrumentation.targetContext
        val before = helper.createDatabase(name, 1).use { db ->
            for (provider in listOf("demo", "legacy")) {
                for (owner in listOf("demo-reviewer", encodeIdentity("user\u0000\uD800"))) {
                    val key = arrayOf(provider, owner, encodeIdentity("~bank"), encodeIdentity("\uFEFF\u0000\uDFFF"))
                    db.execSQL(
                        "INSERT INTO accounts VALUES (?, ?, ?, ?, 'Original', 'TRY', ?, NULL, ?, 999999999)",
                        arrayOf<Any>(*key, Long.MAX_VALUE, -10L),
                    )
                    db.execSQL(
                        "INSERT INTO accounts VALUES (?, ?, 'other', 'second', 'Other', 'KWD', 5, 4, 0, 1)",
                        arrayOf(provider, owner),
                    )
                    db.execSQL(
                        "INSERT INTO transactions VALUES (?, ?, ?, ?, ?, ?, 'TRY', 'Transfer', 'Booked', NULL, ?, -2, 123456789)",
                        arrayOf(*key, encodeTransactionId("a\uD800\u0000"), Long.MIN_VALUE, encodeIdentity("~provider")),
                    )
                    db.execSQL(
                        "INSERT INTO transactions VALUES (?, ?, ?, ?, ?, -2, 'TRY', 'Purchase', 'Pending', 'Shop', NULL, NULL, NULL)",
                        arrayOf(*key, encodeTransactionId("a\uD801\u0000")),
                    )
                }
            }
            snapshot(db)
        }
        // Copy only the closed, checkpointed v1 test file. Keep production and helper upgrades independent.
        val file = File(context.noBackupFilesDir, name)
        context.getDatabasePath(name).copyTo(file)
        val chain = "chain-$name"
        context.getDatabasePath(name).copyTo(context.getDatabasePath(chain))
        helper.runMigrationsAndValidate(name, 2, true, MIGRATION_1_2).use { db ->
            verifyUpgrade(db, before, 2)
            assertTransferTriggers(db)
        }
        helper.runMigrationsAndValidate(chain, 3, true, MIGRATION_1_2, MIGRATION_2_3).use { db ->
            verifyUpgrade(db, before, 3)
            assertTransferTriggers(db)
        }
        val upgraded = VaultroidDatabase.open(context, name)
        try {
            val db = upgraded.openHelper.writableDatabase
            assertEquals(file.canonicalFile, File(requireNotNull(db.path)).canonicalFile)
            verifyUpgrade(db, before, 3)
            assertTransferTriggers(db)
        } finally {
            upgraded.close()
        }
    }

    private fun verifyUpgrade(db: SupportSQLiteDatabase, original: List<List<Any?>>, version: Int) {
        assertEquals(version, db.version)
        if (version == 3) db.query("SELECT 1 FROM cards").use { assertFalse(it.moveToFirst()) }
        assertTrue(original == snapshot(db))
        db.query("PRAGMA foreign_key_check").use { assertFalse(it.moveToFirst()) }
        db.query("SELECT 1 FROM transfer_operations UNION ALL SELECT 1 FROM demo_resets").use {
            assertFalse(it.moveToFirst())
        }
        val plan = db.query("""
            EXPLAIN QUERY PLAN SELECT transactionId FROM transactions INDEXED BY index_transactions_history
            WHERE provider='demo' AND ownerId='owner' AND bankId='bank' AND accountId='first'
            ORDER BY bookedSeconds DESC, bookedNanos DESC, transactionId ASC LIMIT 5
        """).use { cursor ->
            buildString { while (cursor.moveToNext()) append(cursor.getString(3)) }
        }
        assertTrue(plan.contains("index_transactions_history"))
        assertFalse(plan.contains("TEMP B-TREE"))
    }

    private fun snapshot(db: SupportSQLiteDatabase) = db.snapshotRows("accounts", "transactions")
}

internal fun SupportSQLiteDatabase.snapshotRows(vararg tables: String): List<List<Any?>> = tables.flatMap { table ->
    query("SELECT * FROM $table ORDER BY rowid").use { cursor ->
        buildList {
            while (cursor.moveToNext()) {
                add(List<Any?>(cursor.columnCount) { column ->
                    when (cursor.getType(column)) {
                        Cursor.FIELD_TYPE_NULL -> null
                        Cursor.FIELD_TYPE_INTEGER -> cursor.getLong(column)
                        Cursor.FIELD_TYPE_STRING -> cursor.getString(column)
                        Cursor.FIELD_TYPE_BLOB -> cursor.getBlob(column).toList()
                        else -> error("Unexpected storage class")
                    }
                })
            }
        }
    }
}
