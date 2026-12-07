package dev.upwake.url

import dev.upwake.url.host.DomainPolicy
import dev.upwake.url.host.IpPolicy
import dev.upwake.url.host.PortRange
import dev.upwake.url.internal.frozenList
import dev.upwake.url.internal.frozenMap
import dev.upwake.url.internal.frozenSet
import java.util.EnumSet
import java.util.Locale
import java.util.function.Consumer

/**
 * The rules a [UrlValidator] applies. Immutable; created from a [Preset] with [builder] or [of].
 */
public class UrlPolicy private constructor(
    builder: Builder,
) {
    /** The maximum length in UTF-8 octets, or `null` for no limit. */
    public val maxLength: Int? = builder.maxLength

    /** Whether non-ASCII characters (IRIs) are allowed in the user information, path, query and fragment. */
    public val iri: Allowance = builder.iri
    public val schemes: SchemePolicy = builder.schemes

    /** Authority rules by lowercase scheme; schemes not listed use [defaultAuthority]. */
    public val authorityRules: Map<String, AuthorityRule> = builder.authorityRules.frozenMap()
    public val defaultAuthority: AuthorityRule = builder.defaultAuthority
    public val userInfo: UserInfoPolicy = builder.userInfo
    public val hostTypes: Set<HostType> = builder.hostTypes.frozenSet()

    /** Whether IPv6 zone identifiers (RFC 6874) are allowed. */
    public val zoneId: Allowance = builder.zoneId

    /** Whether percent-encoding is allowed in registered names. */
    public val hostPercentEncoding: Allowance = builder.hostPercentEncoding

    /**
     * Whether numeric IPv4 forms such as `127.1` pass as reg-names. Applies to [dev.upwake.url.host.HostSyntax.REG_NAME]
     * only: with DNS syntax a numeric name is never a domain.
     */
    public val numericIpv4: Allowance = builder.numericIpv4
    public val domain: DomainPolicy = builder.domain
    public val ip: IpPolicy = builder.ip
    public val port: Presence = builder.port

    /** The allowed port ranges; empty means any digits. */
    public val portRanges: List<PortRange> = builder.portRanges.frozenList()

    /** Whether an empty port (`host:`) is allowed. */
    public val emptyPort: Allowance = builder.emptyPort

    public val path: Presence = builder.path

    /** Whether `..` segments may climb above the root of the path. */
    public val pathAboveRoot: Allowance = builder.pathAboveRoot

    /** Whether the path may contain empty segments (`a//b`). */
    public val emptySegments: Allowance = builder.emptySegments
    public val query: Allowance = builder.query
    public val queryCharacters: CharacterSet = builder.queryCharacters
    public val fragment: Allowance = builder.fragment
    public val fragmentCharacters: CharacterSet = builder.fragmentCharacters

    /** User rules, run after the built-in checks. */
    public val rules: List<UrlRule> = builder.rules.frozenList()

    /** The authority rule for [scheme]. */
    public fun authorityRule(scheme: String): AuthorityRule = authorityRules[scheme.lowercase(Locale.ROOT)] ?: defaultAuthority

    /** A builder initialized with this policy's values. */
    public fun toBuilder(): Builder = Builder(this)

    private fun values(): List<Any?> =
        listOf(
            maxLength,
            iri,
            schemes,
            authorityRules,
            defaultAuthority,
            userInfo,
            hostTypes,
            zoneId,
            hostPercentEncoding,
            numericIpv4,
            domain,
            ip,
            port,
            portRanges,
            emptyPort,
            path,
            pathAboveRoot,
            emptySegments,
            query,
            queryCharacters,
            fragment,
            fragmentCharacters,
            rules,
        )

    override fun equals(other: Any?): Boolean = other is UrlPolicy && values() == other.values()

    override fun hashCode(): Int = values().hashCode()

    override fun toString(): String =
        "UrlPolicy(maxLength=$maxLength, iri=$iri, schemes=$schemes, authorityRules=$authorityRules, " +
            "defaultAuthority=$defaultAuthority, userInfo=$userInfo, hostTypes=$hostTypes, zoneId=$zoneId, " +
            "hostPercentEncoding=$hostPercentEncoding, numericIpv4=$numericIpv4, domain=$domain, ip=$ip, port=$port, " +
            "portRanges=$portRanges, emptyPort=$emptyPort, path=$path, pathAboveRoot=$pathAboveRoot, " +
            "emptySegments=$emptySegments, query=$query, queryCharacters=$queryCharacters, fragment=$fragment, " +
            "fragmentCharacters=$fragmentCharacters, rules=${rules.size})"

    /**
     * Builds a [UrlPolicy]. Every setter returns this builder, so calls chain in Java; in Kotlin use [urlPolicy].
     */
    public class Builder internal constructor() {
        internal var maxLength: Int? = DEFAULT_MAX_LENGTH
        internal var iri: Allowance = Allowance.ALLOWED
        internal var schemes: SchemePolicy = SchemePolicy.of("http", "https")
        internal val authorityRules: MutableMap<String, AuthorityRule> = LinkedHashMap(BUILT_IN_AUTHORITY)
        internal var defaultAuthority: AuthorityRule = AuthorityRule.OPTIONAL
        internal var userInfo: UserInfoPolicy = UserInfoPolicy.FORBIDDEN
        internal var hostTypes: Set<HostType> = EnumSet.of(HostType.DOMAIN, HostType.IPV4, HostType.IPV6)
        internal var zoneId: Allowance = Allowance.FORBIDDEN
        internal var hostPercentEncoding: Allowance = Allowance.FORBIDDEN
        internal var numericIpv4: Allowance = Allowance.FORBIDDEN
        internal var domain: DomainPolicy = DomainPolicy.of(Preset.WEB)
        internal var ip: IpPolicy = IpPolicy.globalOnly()
        internal var port: Presence = Presence.OPTIONAL
        internal var portRanges: List<PortRange> = listOf(PortRange.of(1, 65535))
        internal var emptyPort: Allowance = Allowance.FORBIDDEN
        internal var path: Presence = Presence.OPTIONAL
        internal var pathAboveRoot: Allowance = Allowance.FORBIDDEN
        internal var emptySegments: Allowance = Allowance.ALLOWED
        internal var query: Allowance = Allowance.ALLOWED
        internal var queryCharacters: CharacterSet = CharacterSet.STRICT
        internal var fragment: Allowance = Allowance.ALLOWED
        internal var fragmentCharacters: CharacterSet = CharacterSet.STRICT
        internal val rules: MutableList<UrlRule> = ArrayList()

        internal constructor(policy: UrlPolicy) : this() {
            maxLength = policy.maxLength
            iri = policy.iri
            schemes = policy.schemes
            authorityRules.clear()
            authorityRules.putAll(policy.authorityRules)
            defaultAuthority = policy.defaultAuthority
            userInfo = policy.userInfo
            hostTypes = policy.hostTypes
            zoneId = policy.zoneId
            hostPercentEncoding = policy.hostPercentEncoding
            numericIpv4 = policy.numericIpv4
            domain = policy.domain
            ip = policy.ip
            port = policy.port
            portRanges = policy.portRanges
            emptyPort = policy.emptyPort
            path = policy.path
            pathAboveRoot = policy.pathAboveRoot
            emptySegments = policy.emptySegments
            query = policy.query
            queryCharacters = policy.queryCharacters
            fragment = policy.fragment
            fragmentCharacters = policy.fragmentCharacters
            rules += policy.rules
        }

        /** The maximum length in UTF-8 octets; must be positive. */
        @IgnorableReturnValue
        public fun maxLength(octets: Int): Builder = apply { maxLength = octets }

        /** No length limit. */
        @IgnorableReturnValue
        public fun unlimitedLength(): Builder = apply { maxLength = null }

        @IgnorableReturnValue
        public fun iri(value: Allowance): Builder = apply { iri = value }

        @IgnorableReturnValue
        public fun schemes(value: SchemePolicy): Builder = apply { schemes = value }

        /** Shortcut for `schemes(SchemePolicy.of(...))`. */
        @IgnorableReturnValue
        public fun schemes(vararg values: String): Builder = apply { schemes = SchemePolicy.of(*values) }

        /** The authority rule for one scheme, overriding the built-in table. */
        @IgnorableReturnValue
        public fun authority(
            scheme: String,
            rule: AuthorityRule,
        ): Builder = apply { authorityRules[scheme.lowercase(Locale.ROOT)] = rule }

        /** The authority rule for schemes without their own rule. */
        @IgnorableReturnValue
        public fun defaultAuthority(rule: AuthorityRule): Builder = apply { defaultAuthority = rule }

        @IgnorableReturnValue
        public fun userInfo(value: UserInfoPolicy): Builder = apply { userInfo = value }

        @IgnorableReturnValue
        public fun hostTypes(vararg values: HostType): Builder = apply { hostTypes = values.toSet() }

        @IgnorableReturnValue
        public fun zoneId(value: Allowance): Builder = apply { zoneId = value }

        @IgnorableReturnValue
        public fun hostPercentEncoding(value: Allowance): Builder = apply { hostPercentEncoding = value }

        @IgnorableReturnValue
        public fun numericIpv4(value: Allowance): Builder = apply { numericIpv4 = value }

        @IgnorableReturnValue
        public fun domain(value: DomainPolicy): Builder = apply { domain = value }

        /** Changes the domain rules, for example `domain(d -> d.tlds(Tlds.iana().plus("corp")))`. */
        @IgnorableReturnValue
        public fun domain(configure: Consumer<DomainPolicy.Builder>): Builder =
            apply {
                val builder = domain.toBuilder()
                configure.accept(builder)
                domain = builder.build()
            }

        @IgnorableReturnValue
        public fun ip(value: IpPolicy): Builder = apply { ip = value }

        @IgnorableReturnValue
        public fun port(value: Presence): Builder = apply { port = value }

        @IgnorableReturnValue
        public fun ports(vararg ranges: PortRange): Builder = apply { portRanges = ranges.toList() }

        /** Any digits are accepted as a port, as RFC 3986 allows. */
        @IgnorableReturnValue
        public fun anyPort(): Builder = apply { portRanges = emptyList() }

        @IgnorableReturnValue
        public fun emptyPort(value: Allowance): Builder = apply { emptyPort = value }

        @IgnorableReturnValue
        public fun path(value: Presence): Builder = apply { path = value }

        @IgnorableReturnValue
        public fun pathAboveRoot(value: Allowance): Builder = apply { pathAboveRoot = value }

        @IgnorableReturnValue
        public fun emptySegments(value: Allowance): Builder = apply { emptySegments = value }

        @IgnorableReturnValue
        public fun query(value: Allowance): Builder = apply { query = value }

        @IgnorableReturnValue
        public fun queryCharacters(value: CharacterSet): Builder = apply { queryCharacters = value }

        @IgnorableReturnValue
        public fun fragment(value: Allowance): Builder = apply { fragment = value }

        @IgnorableReturnValue
        public fun fragmentCharacters(value: CharacterSet): Builder = apply { fragmentCharacters = value }

        /** Adds a user rule. */
        @IgnorableReturnValue
        public fun rule(value: UrlRule): Builder = apply { rules += value }

        /**
         * Builds the policy.
         *
         * @throws IllegalArgumentException if settings contradict each other; the message names the setting and value.
         */
        public fun build(): UrlPolicy {
            maxLength?.let { require(it > 0) { "maxLength=$it, expected a positive number of octets" } }
            require(hostTypes.isNotEmpty()) { "hostTypes must not be empty" }
            return UrlPolicy(this)
        }
    }

    public companion object {
        private const val DEFAULT_MAX_LENGTH = 8000

        private val BUILT_IN_AUTHORITY: Map<String, AuthorityRule> =
            linkedMapOf(
                "http" to AuthorityRule.REQUIRED,
                "https" to AuthorityRule.REQUIRED,
                "ws" to AuthorityRule.REQUIRED,
                "wss" to AuthorityRule.REQUIRED,
                "ftp" to AuthorityRule.REQUIRED,
                "file" to AuthorityRule.EMPTY_HOST_ALLOWED,
                "mailto" to AuthorityRule.FORBIDDEN,
                "urn" to AuthorityRule.FORBIDDEN,
                "tel" to AuthorityRule.FORBIDDEN,
                "data" to AuthorityRule.FORBIDDEN,
            )

        private val presets: Map<Preset, UrlPolicy> by lazy { Preset.entries.associateWith { builder(it).build() } }

        /** A builder initialized with the values of [preset]. */
        @JvmStatic
        public fun builder(preset: Preset): Builder {
            val builder = Builder()
            builder.domain = DomainPolicy.of(preset)
            when (preset) {
                Preset.RFC3986 -> {
                    builder.maxLength = null
                    builder.iri = Allowance.FORBIDDEN
                    builder.schemes = SchemePolicy.any()
                    builder.authorityRules.clear()
                    builder.defaultAuthority = AuthorityRule.EMPTY_HOST_ALLOWED
                    builder.userInfo = UserInfoPolicy.ALLOWED
                    builder.hostTypes = EnumSet.allOf(HostType::class.java)
                    builder.hostPercentEncoding = Allowance.ALLOWED
                    builder.numericIpv4 = Allowance.ALLOWED
                    builder.ip = IpPolicy.allowAll()
                    builder.portRanges = emptyList()
                    builder.emptyPort = Allowance.ALLOWED
                    builder.pathAboveRoot = Allowance.ALLOWED
                }
                Preset.WEB -> Unit
                Preset.INTERNAL -> {
                    builder.userInfo = UserInfoPolicy.USER_ONLY
                    builder.ip = IpPolicy.allowAll()
                    builder.pathAboveRoot = Allowance.ALLOWED
                }
            }
            return builder
        }

        /** The policy of [preset] without changes. */
        @JvmStatic
        public fun of(preset: Preset): UrlPolicy = presets.getValue(preset)
    }
}

/**
 * Builds a [UrlPolicy] from [preset] with the changes in [block], for example
 * `urlPolicy(Preset.INTERNAL) { schemes("https"); domain { it.tlds(Tlds.iana() + "srv") } }`.
 */
public fun urlPolicy(
    preset: Preset,
    block: UrlPolicy.Builder.() -> Unit,
): UrlPolicy = UrlPolicy.builder(preset).apply(block).build()
