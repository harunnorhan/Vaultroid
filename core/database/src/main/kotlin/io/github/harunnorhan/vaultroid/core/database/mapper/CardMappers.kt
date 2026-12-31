package io.github.harunnorhan.vaultroid.core.database.mapper

import io.github.harunnorhan.vaultroid.core.database.demo.DemoCardFixtures
import io.github.harunnorhan.vaultroid.core.database.entity.CardEntity
import io.github.harunnorhan.vaultroid.core.domain.banking.Account
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountId
import io.github.harunnorhan.vaultroid.core.domain.banking.Card
import io.github.harunnorhan.vaultroid.core.domain.banking.CardId
import io.github.harunnorhan.vaultroid.core.domain.banking.CardStatus
import io.github.harunnorhan.vaultroid.core.domain.banking.CardType

internal fun CardStatus.storageValue() = when (this) {
    CardStatus.Active -> "ACTIVE"
    CardStatus.Frozen -> "FROZEN"
}

internal fun CardEntity.toDomain(account: Account): Card = readPersisted {
    // Issuance and relinking are unsupported. Reject substituted metadata, including display aliases.
    val seed = requireNotNull(DemoCardFixtures.cards.singleOrNull { it.cardId == cardId })
    require(copy(
        status = seed.status, revision = seed.revision,
        updatedSeconds = seed.updatedSeconds, updatedNanos = seed.updatedNanos,
    ) == seed)
    require(account.ownerId == decodeIdentity(ownerId))
    require(account.id == AccountId(decodeIdentity(bankId), decodeIdentity(accountId)))
    // Every committed change switches between the two possible states. A pristine row must be exact.
    require(revision >= 0 && (revision != 0L || this == seed))
    val current = if (revision % 2 == 0L) CardStatus.Active else CardStatus.Frozen
    require(status == current.storageValue())
    Card(
        id = CardId(decodeIdentity(cardId)),
        label = label,
        displaySuffix = displaySuffix,
        type = when (cardType) {
            "PHYSICAL" -> CardType.Physical
            "VIRTUAL" -> CardType.Virtual
            else -> throw IllegalArgumentException("Invalid card type")
        },
        status = current,
        account = account,
        updatedAt = readInstant(updatedSeconds, updatedNanos),
        revision = revision,
    )
}
