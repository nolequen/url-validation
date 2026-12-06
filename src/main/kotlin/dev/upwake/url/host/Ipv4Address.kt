package dev.upwake.url.host

import dev.upwake.url.internal.frozenList
import dev.upwake.url.internal.ip.IpText

/**
 * An IPv4 address.
 */
public class Ipv4Address private constructor(
    private val bits: Int,
) : Comparable<Ipv4Address> {
    /** The address as a 32-bit value in network byte order. */
    public fun toInt(): Int = bits

    /** The four octets, most significant first. */
    public fun octets(): List<Int> = listOf(bits ushr 24, (bits ushr 16) and 0xFF, (bits ushr 8) and 0xFF, bits and 0xFF).frozenList()

    override fun compareTo(other: Ipv4Address): Int = Integer.compareUnsigned(bits, other.bits)

    override fun equals(other: Any?): Boolean = other is Ipv4Address && bits == other.bits

    override fun hashCode(): Int = bits

    /** Dotted-decimal form, for example `192.0.2.1`. */
    override fun toString(): String = octets().joinToString(".")

    public companion object {
        /** The address with the given 32-bit value. */
        @JvmStatic
        public fun of(bits: Int): Ipv4Address = Ipv4Address(bits)

        /**
         * Parses the strict dotted-decimal form of RFC 3986: four decimal octets 0-255 without leading zeros.
         * Numeric forms such as `127.1` or `0x7f.0.0.1` are rejected.
         *
         * @return the address, or `null` if [text] is not a valid address.
         */
        @JvmStatic
        public fun parseOrNull(text: String): Ipv4Address? {
            val bits = IpText.ipv4(text, 0, text.length)
            return if (bits == IpText.INVALID) null else Ipv4Address(bits.toInt())
        }

        /**
         * Parses the strict dotted-decimal form, see [parseOrNull].
         *
         * @throws IllegalArgumentException if [text] is not a valid address.
         */
        @JvmStatic
        public fun parse(text: String): Ipv4Address = requireNotNull(parseOrNull(text)) { "Invalid IPv4 address: $text" }
    }
}
