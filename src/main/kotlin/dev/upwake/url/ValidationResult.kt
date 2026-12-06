package dev.upwake.url

import dev.upwake.url.internal.frozenList

/**
 * The outcome of a validation: [Valid] with the parsed value or [Invalid] with the reasons.
 */
public sealed interface ValidationResult<out T : Any> {
    /** `true` for [Valid]. */
    public val isValid: Boolean

    /** The violations; empty for [Valid]. */
    public val violations: List<Violation>

    /** The parsed value, or `null` for [Invalid]. */
    public fun valueOrNull(): T?

    /**
     * The parsed value.
     *
     * @throws InvalidUrlException for [Invalid].
     */
    public fun orThrow(): T

    /** A successful validation. */
    public class Valid<out T : Any>(
        public val value: T,
    ) : ValidationResult<T> {
        override val isValid: Boolean get() = true

        override val violations: List<Violation> get() = emptyList()

        override fun valueOrNull(): T = value

        override fun orThrow(): T = value

        override fun equals(other: Any?): Boolean = other is Valid<*> && value == other.value

        override fun hashCode(): Int = value.hashCode()

        override fun toString(): String = "Valid($value)"
    }

    /** A failed validation with at least one violation. */
    public class Invalid(
        violations: List<Violation>,
    ) : ValidationResult<Nothing> {
        override val violations: List<Violation> = violations.frozenList()

        init {
            require(this.violations.isNotEmpty()) { "Invalid result needs at least one violation" }
        }

        override val isValid: Boolean get() = false

        override fun valueOrNull(): Nothing? = null

        override fun orThrow(): Nothing = throw InvalidUrlException(violations)

        override fun equals(other: Any?): Boolean = other is Invalid && violations == other.violations

        override fun hashCode(): Int = violations.hashCode()

        override fun toString(): String = "Invalid($violations)"
    }
}

/**
 * Thrown by [ValidationResult.orThrow] for an invalid value.
 */
public class InvalidUrlException(
    violations: List<Violation>,
) : IllegalArgumentException(message(violations)) {
    /** All violations of the failed validation. */
    public val violations: List<Violation> = violations.frozenList()

    private companion object {
        fun message(violations: List<Violation>): String {
            val first = violations.firstOrNull()?.toString() ?: "no violations"
            return if (violations.size > 1) "$first (and ${violations.size - 1} more)" else first
        }
    }
}
