package dev.upwake.url.host

/**
 * The purpose of a special-purpose IP address range, from the IANA IPv4 and IPv6 Special-Purpose Address registries
 * and the ranges the library adds to them (multicast, IPv6 site-local, IPv4-compatible IPv6).
 */
public enum class IpCategory {
    /** `127.0.0.0/8`, `::1`. */
    LOOPBACK,

    /** RFC 1918 ranges, unique local `fc00::/7`, deprecated site-local `fec0::/10`. */
    PRIVATE,

    /** `169.254.0.0/16`, `fe80::/10`. */
    LINK_LOCAL,

    /** Carrier-grade NAT `100.64.0.0/10`. */
    SHARED,

    /** `192.0.2.0/24` and other ranges reserved for documentation. */
    DOCUMENTATION,

    /** `198.18.0.0/15`, `2001:2::/48`. */
    BENCHMARKING,

    /** `224.0.0.0/4`, `ff00::/8`. */
    MULTICAST,

    /** `255.255.255.255`. */
    BROADCAST,

    /** `0.0.0.0/8`, `::`. */
    UNSPECIFIED,

    /** Reserved or deprecated ranges, and IPv6 addresses outside `2000::/3` that no other range covers. */
    RESERVED,

    /** Translation and tunneling: IPv4-mapped, NAT64, 6to4, Teredo and similar. */
    TRANSLATION,

    /** Other ranges that are not globally reachable. */
    OTHER_NON_GLOBAL,

    /** Globally reachable special-purpose ranges, for example anycast addresses inside `192.0.0.0/24`. */
    GLOBAL_EXCEPTION,
}
