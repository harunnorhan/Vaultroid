package io.github.harunnorhan.vaultroid.navigation

import io.github.harunnorhan.vaultroid.core.domain.banking.CardId
import kotlinx.serialization.Serializable

@Serializable
internal data object CardsOverview

/** An opaque lookup key. The live grant and current membership determine access. */
@Serializable
internal data class CardDetails(val card: String) {
    constructor(id: CardId) : this(encodeRoutePart(id.value))

    fun cardId(): CardId? = decodeRoutePart(card)?.let(::CardId)

    override fun toString() = "CardDetails(redacted)"
}
