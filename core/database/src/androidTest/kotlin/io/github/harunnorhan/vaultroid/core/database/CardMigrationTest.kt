package io.github.harunnorhan.vaultroid.core.database

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.harunnorhan.vaultroid.core.database.demo.DemoCardFixtures
import io.github.harunnorhan.vaultroid.core.domain.auth.DemoIdentity
import java.io.File
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CardMigrationTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    @get:Rule val helper = MigrationTestHelper(instrumentation, VaultroidDatabase::class.java)

    @Test
    fun populatedV2KeepsEveryLedgerRowIndexTriggerAndResetBeforeAuthorizedFirstFill() = runBlocking {
        val name = "cards-${UUID.randomUUID()}.db"
        val context = instrumentation.targetContext
        val before = helper.createDatabase(name, 2).use { db ->
            // Exported Room JSON lacks the production callbacks. The shared behavioral probe also
            // leaves linked transactions, completed and rejected operations in a separate partition.
            TransferIntegrity.install(db)
            assertTransferTriggers(db)
            db.execSQL("INSERT INTO demo_resets VALUES ('legacy', 'test', 'existing-ticket')")
            db.execSQL("""
                INSERT INTO accounts VALUES
                ('demo','demo-reviewer','demo-bank','everyday','Renamed','TRY',-95,NULL,2,3),
                ('demo','demo-reviewer','demo-bank','travel','Travel','EUR',4200,4000,4,5)
            """)
            db.snapshotLedger() to db.ledgerDefinitions()
        }
        val file = File(context.noBackupFilesDir, name)
        context.getDatabasePath(name).copyTo(file)
        fun verify(db: SupportSQLiteDatabase) {
            assertEquals(3, db.version)
            assertTrue(before.first == db.snapshotLedger())
            assertEquals(before.second, db.ledgerDefinitions())
            TransferIntegrity.onOpen(db)
            db.query("PRAGMA foreign_key_check").use { assertFalse(it.moveToFirst()) }
            db.query("SELECT 1 FROM cards").use { assertFalse(it.moveToFirst()) }
        }
        helper.runMigrationsAndValidate(name, 3, true, MIGRATION_2_3).use(::verify)
        val db = VaultroidDatabase.open(context, name)
        try {
            val sql = db.openHelper.writableDatabase
            verify(sql)
            assertEquals(file.canonicalFile, File(requireNotNull(sql.path)).canonicalFile)
            val store = DemoBankingStore(lazyOf(db), this)
            val grant = LedgerGrant()
            store.onGranted(DemoIdentity(grant.ownerId), grant)
            assertEquals(LedgerAccess.Ready, store.openLedger(grant, false))
            val cards = store.cards(grant).observeCards().first().verified()
            assertEquals(2, cards.size)
            assertTrue(cards.all { it.revision == 0L })
            assertEquals("Renamed", cards.first().account.label)
            assertEquals(DemoCardFixtures.cards, db.cards().list(grant.provider, grant.ownerId).map { it.card })
            assertTrue(before.first == sql.snapshotLedger())
        } finally {
            db.close()
        }
    }

    @Test
    fun v2UpgradeStillEnforcesEveryTransferTrigger() {
        val name = "triggers-${UUID.randomUUID()}.db"
        helper.createDatabase(name, 2).use { TransferIntegrity.install(it) }
        helper.runMigrationsAndValidate(name, 3, true, MIGRATION_2_3).use { assertTransferTriggers(it) }
    }

    private fun SupportSQLiteDatabase.ledgerDefinitions() = query("""
        SELECT sql FROM sqlite_master WHERE type IN ('index','trigger')
          AND tbl_name IN ('accounts','transactions','transfer_operations','demo_resets')
          AND sql IS NOT NULL ORDER BY name
    """).use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.getString(0)) } }
}

internal fun SupportSQLiteDatabase.snapshotLedger() =
    snapshotRows("accounts", "transactions", "transfer_operations", "demo_resets")
