package io.github.harunnorhan.vaultroid.feature.cards

import io.github.harunnorhan.vaultroid.core.domain.banking.CardStatus
import io.github.harunnorhan.vaultroid.core.domain.banking.CardType
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode
import java.time.Instant

enum class CardsContent { Loading, Ready, Empty, Missing, Unavailable, Error, Invalidated }

data class CardUi(
    val key: Long,
    val label: String,
    val alias: String,
    val type: CardType,
    val status: CardStatus,
    val accountLabel: String,
    val currency: CurrencyCode,
    val updatedAt: Instant,
    val canChangeStatus: Boolean = true,
) {
    override fun toString() = "CardUi(redacted)"
}

sealed interface CardAction {
    data object Idle : CardAction
    data class Confirming(val target: CardStatus, val request: Long) : CardAction {
        override fun toString() = "Confirming(redacted)"
    }
    data object Submitting : CardAction
    data object Applied : CardAction
    data object Changed : CardAction
    data object Failed : CardAction
    data object Reconciling : CardAction
    data object Unresolved : CardAction
}

data class CardsUiState(
    val content: CardsContent = CardsContent.Loading,
    val cards: List<CardUi> = emptyList(),
    val selectedKey: Long? = null,
    val details: Boolean = false,
    val action: CardAction = CardAction.Idle,
    val generation: Long = 0,
) {
    val canSelect: Boolean get() = action != CardAction.Submitting && action != CardAction.Reconciling &&
        action != CardAction.Unresolved
    val selected: CardUi? get() = cards.firstOrNull { it.key == selectedKey }

    override fun toString() = "CardsUiState($content, redacted)"
}
