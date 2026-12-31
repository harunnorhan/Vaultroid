package io.github.harunnorhan.vaultroid.navigation

import io.github.harunnorhan.vaultroid.core.domain.banking.CardId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CardRoutesTest {
    @Test
    fun roundTripsOnlyCanonicalOpaqueKeys() {
        for (value in listOf("null", "a/b?c&%", "test\u0000\uD800")) {
            val id = CardId(value)
            val route = CardDetails(id)
            assertEquals(id, route.cardId())
            assertEquals("CardDetails(redacted)", route.toString())
            assertNull(CardDetails(route.card + "=").cardId())
        }
        for (bad in listOf("", "_", "_AA", "_!", "null", "1042", encodeRoutePart(" "))) {
            assertNull(CardDetails(bad).cardId())
        }
    }
}
