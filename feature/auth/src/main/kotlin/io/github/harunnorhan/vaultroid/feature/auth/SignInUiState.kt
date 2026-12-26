package io.github.harunnorhan.vaultroid.feature.auth

import io.github.harunnorhan.vaultroid.core.domain.auth.DemoIdentity
import io.github.harunnorhan.vaultroid.core.domain.auth.SignInValidator
import java.util.UUID

class DemoSession internal constructor(val identity: DemoIdentity) {
    // Used only to separate navigation stacks, including successive grants to the same identity.
    val generation: String = UUID.randomUUID().toString()
}

data class SignInUiState(
    val identifierError: SignInValidator.IdentifierError? = null,
    val passwordMissing: Boolean = false,
    val invalidCredentials: Boolean = false,
    val isSubmitting: Boolean = false,
    val resetCount: Long = 0L,
    val session: DemoSession? = null,
)
