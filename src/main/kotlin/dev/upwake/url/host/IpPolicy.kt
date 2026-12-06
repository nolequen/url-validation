package dev.upwake.url.host

import dev.upwake.url.data.IpRegistry
import dev.upwake.url.internal.frozenList
import dev.upwake.url.internal.frozenSet
import dev.upwake.url.internal.ip.IpNetwork

/**
 * Which IP literals are allowed, by the category of their special-purpose range and by user CIDR lists.
 *
 * A denying CIDR overrides an allowing category and an allowing CIDR overrides a denying category; when CIDRs of both
 * lists contain an address, the longer prefix wins, and denial wins a tie. An IPv6 address that embeds an IPv4
 * address ([Ipv6Address.embeddedIpv4]) passes only if both addresses pass, so `[::ffff:127.0.0.1]` cannot bypass a
 * loopback ban.
 *
 * Instances are immutable; [allow] and [deny] return new policies.
 */
public class IpPolicy private constructor(
    private val mode: Mode,
    forbidden: Set<IpCategory>,
    private val allowed: List<IpNetwork>,
    private val denied: List<IpNetwork>,
) {
    private enum class Mode { ALLOW_ALL, GLOBAL_ONLY, CATEGORIES }

    private val forbidden: Set<IpCategory> = forbidden.frozenSet()

    /** The categories this policy forbids; for [globalOnly] every category that is not globally reachable. */
    public val forbiddenCategories: Set<IpCategory> get() = forbidden

    /** CIDRs allowed regardless of category. */
    public val allowedCidrs: List<String> get() = allowed.map(IpNetwork::toString).frozenList()

    /** CIDRs denied regardless of category. */
    public val deniedCidrs: List<String> get() = denied.map(IpNetwork::toString).frozenList()

    /**
     * A policy that additionally allows the given CIDRs, for example `10.1.0.0/16` or `fd00::/8`.
     *
     * @throws IllegalArgumentException if a CIDR is malformed or has host bits set.
     */
    public fun allow(vararg cidrs: String): IpPolicy = IpPolicy(mode, forbidden, allowed + cidrs.map(IpNetwork::parse), denied)

    /**
     * A policy that additionally denies the given CIDRs.
     *
     * @throws IllegalArgumentException if a CIDR is malformed or has host bits set.
     */
    public fun deny(vararg cidrs: String): IpPolicy = IpPolicy(mode, forbidden, allowed, denied + cidrs.map(IpNetwork::parse))

    internal fun rejection(
        address: Ipv4Address,
        registry: IpRegistry,
    ): String? = decide(registry.rangeOf(address), true, allowed.filter { it.contains(address) }, denied.filter { it.contains(address) })

    internal fun rejection(
        address: Ipv6Address,
        registry: IpRegistry,
    ): String? {
        val own =
            decide(
                registry.rangeOf(address),
                registry.isGlobalUnicast(address),
                allowed.filter { it.contains(address) },
                denied.filter { it.contains(address) },
            )
        return own ?: address.embeddedIpv4()?.let { rejection(it, registry) }
    }

    private fun decide(
        range: IpRegistry.Range?,
        globalUnicast: Boolean,
        allowing: List<IpNetwork>,
        denying: List<IpNetwork>,
    ): String? {
        val allow = allowing.maxByOrNull { it.prefix }
        val deny = denying.maxByOrNull { it.prefix }
        if (deny != null && (allow == null || deny.prefix >= allow.prefix)) {
            return deny.toString()
        }
        if (allow != null || range == null) {
            return null
        }
        val rejected =
            when (mode) {
                Mode.ALLOW_ALL -> false
                Mode.GLOBAL_ONLY -> !range.global || !globalUnicast
                Mode.CATEGORIES -> range.category in forbidden
            }
        return if (rejected) range.category.name else null
    }

    override fun equals(other: Any?): Boolean =
        other is IpPolicy &&
            mode == other.mode &&
            forbidden == other.forbidden &&
            allowed == other.allowed &&
            denied == other.denied

    override fun hashCode(): Int = ((mode.hashCode() * 31 + forbidden.hashCode()) * 31 + allowed.hashCode()) * 31 + denied.hashCode()

    override fun toString(): String = "IpPolicy(mode=$mode, forbidden=$forbidden, allowed=$allowedCidrs, denied=$deniedCidrs)"

    public companion object {
        private val allowAll = IpPolicy(Mode.ALLOW_ALL, emptySet(), emptyList(), emptyList())
        private val globalOnly =
            IpPolicy(Mode.GLOBAL_ONLY, IpCategory.entries.filter { it != IpCategory.GLOBAL_EXCEPTION }.toSet(), emptyList(), emptyList())

        /** Every IP literal is allowed. */
        @JvmStatic
        public fun allowAll(): IpPolicy = allowAll

        /**
         * Only globally reachable addresses: an address passes if the narrowest special-purpose range containing it is
         * globally reachable or there is none; IPv6 addresses must also be inside `2000::/3`.
         */
        @JvmStatic
        public fun globalOnly(): IpPolicy = globalOnly

        /** Addresses in ranges of the given categories are rejected; all others pass. */
        @JvmStatic
        public fun forbidding(vararg categories: IpCategory): IpPolicy =
            IpPolicy(Mode.CATEGORIES, categories.toSet(), emptyList(), emptyList())
    }
}
