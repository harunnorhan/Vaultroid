package io.github.harunnorhan.vaultroid.core.database

import android.database.sqlite.SQLiteAccessPermException
import android.database.sqlite.SQLiteCantOpenDatabaseException
import android.database.sqlite.SQLiteConstraintException
import android.database.sqlite.SQLiteDatabaseCorruptException
import android.database.sqlite.SQLiteDatabaseLockedException
import android.database.sqlite.SQLiteDiskIOException
import android.database.sqlite.SQLiteFullException
import android.database.sqlite.SQLiteReadOnlyDatabaseException
import android.database.sqlite.SQLiteTableLockedException
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Failure
import java.io.IOException
import kotlinx.coroutines.CancellationException

internal class InvalidBankingData : Exception()
internal class MissingBankingRecord : Exception()

// Only classify expected storage failures. SQL mistakes, missing migrations and caller errors must surface.
internal fun Throwable.bankingFailure(): Failure = when (this) {
    is CancellationException -> throw this
    is MissingBankingRecord -> Failure.NotFound
    is InvalidBankingData, is SQLiteConstraintException, is SQLiteDatabaseCorruptException -> Failure.InvalidData
    is SQLiteReadOnlyDatabaseException, is SQLiteAccessPermException,
    is IOException, is SQLiteCantOpenDatabaseException, is SQLiteDatabaseLockedException,
    is SQLiteDiskIOException, is SQLiteFullException, is SQLiteTableLockedException -> Failure.Unavailable
    else -> throw this
}
