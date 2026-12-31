package io.github.harunnorhan.vaultroid.core.database.demo

import io.github.harunnorhan.vaultroid.core.database.DemoBankingStore
import io.github.harunnorhan.vaultroid.core.database.entity.CardEntity
import io.github.harunnorhan.vaultroid.core.database.mapper.encodeIdentity
import java.time.Instant

/** Static fictional metadata. The linked account supplies its own label, currency and balances. */
internal object DemoCardFixtures {
    const val OWNER = "demo-reviewer"
    private val snapshot = Instant.parse("2026-12-01T10:00:00Z")

    val cards = listOf(
        card("dc-01", "everyday", "Everyday Debit", "1042", "PHYSICAL"),
        card("dc-02", "travel", "Travel Virtual Debit", "7306", "VIRTUAL"),
    )

    private fun card(id: String, account: String, label: String, suffix: String, type: String) = CardEntity(
        provider = DemoBankingStore.PROVIDER,
        ownerId = encodeIdentity(OWNER),
        cardId = encodeIdentity(id),
        bankId = encodeIdentity("demo-bank"),
        accountId = encodeIdentity(account),
        label = label,
        displaySuffix = suffix,
        cardType = type,
        status = "ACTIVE",
        revision = 0,
        updatedSeconds = snapshot.epochSecond,
        updatedNanos = snapshot.nano.toLong(),
    )
}
