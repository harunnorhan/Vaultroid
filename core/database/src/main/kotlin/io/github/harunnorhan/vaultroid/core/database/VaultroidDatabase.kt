package io.github.harunnorhan.vaultroid.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import io.github.harunnorhan.vaultroid.core.database.dao.AccountDao
import io.github.harunnorhan.vaultroid.core.database.dao.TransactionDao
import io.github.harunnorhan.vaultroid.core.database.entity.AccountEntity
import io.github.harunnorhan.vaultroid.core.database.entity.TransactionEntity
import java.io.File

@Database(entities = [AccountEntity::class, TransactionEntity::class], version = 1, exportSchema = true)
internal abstract class VaultroidDatabase : RoomDatabase() {
    abstract fun accounts(): AccountDao
    abstract fun transactions(): TransactionDao

    companion object {
        fun open(context: Context, name: String = "vaultroid.db"): VaultroidDatabase {
            require(name.isNotBlank() && name != "." && name != ".." && name == File(name).name)
            val application = context.applicationContext
            val file = File(application.noBackupFilesDir, name)
            // Keep the database and SQLite sidecars together. Future versions require explicit migrations.
            return Room.databaseBuilder(application, VaultroidDatabase::class.java, file.absolutePath).build()
        }
    }
}
