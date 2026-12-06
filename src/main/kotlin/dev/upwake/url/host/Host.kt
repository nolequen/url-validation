package dev.upwake.url.host

import dev.upwake.url.internal.frozenList

/**
 * A parsed host, typed by the fixed detection order: bracketed IPv6 or IPvFuture, strict dotted-decimal IPv4, then a
 * registered name.
 */
public sealed interface Host {
    /** A DNS name after UTS #46 processing. */
    public class Domain internal constructor(
        /** The ASCII form without the trailing root dot, for example `xn--bcher-kva.de`. */
        public val ascii: String,
        /** The Unicode form without the trailing root dot, for example `bücher.de`. */
        public val unicode: String,
        /** Whether the name ended with a root dot (`example.com.`). */
        public val trailingDot: Boolean,
    ) : Host {
        /** The labels of the ASCII form. */
        public val labels: List<String> get() = ascii.split('.').frozenList()

        override fun equals(other: Any?): Boolean = other is Domain && ascii == other.ascii && trailingDot == other.trailingDot

        override fun hashCode(): Int = 31 * ascii.hashCode() + trailingDot.hashCode()

        override fun toString(): String = if (trailingDot) "$ascii." else ascii
    }

    /** An IPv4 literal. */
    public class Ipv4 internal constructor(
        public val address: Ipv4Address,
    ) : Host {
        override fun equals(other: Any?): Boolean = other is Ipv4 && address == other.address

        override fun hashCode(): Int = address.hashCode()

        override fun toString(): String = address.toString()
    }

    /** An IPv6 literal with an optional RFC 6874 zone identifier, stored decoded. */
    public class Ipv6 internal constructor(
        public val address: Ipv6Address,
        public val zoneId: String?,
    ) : Host {
        override fun equals(other: Any?): Boolean = other is Ipv6 && address == other.address && zoneId == other.zoneId

        override fun hashCode(): Int = 31 * address.hashCode() + zoneId.hashCode()

        override fun toString(): String = if (zoneId == null) "[$address]" else "[$address%25$zoneId]"
    }

    /** An IPvFuture literal such as `[v1.x]`. */
    public class IpFuture internal constructor(
        /** The lowercase hexadecimal version. */
        public val version: String,
        public val address: String,
    ) : Host {
        override fun equals(other: Any?): Boolean = other is IpFuture && version == other.version && address == other.address

        override fun hashCode(): Int = 31 * version.hashCode() + address.hashCode()

        override fun toString(): String = "[v$version.$address]"
    }

    /**
     * An RFC 3986 reg-name as written, with [HostSyntax.REG_NAME], or a name whose checks failed (the latter is seen
     * only by [dev.upwake.url.UrlRule]s).
     */
    public class RegName internal constructor(
        public val value: String,
    ) : Host {
        override fun equals(other: Any?): Boolean = other is RegName && value == other.value

        override fun hashCode(): Int = value.hashCode()

        override fun toString(): String = value
    }
}
