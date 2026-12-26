package io.github.harunnorhan.vaultroid.core.data.auth

import io.github.harunnorhan.vaultroid.core.domain.auth.AuthResult
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DemoAuthRepositoryTest {
    private val repository = DemoAuthRepository()
    private val fixture = DemoAuthFixture

    @Test
    fun emailAndPhoneGrantTheSameRepeatableSyntheticIdentity() = runTest {
        val result = repository.signIn(fixture.email, fixture.password)
        assertTrue(result is AuthResult.Success)
        assertEquals(result, repository.signIn(" " + fixture.email.uppercase() + " ", fixture.password))
        assertEquals(result, repository.signIn(fixture.phone.chunked(3).joinToString("-"), fixture.password))
        assertEquals(result, DemoAuthRepository().signIn(fixture.email, fixture.password))
    }

    @Test
    fun mismatchNeverGrantsAccessOrRevealsWhichFieldFailed() = runTest {
        assertEquals(AuthResult.InvalidCredentials, repository.signIn("other@example.invalid", fixture.password))
        assertEquals(AuthResult.InvalidCredentials, repository.signIn(fixture.email, ""))
        assertEquals(AuthResult.InvalidCredentials, repository.signIn("", ""))
    }

    @Test
    fun passwordComparisonPreservesWhitespaceAndCase() = runTest {
        assertEquals(AuthResult.InvalidCredentials, repository.signIn(fixture.email, fixture.password + " "))
        assertEquals(AuthResult.InvalidCredentials, repository.signIn(fixture.email, fixture.password.uppercase()))
    }
}
