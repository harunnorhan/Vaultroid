package io.github.harunnorhan.vaultroid.core.database

import io.github.harunnorhan.vaultroid.core.database.mapper.decodeIdentity
import io.github.harunnorhan.vaultroid.core.database.mapper.decodeTransactionId
import io.github.harunnorhan.vaultroid.core.database.mapper.encodeIdentity
import io.github.harunnorhan.vaultroid.core.database.mapper.encodeTransactionId
import java.util.Arrays
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class TransactionIdCodecTest {
    @Test
    fun writesRawBigEndianCodeUnitsWithoutReplacingSurrogatesOrStrippingBom() {
        val value = "\uFEFFA\u0000\uD800X\uDFFF"
        val bytes = byteArrayOf(-2, -1, 0, 65, 0, 0, -40, 0, 0, 88, -33, -1)
        assertArrayEquals(bytes, encodeTransactionId(value))
        assertEquals(value, decodeTransactionId(bytes))
    }

    @Test
    fun unsignedBlobOrderMatchesKotlinStringOrderIncludingPrefixesAndSupplementaryCharacters() {
        val ids = listOf("\uE000", "\uD800\uDC00", "\uD800", "\uDFFF", "a\u0000", "A", "a", " A ", "\uFFFF")
        val blobs = ids.map(::encodeTransactionId).sortedWith { a, b -> Arrays.compareUnsigned(a, b) }
        assertEquals(ids.sorted(), blobs.map(::decodeTransactionId))
    }

    @Test
    fun rejectsIncompleteCodeUnitsAndBlankTransactionIds() {
        for (bytes in listOf(byteArrayOf(), byteArrayOf(0, 65, 0), byteArrayOf(0, 32))) {
            assertThrows(InvalidBankingData::class.java) { decodeTransactionId(bytes) }
        }
    }

    @Test
    fun opaqueTextStorageIsReversibleAndHasOnlyOneEncodingPerValue() {
        val inputs = listOf(
            "", " ab ", " AB ", "~", "~AAE=", "\u0000", "\uD800", "\uDC00", "\uD800\uDC00",
            "e\u0301", "é", "\uFEFFA", "\uFFFEA",
        )
        val stored = inputs.map(::encodeIdentity)
        assertEquals(inputs.size, stored.distinct().size)
        assertEquals(inputs, stored.map(::decodeIdentity))
        assertEquals(" ab ", encodeIdentity(" ab "))
        for (malformed in listOf("~", "~?", "~AA==", "~AEE=", "A\u0000", "\uD800", "\uFEFFA", "\uFFFEA")) {
            assertThrows(InvalidBankingData::class.java) { decodeIdentity(malformed) }
        }
    }
}
