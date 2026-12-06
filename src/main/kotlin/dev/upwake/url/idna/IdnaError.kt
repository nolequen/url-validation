package dev.upwake.url.idna

import dev.upwake.url.internal.frozenList

/**
 * A UTS #46 error, with the status codes of the Unicode conformance file `IdnaTestV2.txt`.
 *
 * Not an enum: codes may be added with new Unicode versions.
 */
public class IdnaError private constructor(
    /** The status code, for example `V3` or `B1`. */
    public val code: String,
    /** What the code checks. */
    public val description: String,
) {
    override fun equals(other: Any?): Boolean = other is IdnaError && code == other.code

    override fun hashCode(): Int = code.hashCode()

    override fun toString(): String = code

    public companion object {
        private val registry = LinkedHashMap<String, IdnaError>()

        private fun error(
            code: String,
            description: String,
        ): IdnaError = IdnaError(code, description).also { registry[code] = it }

        /** A label starting with `xn--` is not valid Punycode, contains non-ASCII, or decodes to ASCII only. */
        @JvmField
        public val P4: IdnaError = error("P4", "invalid Punycode label")

        /** The label is not in Normalization Form C. */
        @JvmField
        public val V1: IdnaError = error("V1", "label not in NFC")

        /** Hyphens in the third and fourth positions (CheckHyphens). */
        @JvmField
        public val V2: IdnaError = error("V2", "hyphens in the third and fourth positions")

        /** The label starts or ends with a hyphen (CheckHyphens). */
        @JvmField
        public val V3: IdnaError = error("V3", "leading or trailing hyphen")

        /** The label starts with `xn--` while CheckHyphens is off. */
        @JvmField
        public val V4: IdnaError = error("V4", "label starts with xn--")

        /** The label contains a full stop. */
        @JvmField
        public val V5: IdnaError = error("V5", "full stop in a label")

        /** The label starts with a combining mark. */
        @JvmField
        public val V6: IdnaError = error("V6", "leading combining mark")

        /** The label contains a disallowed code point. */
        @JvmField
        public val V7: IdnaError = error("V7", "disallowed code point")

        /** An ASCII code point other than a-z, 0-9 and hyphen (UseSTD3ASCIIRules). */
        @JvmField
        public val U1: IdnaError = error("U1", "ASCII character not allowed by STD3 rules")

        /** Punycode encoding failed, for example on an unpaired surrogate. */
        @JvmField
        public val A3: IdnaError = error("A3", "Punycode encoding failed")

        /** The domain name is empty or longer than 253 octets (VerifyDnsLength). */
        @JvmField
        public val A4_1: IdnaError = error("A4_1", "domain name length")

        /** A label is empty or longer than 63 octets (VerifyDnsLength). */
        @JvmField
        public val A4_2: IdnaError = error("A4_2", "label length")

        /** Bidi rule 1: the first character must have Bidi class L, R or AL. */
        @JvmField
        public val B1: IdnaError = error("B1", "bidi rule 1")

        /** Bidi rule 2: disallowed Bidi class in a right-to-left label. */
        @JvmField
        public val B2: IdnaError = error("B2", "bidi rule 2")

        /** Bidi rule 3: invalid end of a right-to-left label. */
        @JvmField
        public val B3: IdnaError = error("B3", "bidi rule 3")

        /** Bidi rule 4: both European and Arabic numbers in a right-to-left label. */
        @JvmField
        public val B4: IdnaError = error("B4", "bidi rule 4")

        /** Bidi rule 5: disallowed Bidi class in a left-to-right label. */
        @JvmField
        public val B5: IdnaError = error("B5", "bidi rule 5")

        /** Bidi rule 6: invalid end of a left-to-right label. */
        @JvmField
        public val B6: IdnaError = error("B6", "bidi rule 6")

        /** ZERO WIDTH NON-JOINER outside the contexts of RFC 5892, appendix A.1. */
        @JvmField
        public val C1: IdnaError = error("C1", "ContextJ rule for ZWNJ")

        /** ZERO WIDTH JOINER outside the context of RFC 5892, appendix A.2. */
        @JvmField
        public val C2: IdnaError = error("C2", "ContextJ rule for ZWJ")

        /** An empty label other than the root label, or an empty domain name. */
        @JvmField
        public val X4_2: IdnaError = error("X4_2", "empty label")

        /** All errors in declaration order. */
        @JvmStatic
        public fun all(): List<IdnaError> = registry.values.frozenList()

        /** The error with the given status [code], or `null`. */
        @JvmStatic
        public fun of(code: String): IdnaError? = registry[code]
    }
}
