package dev.upwake.url.build

import java.math.BigInteger

class Cidr private constructor(
    private val address: ByteArray,
    private val prefix: Int,
) {
    override fun equals(other: Any?): Boolean = other is Cidr && prefix == other.prefix && address.contentEquals(other.address)

    override fun hashCode(): Int = 31 * address.contentHashCode() + prefix

    override fun toString(): String = "${if (address.size == 4) ipv4Text() else ipv6Text()}/$prefix"

    private fun ipv4Text(): String = address.joinToString(".") { (it.toInt() and 0xFF).toString() }

    private fun ipv6Text(): String {
        val groups = (0 until 8).map { ((address[2 * it].toInt() and 0xFF) shl 8) or (address[2 * it + 1].toInt() and 0xFF) }
        var bestStart = -1
        var bestLength = 1
        var index = 0
        while (index < groups.size) {
            if (groups[index] != 0) {
                index++
                continue
            }
            val start = index
            while (index < groups.size && groups[index] == 0) {
                index++
            }
            if (index - start > bestLength) {
                bestStart = start
                bestLength = index - start
            }
        }
        val hex = groups.map { Integer.toHexString(it) }
        if (bestStart < 0) {
            return hex.joinToString(":")
        }
        val head = hex.subList(0, bestStart).joinToString(":")
        val tail = hex.subList(bestStart + bestLength, hex.size).joinToString(":")
        return "$head::$tail"
    }

    companion object {
        fun parse(text: String): Cidr {
            val parts = text.trim().split('/')
            require(parts.size == 2) { "Malformed CIDR '$text'" }
            val address = if (':' in parts[0]) ipv6(parts[0]) else ipv4(parts[0])
            val prefix = parts[1].toIntOrNull()
            require(prefix != null && prefix in 0..address.size * 8) { "Malformed CIDR prefix '$text'" }
            val hostBits = BigInteger(1, address).and(BigInteger.ONE.shiftLeft(address.size * 8 - prefix) - BigInteger.ONE)
            require(hostBits.signum() == 0) { "CIDR '$text' has host bits set" }
            return Cidr(address, prefix)
        }

        private fun ipv4(text: String): ByteArray {
            val octets = text.split('.').map { it.toIntOrNull() }
            require(octets.size == 4 && octets.all { it != null && it in 0..255 }) { "Malformed IPv4 address '$text'" }
            return ByteArray(4) { octets[it]!!.toByte() }
        }

        private fun ipv6(text: String): ByteArray {
            val halves = text.split("::")
            require(halves.size <= 2) { "Malformed IPv6 address '$text'" }
            val head = groups(halves[0], text)
            val tail = if (halves.size == 2) groups(halves[1], text) else emptyList()
            val missing = 8 - head.size - tail.size
            require(if (halves.size == 2) missing >= 1 else missing == 0) { "Malformed IPv6 address '$text'" }
            val all = head + List(if (halves.size == 2) missing else 0) { 0 } + tail
            return ByteArray(16) { (all[it / 2] shr (if (it % 2 == 0) 8 else 0)).toByte() }
        }

        private fun groups(
            part: String,
            text: String,
        ): List<Int> {
            if (part.isEmpty()) {
                return emptyList()
            }
            return part.split(':').map { group ->
                require(group.length in 1..4) { "Malformed IPv6 address '$text'" }
                group.toIntOrNull(16) ?: throw IllegalArgumentException("Malformed IPv6 address '$text'")
            }
        }
    }
}
