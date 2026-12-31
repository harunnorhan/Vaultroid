package io.github.harunnorhan.vaultroid.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

// Leave the existing ledger, reset tickets and transfer triggers intact. Seeding requires a live grant.
internal val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE cards (
                provider TEXT NOT NULL, ownerId TEXT NOT NULL, cardId TEXT NOT NULL,
                bankId TEXT NOT NULL, accountId TEXT NOT NULL, label TEXT NOT NULL,
                displaySuffix TEXT NOT NULL, cardType TEXT NOT NULL, status TEXT NOT NULL,
                revision INTEGER NOT NULL, updatedSeconds INTEGER NOT NULL, updatedNanos INTEGER NOT NULL,
                PRIMARY KEY (provider, ownerId, cardId),
                FOREIGN KEY (provider, ownerId, bankId, accountId)
                    REFERENCES accounts(provider, ownerId, bankId, accountId) ON UPDATE NO ACTION ON DELETE NO ACTION
            )
        """)
        db.execSQL("""
            CREATE INDEX index_cards_account ON cards(provider, ownerId, bankId, accountId)
        """)
    }
}
