package dev.upwake.url

/** Whether something is allowed. */
public enum class Allowance {
    ALLOWED,
    FORBIDDEN,
}

/** Whether a part must, may or must not be present. */
public enum class Presence {
    REQUIRED,
    OPTIONAL,
    FORBIDDEN,
}

/** What user information (`user:password@`) may contain. */
public enum class UserInfoPolicy {
    ALLOWED,

    /** A user name without a password: no `:` in the user information. */
    USER_ONLY,
    FORBIDDEN,
}

/** The kind of host. */
public enum class HostType {
    /** A registered name: a DNS name or, with [dev.upwake.url.host.HostSyntax.REG_NAME], any RFC 3986 reg-name. */
    DOMAIN,
    IPV4,
    IPV6,

    /** An IPvFuture literal such as `[v1.x]`. */
    IP_FUTURE,
}

/** Whether a scheme needs an authority (`//host`). */
public enum class AuthorityRule {
    /** An authority with a non-empty host is required, as for `http` (RFC 9110). */
    REQUIRED,

    /** The authority is optional and its host may be empty, as for `file:///path` (RFC 8089). */
    EMPTY_HOST_ALLOWED,

    /** The authority is optional; if present, its host must not be empty. */
    OPTIONAL,

    /** No authority, as for `mailto:` (RFC 6068). */
    FORBIDDEN,
}

/** The characters allowed in the query and fragment without percent-encoding. */
public enum class CharacterSet {
    /** RFC 3986 and RFC 3987. */
    STRICT,

    /** [STRICT] plus `[ ] { } | ^` and the backtick, which browsers send unencoded. */
    LENIENT,
}

/** A base policy; see [UrlPolicy.builder]. */
public enum class Preset {
    /**
     * Syntax only: any scheme, any RFC 3986 reg-name, any IP literal, no length limit. Not suitable for deciding
     * whether a URL is safe to fetch.
     */
    RFC3986,

    /**
     * Public web URLs: `http` and `https`, DNS names with IDN, IANA TLDs, no special-use names that do not resolve in
     * the public DNS, globally reachable IP literals only, no user information.
     */
    WEB,

    /**
     * Internal services: `http` and `https`, DNS names with underscores, any syntactically valid TLD,
     * single-label names, special-use names and any IP literals.
     */
    INTERNAL,
    ;

    /** The policy of this preset without changes. */
    public fun policy(): UrlPolicy = UrlPolicy.of(this)
}
