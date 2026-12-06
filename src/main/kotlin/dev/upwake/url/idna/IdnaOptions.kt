package dev.upwake.url.idna

import dev.upwake.url.internal.frozenSet
import java.util.EnumSet

/**
 * A UTS #46 processing flag. Processing is always nontransitional: transitional processing is deprecated by UTS #46.
 */
public enum class IdnaFlag {
    CHECK_HYPHENS,
    CHECK_BIDI,
    CHECK_JOINERS,
    USE_STD3_ASCII_RULES,

    /** Domain name and label length limits in ToASCII; the root label of a trailing dot is an error. */
    VERIFY_DNS_LENGTH,

    /** Keep labels with invalid Punycode instead of recording an error. */
    IGNORE_INVALID_PUNYCODE,
}

/**
 * The set of UTS #46 flags that are on.
 */
public class IdnaOptions private constructor(
    flags: Set<IdnaFlag>,
) {
    /** The flags that are on. */
    public val flags: Set<IdnaFlag> = flags.frozenSet()

    /** Whether [flag] is on. */
    public fun has(flag: IdnaFlag): Boolean = flag in flags

    /** Options with [flag] turned on. */
    public fun with(flag: IdnaFlag): IdnaOptions = IdnaOptions(flags + flag)

    /** Options with [flag] turned off. */
    public fun without(flag: IdnaFlag): IdnaOptions = IdnaOptions(flags - flag)

    override fun equals(other: Any?): Boolean = other is IdnaOptions && flags == other.flags

    override fun hashCode(): Int = flags.hashCode()

    override fun toString(): String = "IdnaOptions$flags"

    public companion object {
        /**
         * The flags of the UTS #46 conformance tests: CheckHyphens, CheckBidi, CheckJoiners, UseSTD3ASCIIRules and
         * VerifyDnsLength on, IgnoreInvalidPunycode off.
         */
        @JvmField
        public val DEFAULT: IdnaOptions =
            IdnaOptions(EnumSet.complementOf(EnumSet.of(IdnaFlag.IGNORE_INVALID_PUNYCODE)))

        /** Options with exactly the given flags on. */
        @JvmStatic
        public fun of(vararg flags: IdnaFlag): IdnaOptions = IdnaOptions(flags.toSet())
    }
}

/**
 * The output of a UTS #46 operation: the converted string, which is produced even on errors, and the errors.
 */
public class IdnaResult internal constructor(
    /** The converted domain name. */
    public val value: String,
    errors: Set<IdnaError>,
) {
    /** The recorded errors; empty on success. */
    public val errors: Set<IdnaError> = errors.frozenSet()

    /** `true` if no error was recorded. */
    public val isValid: Boolean get() = errors.isEmpty()

    override fun equals(other: Any?): Boolean = other is IdnaResult && value == other.value && errors == other.errors

    override fun hashCode(): Int = 31 * value.hashCode() + errors.hashCode()

    override fun toString(): String = if (isValid) value else "$value $errors"
}
