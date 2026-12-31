package io.github.harunnorhan.vaultroid.core.database

import io.github.harunnorhan.vaultroid.core.database.demo.DemoBankingFixtures
import io.github.harunnorhan.vaultroid.core.database.demo.DemoCardFixtures
import io.github.harunnorhan.vaultroid.core.database.mapper.toDomain
import io.github.harunnorhan.vaultroid.core.domain.banking.CardStatus
import io.github.harunnorhan.vaultroid.core.domain.banking.CardType
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class CardMappersTest {
    private val row = DemoCardFixtures.cards.first()
    private val accounts = DemoBankingFixtures(DemoCardFixtures.OWNER).accounts
    private val everyday = accounts.single { it.id.value == "everyday" }

    @Test
    fun fictionalMetadataStaysSeparateFromLiveAccountInformationAndDiagnostics() {
        val renamed = everyday.copy(label = "Revised account")
        val physical = row.toDomain(renamed)
        assertEquals(renamed, physical.account)
        assertEquals(CardType.Physical, physical.type)
        assertEquals("•••• 1042", physical.maskedAlias)
        assertEquals(Instant.parse("2026-12-01T10:00:00Z"), physical.updatedAt)
        val travel = accounts.single { it.id.value == "travel" }
        val virtual = DemoCardFixtures.cards.last().toDomain(travel)
        assertEquals(CardType.Virtual, virtual.type)
        assertEquals("•••• 7306", virtual.maskedAlias)
        assertEquals("CardEntity(redacted)", row.toString())
    }

    @Test
    fun revisionRecordsTransitionsEvenWhenStatusReturnsToActive() {
        val frozen = row.copy(status = "FROZEN", revision = 1, updatedSeconds = -1, updatedNanos = 999_999_999)
        assertEquals(CardStatus.Frozen, frozen.toDomain(everyday).status)
        assertEquals(Instant.ofEpochSecond(-1, 999_999_999), frozen.toDomain(everyday).updatedAt)
        val restored = row.copy(revision = 2).toDomain(everyday)
        assertEquals(CardStatus.Active, restored.status)
        assertEquals(2L, restored.revision)
    }

    @Test
    fun invalidStorageCannotReassignAnAliasAccountOrMutationHistory() {
        listOf(
            row.copy(provider = "different"), row.copy(ownerId = "other"), row.copy(cardId = "unknown"),
            row.copy(bankId = "bank"), row.copy(accountId = "travel"), row.copy(label = "Changed"),
            row.copy(displaySuffix = "9999"), row.copy(cardType = "VIRTUAL"), row.copy(status = "unknown"),
            row.copy(status = "FROZEN"), row.copy(revision = -2), row.copy(revision = 1),
            row.copy(updatedSeconds = 0), row.copy(revision = 2, updatedSeconds = Long.MAX_VALUE),
            row.copy(revision = 2, updatedNanos = 1_000_000_000),
        ).forEach { invalid ->
            assertThrows(InvalidBankingData::class.java) { invalid.toDomain(everyday) }
        }
        assertThrows(InvalidBankingData::class.java) { row.toDomain(everyday.copy(ownerId = "other")) }
        assertThrows(InvalidBankingData::class.java) { row.toDomain(accounts.last()) }
    }
}
