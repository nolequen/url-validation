package dev.upwake.url.internal.ip

import dev.upwake.url.host.Ipv4Address
import dev.upwake.url.host.Ipv6Address

internal class IpNetwork private constructor(
    val ipv6: Boolean,
    private val high: Long,
    private val low: Long,
    val prefix: Int,
) {
    fun contains(address: Ipv4Address): Boolean = !ipv6 && matches(0, address.toInt().toLong() and 0xFFFF_FFFFL)

    fun contains(address: Ipv6Address): Boolean = ipv6 && matches(address.highBits(), address.lowBits())

    private fun matches(
        otherHigh: Long,
        otherLow: Long,
    ): Boolean {
        if (!ipv6) {
            return (otherLow xor low) ushr (32 - prefix) == 0L
        }
        if (prefix <= 64) {
            return prefix == 0 || (otherHigh xor high) ushr (64 - prefix) == 0L
        }
        return otherHigh == high && (otherLow xor low) ushr (128 - prefix) == 0L
    }

    override fun equals(other: Any?): Boolean =
        other is IpNetwork && ipv6 == other.ipv6 && high == other.high && low == other.low && prefix == other.prefix

    override fun hashCode(): Int = ((31 * high.hashCode() + low.hashCode()) * 31 + prefix) * 2 + if (ipv6) 1 else 0

    override fun toString(): String {
        val address = if (ipv6) Ipv6Address.of(high, low).toString() else Ipv4Address.of(low.toInt()).toString()
        return "$address/$prefix"
    }

    companion object {
        fun parse(text: String): IpNetwork {
            val slash = text.indexOf('/')
            require(slash > 0) { "Invalid CIDR, expected address/prefix: $text" }
            val address = text.substring(0, slash)
            val prefix = text.substring(slash + 1).toIntOrNull()
            val ipv4 = Ipv4Address.parseOrNull(address)
            val network =
                if (ipv4 != null) {
                    require(prefix != null && prefix in 0..32) { "Invalid CIDR prefix: $text" }
                    IpNetwork(false, 0, ipv4.toInt().toLong() and 0xFFFF_FFFFL, prefix)
                } else {
                    val ipv6 = requireNotNull(Ipv6Address.parseOrNull(address)) { "Invalid CIDR address: $text" }
                    require(prefix != null && prefix in 0..128) { "Invalid CIDR prefix: $text" }
                    IpNetwork(true, ipv6.highBits(), ipv6.lowBits(), prefix)
                }
            require(network.hostBitsClear()) { "CIDR has host bits set: $text" }
            return network
        }
    }

    private fun hostBitsClear(): Boolean {
        if (!ipv6) {
            return low and ((1L shl (32 - prefix)) - 1) == 0L
        }
        if (prefix >= 64) {
            return prefix == 128 || low and (-1L ushr (prefix - 64)) == 0L
        }
        return low == 0L && high and (-1L ushr prefix) == 0L
    }
}
