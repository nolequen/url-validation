package dev.upwake.url.data

import dev.upwake.url.host.IpCategory
import dev.upwake.url.host.Ipv4Address
import dev.upwake.url.host.Ipv6Address
import dev.upwake.url.internal.data.TsvData
import dev.upwake.url.internal.ip.IpNetwork

/**
 * Special-purpose IP address ranges: the bundled IANA IPv4 and IPv6 Special-Purpose Address registries joined with
 * the library's classification of each range.
 *
 * Lookups use the longest matching prefix: the narrowest range containing the address decides.
 */
public class IpRegistry private constructor(
    private val ranges: List<Range>,
) {
    internal class Range(
        val network: IpNetwork,
        val category: IpCategory,
        val global: Boolean,
    )

    /** The category of the narrowest special-purpose range containing [address], or `null` for an ordinary address. */
    public fun categoryOf(address: Ipv4Address): IpCategory? = rangeOf(address)?.category

    /**
     * The category of the narrowest special-purpose range containing [address], or `null` for an ordinary address.
     * Addresses outside the global unicast space `2000::/3` that no range covers are [IpCategory.RESERVED].
     */
    public fun categoryOf(address: Ipv6Address): IpCategory? = rangeOf(address)?.category

    /** Whether [address] is globally reachable according to the narrowest range containing it. */
    public fun isGloballyReachable(address: Ipv4Address): Boolean = rangeOf(address)?.global ?: true

    /**
     * Whether [address] is globally reachable according to the narrowest range containing it; addresses outside
     * `2000::/3` that no range covers are not.
     *
     * [IpPolicy.globalOnly][dev.upwake.url.host.IpPolicy.globalOnly] is stricter: it rejects every IPv6 address outside
     * `2000::/3`, so NAT64 `64:ff9b::/96` is reachable here but not allowed there.
     */
    public fun isGloballyReachable(address: Ipv6Address): Boolean = rangeOf(address)?.global ?: true

    internal fun isGlobalUnicast(address: Ipv6Address): Boolean = globalUnicast.contains(address)

    internal fun rangeOf(address: Ipv4Address): Range? = ranges.firstOrNull { it.network.contains(address) }

    internal fun rangeOf(address: Ipv6Address): Range? =
        ranges.firstOrNull { it.network.contains(address) }
            ?: unallocated.takeUnless { globalUnicast.contains(address) }

    public companion object {
        private val globalUnicast = IpNetwork.parse("2000::/3")
        private val unallocated = Range(IpNetwork.parse("::/0"), IpCategory.RESERVED, false)

        private val embedded: IpRegistry by lazy { load() }

        /** The registry bundled with the library. */
        @JvmStatic
        public fun embedded(): IpRegistry = embedded

        private fun load(): IpRegistry {
            val classification =
                TsvData.load("classification/ip.tsv").rows(3).map { row ->
                    val category =
                        IpCategory.entries.firstOrNull { it.name == row[1] }
                            ?: throw IllegalStateException("Data resource classification/ip.tsv: unknown category ${row[1]}")
                    Range(IpNetwork.parse(row[0]), category, row[2] == "true")
                }
            val classified = classification.map { it.network }.toSet()
            val unclassified =
                (TsvData.load("ipv4-special.tsv").rows(1) + TsvData.load("ipv6-special.tsv").rows(1))
                    .map { IpNetwork.parse(it[0]) }
                    .filter { it !in classified }
                    .map { Range(it, IpCategory.OTHER_NON_GLOBAL, false) }
            return IpRegistry((classification + unclassified).sortedByDescending { it.network.prefix })
        }
    }
}
