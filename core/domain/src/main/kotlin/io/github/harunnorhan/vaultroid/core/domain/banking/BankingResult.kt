package io.github.harunnorhan.vaultroid.core.domain.banking

/** Expected read outcomes. Provider payloads and exceptions stay behind the repository boundary. */
sealed interface BankingResult<out T> {
    data class Success<T>(val value: T) : BankingResult<T> {
        override fun toString(): String = "Success(redacted)"
    }

    enum class Failure : BankingResult<Nothing> {
        NotFound,
        Unauthorized,
        Forbidden,
        NotConfigured,
        Offline,
        Timeout,
        RateLimited,
        InvalidData,
        Unavailable,
    }
}
