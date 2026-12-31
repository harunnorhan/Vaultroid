package io.github.harunnorhan.vaultroid.core.domain.banking

import kotlinx.coroutines.flow.Flow

/** Every decision carries the provider's current, authorized snapshot. */
data class CardStatusDecision(val card: Card, val outcome: Outcome) {
    enum class Outcome { Applied, AlreadyAtTarget, StaleRevision, Unsupported }

    override fun toString() = "CardStatusDecision($outcome, redacted)"
}

/**
 * Bound to the original authorization. Missing and out-of-scope IDs both yield NotFound.
 * Observe independent snapshots and propagate cancellation. Never substitute another provider.
 */
interface CardRepository {
    fun observeCards(): Flow<BankingResult<List<Card>>>

    suspend fun getCard(id: CardId): BankingResult<Card>

    /**
     * Only for a reviewed change on a provider supporting conditional writes. Return Unsupported
     * when unavailable. An already satisfied target takes precedence over a stale revision and
     * changes nothing. Otherwise a different revision requires fresh review. After uncertain
     * delivery, check getCard before accepting another decision.
     */
    suspend fun setCardStatus(
        id: CardId,
        target: CardStatus,
        expectedRevision: Long,
    ): BankingResult<CardStatusDecision>
}
