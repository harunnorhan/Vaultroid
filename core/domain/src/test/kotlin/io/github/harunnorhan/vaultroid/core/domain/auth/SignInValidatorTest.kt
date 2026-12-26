package io.github.harunnorhan.vaultroid.core.domain.auth

import io.github.harunnorhan.vaultroid.core.domain.auth.SignInValidator.IdentifierError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SignInValidatorTest {
    @Test
    fun missingFieldsAreDistinctFromMalformedInput() {
        assertEquals(IdentifierError.Required, SignInValidator.identifierError("   "))
        assertTrue(SignInValidator.isPasswordMissing(""))
        assertTrue(SignInValidator.isPasswordMissing("  "))
        assertFalse(SignInValidator.isPasswordMissing(" x "))
    }

    @Test
    fun acceptsTrimmedEmailAndFormattedPhone() {
        assertNull(SignInValidator.identifierError("  sample@example.invalid "))
        assertNull(SignInValidator.identifierError(" +1 (202) 555-0100 "))
        assertEquals("+12025550100", SignInValidator.normalizePhone("+1 (202) 555-0100"))
    }

    @Test
    fun rejectsMalformedEmailsAndPhoneNumbers() {
        listOf("x@", "a b@c.com", "a@b", "a@@b.com", "x@y..z", "1++555666", "123456", "1".repeat(16))
            .forEach { assertEquals(IdentifierError.InvalidFormat, SignInValidator.identifierError(it)) }
    }
}
