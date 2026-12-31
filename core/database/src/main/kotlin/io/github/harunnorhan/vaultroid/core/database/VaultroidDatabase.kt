package io.github.harunnorhan.vaultroid.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import io.github.harunnorhan.vaultroid.core.database.dao.AccountDao
import io.github.harunnorhan.vaultroid.core.database.dao.CardDao
import io.github.harunnorhan.vaultroid.core.database.dao.DemoResetDao
import io.github.harunnorhan.vaultroid.core.database.dao.TransactionDao
import io.github.harunnorhan.vaultroid.core.database.dao.TransferOperationDao
import io.github.harunnorhan.vaultroid.core.database.entity.AccountEntity
import io.github.harunnorhan.vaultroid.core.database.entity.CardEntity
import io.github.harunnorhan.vaultroid.core.database.entity.DemoResetEntity
import io.github.harunnorhan.vaultroid.core.database.entity.TransactionEntity
import io.github.harunnorhan.vaultroid.core.database.entity.TransferOperationEntity
import java.io.File

@Database(
    entities = [
        AccountEntity::class, TransactionEntity::class, TransferOperationEntity::class, DemoResetEntity::class,
        CardEntity::class,
    ],
    version = 3,
    exportSchema = true,
)
internal abstract class VaultroidDatabase : RoomDatabase() {
    abstract fun accounts(): AccountDao
    abstract fun cards(): CardDao
    abstract fun transactions(): TransactionDao
    abstract fun operations(): TransferOperationDao
    abstract fun resets(): DemoResetDao

    companion object {
        fun open(context: Context, name: String = "vaultroid.db"): VaultroidDatabase {
            require(name.isNotBlank() && name != "." && name != ".." && name == File(name).name)
            val application = context.applicationContext
            val file = File(application.noBackupFilesDir, name)
            // Keep the database and SQLite sidecars together. Future versions require explicit migrations.
            return Room.databaseBuilder(application, VaultroidDatabase::class.java, file.absolutePath)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .addCallback(TransferIntegrity)
                .build()
        }
    }
}
