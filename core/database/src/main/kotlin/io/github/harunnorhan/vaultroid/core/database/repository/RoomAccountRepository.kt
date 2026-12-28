package io.github.harunnorhan.vaultroid.core.database.repository

import io.github.harunnorhan.vaultroid.core.database.BankingReadGuard
import io.github.harunnorhan.vaultroid.core.database.dao.AccountDao
import io.github.harunnorhan.vaultroid.core.database.mapper.encodeIdentity
import io.github.harunnorhan.vaultroid.core.database.mapper.toDomain
import io.github.harunnorhan.vaultroid.core.domain.banking.Account
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountId
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountRepository
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Failure
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Success
import kotlinx.coroutines.flow.Flow

internal class RoomAccountRepository(
    private val guard: BankingReadGuard,
    private val dao: () -> AccountDao,
) : AccountRepository {
    override fun observeAccounts(): Flow<BankingResult<List<Account>>> =
        guard.observe({ dao().changes() }) { grant ->
            val accounts = dao().list(grant.provider, encodeIdentity(grant.ownerId))
            Success(accounts.map { it.toDomain() })
        }

    override suspend fun getAccount(id: AccountId): BankingResult<Account> = guard.read { grant ->
        val account = dao().find(
            grant.provider, encodeIdentity(grant.ownerId), encodeIdentity(id.bankId), encodeIdentity(id.value),
        )
        if (account == null) Failure.NotFound else Success(account.toDomain())
    }
}
