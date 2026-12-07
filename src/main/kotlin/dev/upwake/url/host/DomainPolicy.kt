package dev.upwake.url.host

import dev.upwake.url.Allowance
import dev.upwake.url.Preset
import dev.upwake.url.data.SpecialUseCategory
import dev.upwake.url.data.SpecialUseDomains
import dev.upwake.url.data.Tlds
import dev.upwake.url.idna.IdnaOptions
import dev.upwake.url.internal.frozenMap

/** The syntax of registered names. */
public enum class HostSyntax {
    /** Any RFC 3986 reg-name, without DNS rules, IDN processing or TLD checks. */
    REG_NAME,

    /** Letters, digits and hyphens (RFC 1034, RFC 1123), with IDN per [IdnMode]. */
    LDH,

    /** [LDH] plus underscores, common in internal service names. */
    LDH_UNDERSCORE,
}

/** How internationalized names are handled. */
public enum class IdnMode {
    /** UTS #46 processing. */
    UTS46,

    /** Only ASCII names; non-ASCII gives [dev.upwake.url.StandardCode.DOMAIN_IDN_FORBIDDEN]. */
    ASCII_ONLY,
}

/**
 * How the top-level domain is checked. Single-label names are not checked against the TLD set.
 */
public class TldPolicy private constructor(
    private val mode: Mode,
    private val allowed: Tlds?,
) {
    internal enum class Mode { REGISTRY, ANY, NONE }

    /** The allowed TLDs, or `null` if the policy does not use a set. */
    public val tlds: Tlds? get() = allowed

    internal fun mode(): Mode = mode

    override fun equals(other: Any?): Boolean = other is TldPolicy && mode == other.mode && allowed == other.allowed

    override fun hashCode(): Int = 31 * mode.hashCode() + allowed.hashCode()

    override fun toString(): String = "TldPolicy($mode${allowed?.let { ", $it" } ?: ""})"

    public companion object {
        private val any = TldPolicy(Mode.ANY, null)
        private val none = TldPolicy(Mode.NONE, null)

        /** The TLD must be in [tlds], for example `Tlds.iana() + "corp"`. */
        @JvmStatic
        public fun of(tlds: Tlds): TldPolicy = TldPolicy(Mode.REGISTRY, tlds)

        /** Any syntactically valid TLD: letters only, or an A-label (`xn--`). */
        @JvmStatic
        public fun anySyntactic(): TldPolicy = any

        /** The TLD is not checked. */
        @JvmStatic
        public fun none(): TldPolicy = none
    }
}

/**
 * Rules for DNS names, used by [DomainValidator] and by [dev.upwake.url.UrlPolicy].
 *
 * Instances are created with [builder]; they are immutable.
 */
