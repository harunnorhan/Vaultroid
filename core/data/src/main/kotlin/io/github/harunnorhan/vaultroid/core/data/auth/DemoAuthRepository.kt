package io.github.harunnorhan.vaultroid.core.data.auth

import io.github.harunnorhan.vaultroid.core.domain.auth.AuthRepository
import io.github.harunnorhan.vaultroid.core.domain.auth.AuthResult
import io.github.harunnorhan.vaultroid.core.domain.auth.DemoIdentity
import io.github.harunnorhan.vaultroid.core.domain.auth.SignInValidator

class DemoAuthRepository : AuthRepository {
    override suspend fun signIn(identifier: String, password: String): AuthResult {
        val input = identifier.trim()
        val matches = input.equals(DemoAuthFixture.email, ignoreCase = true) ||
            SignInValidator.normalizePhone(input) == DemoAuthFixture.phone
        return if (matches && password == DemoAuthFixture.password) {
            AuthResult.Success(DemoIdentity("demo-reviewer"))
        } else {
            AuthResult.InvalidCredentials
        }
    }
}
