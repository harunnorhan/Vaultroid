package io.github.harunnorhan.vaultroid.core.domain.auth

sealed interface AuthResult {
    data class Success(val identity: DemoIdentity) : AuthResult
    data object InvalidCredentials : AuthResult
}
