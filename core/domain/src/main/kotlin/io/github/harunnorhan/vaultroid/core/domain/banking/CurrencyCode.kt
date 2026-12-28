package io.github.harunnorhan.vaultroid.core.domain.banking

/** Supported ISO 4217 codes and their minor-unit exponents, independent of device currency data. */
enum class CurrencyCode(val exponent: Int) {
    JPY(0),
    EUR(2),
    USD(2),
    TRY(2),
    KWD(3);

    companion object {
        /** Accepts only an exact, uppercase code from the supported set. */
        fun fromCode(code: String): CurrencyCode =
            entries.firstOrNull { it.name == code }
                ?: throw IllegalArgumentException("Unsupported currency code")
    }
}
