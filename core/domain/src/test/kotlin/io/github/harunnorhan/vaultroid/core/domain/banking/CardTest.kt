package io.github.harunnorhan.vaultroid.core.domain.banking

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class CardTest {
    private val account = Account(
        AccountId("bank", "current"), "reviewer", "Current", CurrencyCode.TRY,
        Money(25, CurrencyCode.TRY), null, Instant.EPOCH,
    )
    private val card = Card(
        CardId("opaque/key"), "Sample", "0045", CardType.Physical, CardStatus.Active, account, Instant.EPOCH, 0,
    )

    @Test
    fun aliasKeepsLeadingZerosAndDoesNotIdentifyTheCard() {
        assertEquals("•••• 0045", card.maskedAlias)
        val other = card.copy(id = CardId("second"))
        assertEquals(card.maskedAlias, other.maskedAlias)
        assertNotEquals(card.id, other.id)
        assertEquals(account.id, card.account.id)
        assertEquals("CardId(redacted)", card.id.toString())
        assertEquals("Card(redacted)", card.toString())
        assertEquals(
            "CardStatusDecision(Applied, redacted)",
            CardStatusDecision(card, CardStatusDecision.Outcome.Applied).toString(),
        )
    }

    @Test
    fun invalidFieldsAreRejectedAndUnversionedProvidersRemainRepresentable() {
        assertThrows(IllegalArgumentException::class.java) { CardId(" ") }
        assertThrows(IllegalArgumentException::class.java) { card.copy(label = " ") }
        for (suffix in listOf("", "123", "12345", "12٣4", "12 4", "123a")) {
            assertThrows(IllegalArgumentException::class.java) { card.copy(displaySuffix = suffix) }
        }
        assertThrows(IllegalArgumentException::class.java) { card.copy(revision = -1) }
        assertEquals(null, card.copy(revision = null).revision)
        assertEquals(Long.MAX_VALUE, card.copy(revision = Long.MAX_VALUE).revision)
    }
}
