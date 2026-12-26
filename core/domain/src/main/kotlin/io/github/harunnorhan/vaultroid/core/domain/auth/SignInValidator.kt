package io.github.harunnorhan.vaultroid.core.domain.auth

object SignInValidator {
    enum class IdentifierError { Required, InvalidFormat }

    private val email = Regex("""[^@\s]+@[^@\s.]+(?:\.[^@\s.]+)+""")
    private val phone = Regex("""\+?[0-9]{7,15}""")

    fun identifierError(value: String): IdentifierError? {
        val identifier = value.trim()
        return when {
            identifier.isEmpty() -> IdentifierError.Required
            email.matches(identifier) || phone.matches(normalizePhone(identifier)) -> null
            else -> IdentifierError.InvalidFormat
        }
    }

    fun normalizePhone(value: String): String = value.filterNot { it in " ()-" }

    fun isPasswordMissing(value: String): Boolean = value.isBlank()
}
