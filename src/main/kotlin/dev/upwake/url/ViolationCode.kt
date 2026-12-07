package dev.upwake.url

import dev.upwake.url.internal.frozenList

/**
 * A stable identifier of a [Violation]: either one of the built-in [StandardCode]s or a [CustomCode] of a user rule.
 */
public sealed interface ViolationCode {
    /** Dot-separated identifier, for example `domain.tld_unknown`. */
    public val id: String
}

/**
 * Built-in violation codes.
 *
 * Not an enum on purpose: new codes are added in minor versions, and an enum constant added later would break
 * exhaustive `when` expressions in user code. After 1.0 the [id] of a code is neither renamed nor removed without
 * a major version.
 *
 * The documented argument keys of a code are listed next to it; every violation of the code carries them.
 */
public class StandardCode private constructor(
    override val id: String,
) : ViolationCode {
    override fun equals(other: Any?): Boolean = this === other || other is StandardCode && id == other.id

    override fun hashCode(): Int = id.hashCode()

    override fun toString(): String = id

    public companion object {
        private val registry = LinkedHashMap<String, StandardCode>()

        private fun code(id: String): StandardCode = StandardCode(id).also { registry[id] = it }

        /** The input is longer than the policy allows. Arguments: `limit`, `value` (length in UTF-8 octets). */
        @JvmField
        public val INPUT_TOO_LONG: StandardCode = code("input.too_long")

        /** A C0 control character or DEL. Arguments: `value` (code point as `U+XXXX`). */
        @JvmField
        public val INPUT_CONTROL_CHAR: StandardCode = code("input.control_char")

        /** A bidirectional formatting character, forbidden by RFC 3987, section 4.1. Arguments: `value`. */
        @JvmField
        public val INPUT_BIDI_CONTROL: StandardCode = code("input.bidi_control")

        /** The input is not an absolute URI: there is no scheme. */
        @JvmField
        public val SYNTAX_SCHEME_MISSING: StandardCode = code("syntax.scheme_missing")

        /** A character not allowed in a scheme. Arguments: `value`. */
        @JvmField
        public val SYNTAX_SCHEME_CHAR: StandardCode = code("syntax.scheme_char")

        /** A character not allowed in the user information or host. Arguments: `value`. */
        @JvmField
        public val SYNTAX_AUTHORITY_CHAR: StandardCode = code("syntax.authority_char")

        /** A character other than a digit in the port. Arguments: `value`. */
        @JvmField
        public val SYNTAX_PORT_CHAR: StandardCode = code("syntax.port_char")

        /** A character not allowed in the path. Arguments: `value`. */
        @JvmField
        public val SYNTAX_PATH_CHAR: StandardCode = code("syntax.path_char")

        /** A character not allowed in the query. Arguments: `value`. */
        @JvmField
        public val SYNTAX_QUERY_CHAR: StandardCode = code("syntax.query_char")

        /** A character not allowed in the fragment. Arguments: `value`. */
        @JvmField
        public val SYNTAX_FRAGMENT_CHAR: StandardCode = code("syntax.fragment_char")

        /** A `%` not followed by two hexadecimal digits. Arguments: `value`. */
        @JvmField
        public val SYNTAX_PCT_ENCODING: StandardCode = code("syntax.pct_encoding")

        /** A malformed IPv6 address in brackets. Arguments: `value`. */
        @JvmField
        public val SYNTAX_IPV6: StandardCode = code("syntax.ipv6")

        /** A malformed IPvFuture address in brackets. Arguments: `value`. */
        @JvmField
        public val SYNTAX_IPVFUTURE: StandardCode = code("syntax.ipvfuture")

        /** A malformed IPv6 zone identifier (RFC 6874). Arguments: `value`. */
        @JvmField
        public val SYNTAX_ZONE_ID: StandardCode = code("syntax.zone_id")

        /** The scheme is not allowed by the policy. Arguments: `value`. */
        @JvmField
        public val SCHEME_NOT_ALLOWED: StandardCode = code("scheme.not_allowed")

        /** The scheme requires an authority (`//host`), or a non-empty host. Arguments: `value` (scheme). */
        @JvmField
        public val AUTHORITY_REQUIRED: StandardCode = code("authority.required")

        /** The scheme does not allow an authority. Arguments: `value` (scheme). */
        @JvmField
        public val AUTHORITY_FORBIDDEN: StandardCode = code("authority.forbidden")

        /** User information is not allowed. */
        @JvmField
        public val USERINFO_FORBIDDEN: StandardCode = code("userinfo.forbidden")

        /** User information may contain a user name only, not a password. */
        @JvmField
        public val USERINFO_PASSWORD_FORBIDDEN: StandardCode = code("userinfo.password_forbidden")

        /** The host type is not allowed. Arguments: `value` (one of `DOMAIN`, `IPV4`, `IPV6`, `IP_FUTURE`). */
        @JvmField
        public val HOST_TYPE_NOT_ALLOWED: StandardCode = code("host.type_not_allowed")

        /** Percent-encoding in the host is not allowed. Arguments: `value` (host). */
        @JvmField
        public val HOST_PCT_ENCODED: StandardCode = code("host.pct_encoded")

        /** The host is a numeric IPv4 form such as `127.1` or `0x7f.0.0.1`. Arguments: `value` (host). */
        @JvmField
        public val HOST_NUMERIC_IPV4: StandardCode = code("host.numeric_ipv4")

        /** IPv6 zone identifiers are not allowed. Arguments: `value` (decoded zone identifier). */
        @JvmField
        public val HOST_ZONE_ID_FORBIDDEN: StandardCode = code("host.zone_id_forbidden")

        /** The domain name is longer than 253 octets in ASCII form. Arguments: `value`, `limit`. */
        @JvmField
        public val DOMAIN_TOO_LONG: StandardCode = code("domain.too_long")

        /** The domain name has an empty label. Arguments: `value`. */
        @JvmField
        public val DOMAIN_LABEL_EMPTY: StandardCode = code("domain.label_empty")

        /** A label is longer than 63 octets in ASCII form. Arguments: `label`, `limit`. */
        @JvmField
        public val DOMAIN_LABEL_TOO_LONG: StandardCode = code("domain.label_too_long")

        /** A label contains a character the host syntax does not allow. Arguments: `label`, `value`. */
        @JvmField
        public val DOMAIN_LABEL_CHAR: StandardCode = code("domain.label_char")

        /** A label starts or ends with a hyphen, or has hyphens in the third and fourth positions. Arguments: `label`. */
        @JvmField
        public val DOMAIN_LABEL_HYPHEN: StandardCode = code("domain.label_hyphen")

        /** The last label is numeric (`a.123`, `foo.0x1`): such a name is never a domain. Arguments: `label`. */
        @JvmField
        public val DOMAIN_NUMERIC_TLD: StandardCode = code("domain.numeric_tld")

        /** Single-label names are not allowed. Arguments: `value`. */
        @JvmField
        public val DOMAIN_SINGLE_LABEL: StandardCode = code("domain.single_label")

        /** A trailing dot is not allowed. Arguments: `value`. */
        @JvmField
        public val DOMAIN_TRAILING_DOT: StandardCode = code("domain.trailing_dot")

        /** The top-level domain is not in the allowed set. Arguments: `label`. */
        @JvmField
        public val DOMAIN_TLD_UNKNOWN: StandardCode = code("domain.tld_unknown")

        /** The name is a special-use domain name the policy denies. Arguments: `entry` (registry name), `value`. */
        @JvmField
        public val DOMAIN_SPECIAL_USE: StandardCode = code("domain.special_use")

        /** Internationalized names are not allowed. Arguments: `value`. */
        @JvmField
        public val DOMAIN_IDN_FORBIDDEN: StandardCode = code("domain.idn_forbidden")

        /** UTS #46 processing failed. Arguments: `value` (comma-separated `IdnaError` codes), `label`. */
        @JvmField
        public val DOMAIN_IDNA: StandardCode = code("domain.idna")

        /** The IP address category is not allowed. Arguments: `value` (address), `entry` (category or CIDR). */
        @JvmField
        public val IP_CATEGORY_NOT_ALLOWED: StandardCode = code("ip.category_not_allowed")

        /** The port is outside the allowed ranges. Arguments: `value`. */
        @JvmField
        public val PORT_OUT_OF_RANGE: StandardCode = code("port.out_of_range")

        /** An empty port (`host:`) is not allowed. */
        @JvmField
        public val PORT_EMPTY: StandardCode = code("port.empty")

        /** A port is required. */
        @JvmField
        public val PORT_REQUIRED: StandardCode = code("port.required")

        /** A port is not allowed. Arguments: `value`. */
        @JvmField
        public val PORT_FORBIDDEN: StandardCode = code("port.forbidden")

        /** The path climbs above the root with `..` segments. Arguments: `value` (path). */
        @JvmField
        public val PATH_ABOVE_ROOT: StandardCode = code("path.above_root")

        /** The path has an empty segment (`//`). Arguments: `value` (path). */
        @JvmField
        public val PATH_EMPTY_SEGMENT: StandardCode = code("path.empty_segment")

        /** A path is required. */
        @JvmField
        public val PATH_REQUIRED: StandardCode = code("path.required")

        /** A path is not allowed. Arguments: `value` (path). */
        @JvmField
        public val PATH_FORBIDDEN: StandardCode = code("path.forbidden")

        /** Non-ASCII characters (IRI) are not allowed. Arguments: `value` (code point as `U+XXXX`). */
        @JvmField
        public val IRI_NOT_ALLOWED: StandardCode = code("iri.not_allowed")

        /** A query is not allowed. */
        @JvmField
        public val QUERY_FORBIDDEN: StandardCode = code("query.forbidden")

        /** A fragment is not allowed. */
        @JvmField
        public val FRAGMENT_FORBIDDEN: StandardCode = code("fragment.forbidden")

        /** The query contains a character allowed only by the lenient character set. Arguments: `value`. */
        @JvmField
        public val QUERY_CHAR_LENIENT_ONLY: StandardCode = code("query.char_lenient_only")

        /** The fragment contains a character allowed only by the lenient character set. Arguments: `value`. */
        @JvmField
        public val FRAGMENT_CHAR_LENIENT_ONLY: StandardCode = code("fragment.char_lenient_only")

        /** All built-in codes in declaration order. */
        @JvmStatic
        public fun all(): List<StandardCode> = registry.values.frozenList()

        /** The built-in code with the given [id], or `null`. */
        @JvmStatic
        public fun of(id: String): StandardCode? = registry[id]
    }
}

/**
 * A violation code of a user rule.
 *
 * The [id] must not be blank and must not be the id of a [StandardCode].
 */
public class CustomCode(
    override val id: String,
) : ViolationCode {
    init {
        require(id.isNotBlank()) { "Custom code id must not be blank" }
        require(StandardCode.of(id) == null) { "Custom code id clashes with a standard code: $id" }
    }

    override fun equals(other: Any?): Boolean = other is CustomCode && id == other.id

    override fun hashCode(): Int = id.hashCode()

    override fun toString(): String = id
}
