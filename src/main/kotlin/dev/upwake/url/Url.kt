package dev.upwake.url

import dev.upwake.url.host.Host

/**
 * A URL that passed validation, with its components as written (the scheme in lowercase) and a typed [host].
 */
public class Url internal constructor(
    /** The validated input. */
    public val input: String,
    /** The scheme in lowercase. */
    public val scheme: String,
    /** The user information without the `@`, or `null`. */
    public val userInfo: String?,
    /** The host, or `null` if there is no authority. An empty host (`file:///`) is a [Host.RegName] with an empty value. */
    public val host: Host?,
    /** The port digits, `""` for an empty port (`host:`), or `null` if there is no port. */
    public val port: String?,
    /** The path, possibly empty. */
    public val path: String,
    /** The query without `?`: `null` if absent, `""` if present but empty. */
    public val query: String?,
    /** The fragment without `#`: `null` if absent, `""` if present but empty. */
    public val fragment: String?,
    private val spans: Map<Component, Span>,
) {
    /** The port as a number, or `null` if there is none, it is empty or it does not fit an `Int`. */
    public val portNumber: Int? get() = port?.toIntOrNull()

    /** The position of [component] in [input], or `null` if the URL does not have it. [Component.INPUT] is the whole input. */
    public fun span(component: Component): Span? = if (component == Component.INPUT) Span(0, input.length) else spans[component]

    override fun equals(other: Any?): Boolean = other is Url && input == other.input && host == other.host

    override fun hashCode(): Int = 31 * input.hashCode() + host.hashCode()

    override fun toString(): String = input
}

/**
 * A user check run after the built-in checks of a successfully parsed URL, even if they found violations.
 * Return violations with a [CustomCode], for example to allow only certain hosts.
 */
public fun interface UrlRule {
    /** The violations of [url]; an empty list if it passes. */
    public fun check(url: Url): List<Violation>
}
