package io.github.harunnorhan.vaultroid.core.database.repository

import io.github.harunnorhan.vaultroid.core.database.BankingSessionAccess.Grant
import io.github.harunnorhan.vaultroid.core.database.InvalidBankingData
import io.github.harunnorhan.vaultroid.core.database.checkAccess
import io.github.harunnorhan.vaultroid.core.database.dao.TransactionDao
import io.github.harunnorhan.vaultroid.core.database.mapper.encodeIdentity
import io.github.harunnorhan.vaultroid.core.database.mapper.toDomain
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountId
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingPreview
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Failure
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Success
import io.github.harunnorhan.vaultroid.core.domain.banking.Transaction

/** Account rows and history must never straddle a ledger commit. */
internal class BankingPreviewReader(private val dao: TransactionDao, private val grant: Grant) {
    suspend fun read(selected: AccountId?, limit: Int): BankingPreview = dao.readSnapshot { accounts ->
        grant.checkAccess()
        val owner = encodeIdentity(grant.ownerId)
        val histories = mutableMapOf<AccountId, BankingResult<List<Transaction>>>()
        val membership = accounts.list(grant.provider, owner).map { row ->
            val account = row.toDomain()
            if (account.ownerId != grant.ownerId || row.provider != grant.provider) throw InvalidBankingData()
            if (selected == null || selected == account.id) {
                grant.checkAccess()
                histories[account.id] = try {
                    val window = dao.snapshot(row.provider, owner, row.bankId, row.accountId, limit)
                    if (window.isEmpty()) Failure.NotFound else Success(window.mapNotNull { item ->
                        val entry = item.transaction?.toDomain() ?: return@mapNotNull null
                        if (entry.id.accountId != account.id || entry.amount.currency != account.currency) {
                            throw InvalidBankingData()
                        }
                        entry
                    })
                } catch (_: InvalidBankingData) {
                    // Isolate a malformed history without losing the other verified windows.
                    Failure.InvalidData
                }
            }
            account
        }
        grant.checkAccess()
        BankingPreview(membership, histories)
    }
}
