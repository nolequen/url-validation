package dev.upwake.url.host

/**
 * An inclusive range of ports within 0-65535.
 */
public class PortRange private constructor(
    public val first: Int,
    public val last: Int,
) {
    /** Whether [port] is in the range. */
    public operator fun contains(port: Int): Boolean = port in first..last

    override fun equals(other: Any?): Boolean = other is PortRange && first == other.first && last == other.last

    override fun hashCode(): Int = 31 * first + last

    override fun toString(): String = if (first == last) "$first" else "$first-$last"

    public companion object {
        /**
         * The ports from [first] to [last].
         *
         * @throws IllegalArgumentException if the range is empty or outside 0-65535.
         */
        @JvmStatic
        public fun of(
            first: Int,
            last: Int,
        ): PortRange {
            require(first in 0..65535 && last in 0..65535 && first <= last) { "Invalid port range: $first-$last, expected within 0-65535" }
            return PortRange(first, last)
        }

        /** A single port. */
        @JvmStatic
        public fun of(port: Int): PortRange = of(port, port)
    }
}
