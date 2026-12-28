package io.github.harunnorhan.vaultroid.core.database.dao

import androidx.room.Embedded
import io.github.harunnorhan.vaultroid.core.database.InvalidBankingData
import io.github.harunnorhan.vaultroid.core.database.entity.TransactionEntity

/** The left join yields one null transaction for an existing account with no history, no rows for a missing account. */
internal class HistoryRow(@Embedded val transaction: TransactionEntity?, val validStorage: Boolean = true) {
    init {
        if (!validStorage) throw InvalidBankingData()
    }
}
