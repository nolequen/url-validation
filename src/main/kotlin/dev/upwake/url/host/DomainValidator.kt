package dev.upwake.url.host

import dev.upwake.url.Preset
import dev.upwake.url.Span
import dev.upwake.url.ValidationResult
import dev.upwake.url.internal.domain.DomainChecker

/**
 * Validates DNS names outside URLs: UTS #46 processing, labels and lengths, numeric names, TLD and special-use names.
 * Violations have the component [dev.upwake.url.Component.HOST] and spans in the given name.
 *
 * Immutable and thread-safe.
 *
 * @throws IllegalArgumentException if the policy uses [HostSyntax.REG_NAME], which has no DNS rules to check.
 */
public class DomainValidator(
    public val policy: DomainPolicy,
) {
    private val checker: DomainChecker

    init {
        require(policy.syntax != HostSyntax.REG_NAME) { "DomainValidator needs LDH or LDH_UNDERSCORE syntax, but syntax=REG_NAME" }
        checker = DomainChecker(policy)
    }

    /** Validates [name], for example `bücher.de` or `example.com.`. */
    public fun validate(name: String): ValidationResult<Host.Domain> {
        val outcome = checker.check(name, name, Span(0, name.length))
        val domain = outcome.domain ?: return ValidationResult.Invalid(outcome.violations)
        return ValidationResult.Valid(domain)
    }

    /** Whether [name] is valid. */
    public fun isValid(name: String): Boolean = validate(name).isValid

    public companion object {
        /**
         * A validator with the domain rules of [preset].
         *
         * @throws IllegalArgumentException for [Preset.RFC3986], which has no DNS rules.
         */
        @JvmStatic
        public fun of(preset: Preset): DomainValidator = DomainValidator(DomainPolicy.of(preset))
    }
}
