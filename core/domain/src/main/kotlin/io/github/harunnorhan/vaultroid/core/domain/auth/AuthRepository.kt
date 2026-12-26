package io.github.harunnorhan.vaultroid.core.domain.auth

interface AuthRepository {
    suspend fun signIn(identifier: String, password: String): AuthResult
}
