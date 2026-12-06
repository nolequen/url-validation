package dev.upwake.url

import dev.upwake.url.data.SchemeStatus
import dev.upwake.url.data.UriSchemes
import dev.upwake.url.internal.frozenSet
import java.util.Locale

/**
 * Which schemes are allowed: an explicit set, the schemes registered with IANA in the given statuses, or any scheme
 * that matches the RFC 3986 grammar.
 */
public class SchemePolicy private constructor(
    schemes: Set<String>,
    statuses: Set<SchemeStatus>,
    private val any: Boolean,
) {
    private val schemes: Set<String> = schemes.frozenSet()
    private val statuses: Set<SchemeStatus> = statuses.frozenSet()

    /** The explicitly allowed schemes; empty unless created with [of]. */
    public val allowed: Set<String> get() = schemes

    /** The allowed registration statuses; empty unless created with [registered]. */
    public val registeredStatuses: Set<SchemeStatus> get() = statuses

    internal fun allows(scheme: String): Boolean =
        any || scheme in schemes || statuses.isNotEmpty() && UriSchemes.embedded().statusOf(scheme) in statuses

    override fun equals(other: Any?): Boolean =
        other is SchemePolicy && schemes == other.schemes && statuses == other.statuses && any == other.any

    override fun hashCode(): Int = (schemes.hashCode() * 31 + statuses.hashCode()) * 2 + if (any) 1 else 0

    override fun toString(): String =
        when {
            any -> "SchemePolicy(any)"
            statuses.isNotEmpty() -> "SchemePolicy(registered $statuses)"
            else -> "SchemePolicy($schemes)"
        }

    public companion object {
        private val any = SchemePolicy(emptySet(), emptySet(), true)
        private val schemePattern = Regex("[a-z][a-z0-9+.-]*")

        /** Any scheme that matches the grammar. */
        @JvmStatic
        public fun any(): SchemePolicy = any

        /**
         * Exactly the given schemes, case-insensitive.
         *
         * @throws IllegalArgumentException if the set is empty or a scheme does not match the grammar.
         */
        @JvmStatic
        public fun of(vararg schemes: String): SchemePolicy {
            require(schemes.isNotEmpty()) { "schemes must not be empty" }
            val normalized = schemes.map { it.lowercase(Locale.ROOT) }.toSet()
            normalized.forEach { require(schemePattern.matches(it)) { "Invalid scheme: $it" } }
            return SchemePolicy(normalized, emptySet(), false)
        }

        /**
         * The schemes of the bundled IANA registry with the given statuses, for example
         * `registered(SchemeStatus.PERMANENT)`.
         *
         * @throws IllegalArgumentException if no status is given.
         */
        @JvmStatic
        public fun registered(vararg statuses: SchemeStatus): SchemePolicy {
            require(statuses.isNotEmpty()) { "statuses must not be empty" }
            return SchemePolicy(emptySet(), statuses.toSet(), false)
        }
    }
}
