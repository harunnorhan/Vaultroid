package io.github.harunnorhan.vaultroid.core.domain.banking

import java.time.Instant

/** Opaque within a provider and owner. The display suffix is never a lookup key. */
data class CardId(val value: String) {
    init {
        require(value.isNotBlank()) { "Card ID must be nonblank" }
    }

    override fun toString() = "CardId(redacted)"
}

enum class CardType { Physical, Virtual }
enum class CardStatus { Active, Frozen }

/** Authorized snapshot. A null revision means conditional status changes are unsupported. */
data class Card(
    val id: CardId,
    val label: String,
    val displaySuffix: String,
    val type: CardType,
    val status: CardStatus,
    val account: Account,
    val updatedAt: Instant,
    val revision: Long?,
) {
    init {
        require(label.isNotBlank()) { "Card label must be nonblank" }
        require(displaySuffix.length == 4 && displaySuffix.all { it in '0'..'9' }) { "Invalid display suffix" }
        require(revision == null || revision >= 0) { "Invalid revision" }
    }

    val maskedAlias: String get() = "•••• $displaySuffix"

    override fun toString() = "Card(redacted)"
}
