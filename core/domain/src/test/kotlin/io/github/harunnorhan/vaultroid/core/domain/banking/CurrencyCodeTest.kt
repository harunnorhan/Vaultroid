package io.github.harunnorhan.vaultroid.core.domain.banking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class CurrencyCodeTest {
    @Test
    fun supportedCodesHaveExplicitExponents() {
        val expected = mapOf("JPY" to 0, "EUR" to 2, "USD" to 2, "TRY" to 2, "KWD" to 3)
        assertEquals(expected, CurrencyCode.entries.associate { it.name to it.exponent })
        CurrencyCode.entries.forEach { assertEquals(it, CurrencyCode.fromCode(it.name)) }
    }

    @Test
    fun rejectsMalformedNoncanonicalAndUnsupportedCodes() {
        listOf("", " ", "EU", "EURO", "EU1", "eur", "Eur", " EUR", "EUR ", "ZZZ", "GBP").forEach { code ->
            assertThrows(IllegalArgumentException::class.java) { CurrencyCode.fromCode(code) }
        }
    }
}
