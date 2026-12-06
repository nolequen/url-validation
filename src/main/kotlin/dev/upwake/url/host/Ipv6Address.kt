package dev.upwake.url.host

import dev.upwake.url.internal.frozenList
import dev.upwake.url.internal.ip.IpText

/**
 * An IPv6 address.
 */
public class Ipv6Address private constructor(
    private val high: Long,
    private val low: Long,
) : Comparable<Ipv6Address> {
    /** The most significant 64 bits. */
    public fun highBits(): Long = high

    /** The least significant 64 bits. */
    public fun lowBits(): Long = low

    /** The eight 16-bit groups, most significant first. */
    public fun groups(): List<Int> = (0 until GROUPS).map(::group).frozenList()

    /**
     * The IPv4 address embedded by a translation mechanism, or `null`:
     * IPv4-mapped `::ffff:0:0/96`, deprecated IPv4-compatible `::/96` (except `::` and `::1`), NAT64 `64:ff9b::/96` and
     * `64:ff9b:1::/48` (RFC 6052, RFC 8215) and 6to4 `2002::/16` (RFC 3056).
     */
    public fun embeddedIpv4(): Ipv4Address? {
        val lowWord = low.toInt()
        return when {
            high == 0L && (low ushr 32) == 0xFFFFL -> Ipv4Address.of(lowWord)
            high == 0L && (low ushr 32) == 0L && (low ushr 1) != 0L -> Ipv4Address.of(lowWord)
            high == NAT64_WELL_KNOWN && (low ushr 32) == 0L -> Ipv4Address.of(lowWord)
            (high ushr 16) == NAT64_LOCAL_PREFIX -> {
                val first = (high and 0xFFFF).toInt()
                val second = ((low ushr 40) and 0xFFFF).toInt()
                Ipv4Address.of((first shl 16) or second)
            }
            (high ushr 48) == SIX_TO_FOUR -> Ipv4Address.of((high ushr 16).toInt())
            else -> null
        }
    }

    override fun compareTo(other: Ipv6Address): Int {
        val byHigh = java.lang.Long.compareUnsigned(high, other.high)
        return if (byHigh != 0) byHigh else java.lang.Long.compareUnsigned(low, other.low)
    }

    override fun equals(other: Any?): Boolean = other is Ipv6Address && high == other.high && low == other.low

    override fun hashCode(): Int = 31 * high.hashCode() + low.hashCode()

    /**
     * The canonical text form of RFC 5952: lowercase hexadecimal without leading zeros, the longest run of two or more
     * zero groups replaced by `::`, and dotted-decimal notation for IPv4-mapped addresses.
     */
    override fun toString(): String {
        val mapped = high == 0L && (low ushr 32) == 0xFFFFL
        val count = if (mapped) GROUPS - 2 else GROUPS
        var bestStart = -1
        var bestLength = 1
        var index = 0
        while (index < count) {
            if (group(index) != 0) {
                index++
                continue
            }
            val start = index
            while (index < count && group(index) == 0) {
                index++
            }
            if (index - start > bestLength) {
                bestStart = start
                bestLength = index - start
            }
        }
        val text = StringBuilder()
        index = 0
        while (index < count) {
            if (index == bestStart) {
                text.append("::")
                index += bestLength
                continue
            }
            if (text.isNotEmpty() && !text.endsWith(":")) {
                text.append(':')
            }
            text.append(Integer.toHexString(group(index)))
            index++
        }
        if (mapped) {
            if (!text.endsWith(":")) {
                text.append(':')
            }
            text.append(Ipv4Address.of(low.toInt()))
        }
        return text.toString()
    }

    private fun group(index: Int): Int {
        val half = if (index < 4) high else low
        return ((half ushr (48 - 16 * (index % 4))) and 0xFFFF).toInt()
    }

    public companion object {
        private const val GROUPS = 8
        private const val NAT64_WELL_KNOWN = 0x0064_FF9B_0000_0000L
        private const val NAT64_LOCAL_PREFIX = 0x0064_FF9B_0001L
        private const val SIX_TO_FOUR = 0x2002L

        /** The address with the given halves. */
        @JvmStatic
        public fun of(
            high: Long,
            low: Long,
        ): Ipv6Address = Ipv6Address(high, low)

        /**
         * Parses an address in any RFC 4291 text form, including `::` compression and a trailing dotted-decimal IPv4
         * part. Zone identifiers and brackets are not accepted here.
         *
         * @return the address, or `null` if [text] is not a valid address.
         */
        @JvmStatic
        public fun parseOrNull(text: String): Ipv6Address? = IpText.ipv6(text, 0, text.length)?.let { Ipv6Address(it[0], it[1]) }

        /**
         * Parses an address, see [parseOrNull].
         *
         * @throws IllegalArgumentException if [text] is not a valid address.
         */
        @JvmStatic
        public fun parse(text: String): Ipv6Address = requireNotNull(parseOrNull(text)) { "Invalid IPv6 address: $text" }
    }
}