public class DomainPolicy private constructor(
    builder: Builder,
) {
    public val syntax: HostSyntax = builder.syntax
    public val tlds: TldPolicy = builder.tlds
    public val singleLabel: Allowance = builder.singleLabel
    public val trailingDot: Allowance = builder.trailingDot
    public val idn: IdnMode = builder.idn

    /** UTS #46 flags; UseSTD3ASCIIRules and VerifyDnsLength are set by [syntax] and always on, respectively. */
    public val idnaOptions: IdnaOptions = builder.idnaOptions

    /** Decisions by special-use entry name; names not listed are allowed. */
    public val specialUse: Map<String, Allowance> = builder.specialUse.frozenMap()

    internal fun specialUseDecision(name: String): Pair<String, Allowance>? {
        var suffix = name
        while (true) {
            val decision = specialUse[suffix]
            if (decision != null) {
                return suffix to decision
            }
            val dot = suffix.indexOf('.')
            if (dot < 0) {
                return null
            }
            suffix = suffix.substring(dot + 1)
        }
    }

    /** A builder initialized with this policy's values. */
    public fun toBuilder(): Builder = Builder(this)

    override fun equals(other: Any?): Boolean =
        other is DomainPolicy &&
            syntax == other.syntax &&
            tlds == other.tlds &&
            singleLabel == other.singleLabel &&
            trailingDot == other.trailingDot &&
            idn == other.idn &&
            idnaOptions == other.idnaOptions &&
            specialUse == other.specialUse

    override fun hashCode(): Int = listOf(syntax, tlds, singleLabel, trailingDot, idn, idnaOptions, specialUse).hashCode()

    override fun toString(): String =
        "DomainPolicy(syntax=$syntax, tlds=$tlds, singleLabel=$singleLabel, trailingDot=$trailingDot, idn=$idn, " +
            "idnaOptions=$idnaOptions, specialUse=$specialUse)"

    /** Builds a [DomainPolicy]; every setter returns this builder. */
    public class Builder internal constructor() {
        internal var syntax: HostSyntax = HostSyntax.LDH
        internal var tlds: TldPolicy = TldPolicy.of(Tlds.iana())
        internal var singleLabel: Allowance = Allowance.FORBIDDEN
        internal var trailingDot: Allowance = Allowance.ALLOWED
        internal var idn: IdnMode = IdnMode.UTS46
        internal var idnaOptions: IdnaOptions = IdnaOptions.DEFAULT
        internal val specialUse: MutableMap<String, Allowance> = LinkedHashMap()

        internal constructor(policy: DomainPolicy) : this() {
            syntax = policy.syntax
            tlds = policy.tlds
            singleLabel = policy.singleLabel
            trailingDot = policy.trailingDot
            idn = policy.idn
            idnaOptions = policy.idnaOptions
            specialUse.putAll(policy.specialUse)
        }

        @IgnorableReturnValue
        public fun syntax(value: HostSyntax): Builder = apply { syntax = value }

        @IgnorableReturnValue
        public fun tlds(value: TldPolicy): Builder = apply { tlds = value }

        /** Shortcut for `tlds(TldPolicy.of(value))`. */
        @IgnorableReturnValue
        public fun tlds(value: Tlds): Builder = apply { tlds = TldPolicy.of(value) }

        @IgnorableReturnValue
        public fun singleLabel(value: Allowance): Builder = apply { singleLabel = value }

        @IgnorableReturnValue
        public fun trailingDot(value: Allowance): Builder = apply { trailingDot = value }

        @IgnorableReturnValue
        public fun idn(value: IdnMode): Builder = apply { idn = value }

        @IgnorableReturnValue
        public fun idnaOptions(value: IdnaOptions): Builder = apply { idnaOptions = value }

        /**
         * The decision for one special-use name and its subdomains, addressed by its registry name (`localhost`,
         * `home.arpa`) or any other name, for example `corp`.
         */
        @IgnorableReturnValue
        public fun specialUse(
            name: String,
            decision: Allowance,
        ): Builder = apply { specialUse[name.lowercase().removeSuffix(".")] = decision }

        /** The decision for every registry entry of [category]. */
        @IgnorableReturnValue
        public fun specialUse(
            category: SpecialUseCategory,
            decision: Allowance,
        ): Builder =
            apply {
                val registry = SpecialUseDomains.embedded()
                registry.names().filter { registry.categoryOf(it) == category }.forEach { specialUse[it] = decision }
            }

        /** No special-use checks: every name is allowed. */
        @IgnorableReturnValue
        public fun allowAllSpecialUse(): Builder = apply { specialUse.clear() }

        /**
         * Builds the policy.
         *
         * @throws IllegalArgumentException if [HostSyntax.REG_NAME] is combined with a TLD set.
         */
        public fun build(): DomainPolicy {
            require(syntax != HostSyntax.REG_NAME || tlds.mode() == TldPolicy.Mode.NONE) {
                "domain.tlds=$tlds requires DNS syntax, but domain.syntax=REG_NAME"
            }
            return DomainPolicy(this)
        }
    }

    public companion object {
        /** A builder initialized with the domain rules of [preset]. */
        @JvmStatic
        public fun builder(preset: Preset): Builder {
            val builder = Builder()
            val registry = SpecialUseDomains.embedded()
            when (preset) {
                Preset.RFC3986 -> {
                    builder.syntax = HostSyntax.REG_NAME
                    builder.tlds = TldPolicy.none()
                    builder.singleLabel = Allowance.ALLOWED
                }
                Preset.WEB -> {
                    registry.names().forEach { name ->
                        val allowed = registry.entry(name)?.webAllowed ?: false
                        builder.specialUse[name] = if (allowed) Allowance.ALLOWED else Allowance.FORBIDDEN
                    }
                }
                Preset.INTERNAL -> {
                    builder.syntax = HostSyntax.LDH_UNDERSCORE
                    builder.tlds = TldPolicy.anySyntactic()
                    builder.singleLabel = Allowance.ALLOWED
                    registry.names().forEach { name ->
                        val allowed = registry.entry(name)?.internalAllowed ?: true
                        builder.specialUse[name] = if (allowed) Allowance.ALLOWED else Allowance.FORBIDDEN
                    }
                }
            }
            return builder
        }

        /** The domain rules of [preset] without changes. */
        @JvmStatic
        public fun of(preset: Preset): DomainPolicy = builder(preset).build()
    }
}
