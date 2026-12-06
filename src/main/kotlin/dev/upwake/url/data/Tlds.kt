package dev.upwake.url.data

import dev.upwake.url.idna.Idna
import dev.upwake.url.internal.data.TsvData
import dev.upwake.url.internal.frozenSet
import java.io.InputStream

/**
 * An immutable set of top-level domains in ASCII form.
 *
 * Values are normalized with UTS #46 ToASCII and lowercased, so `of("рф")` and `of("XN--P1AI")` give the same set.
 */
public class Tlds private constructor(
    names: Set<String>,
) {
    private val names: Set<String> = names.frozenSet()

    /** Number of TLDs. */
    public val size: Int get() = names.size

    /** The TLDs in ASCII form. */
    public fun toSet(): Set<String> = names

    /** Whether the set contains [tld], in any form ToASCII accepts. */
    public operator fun contains(tld: String): Boolean = normalizeOrNull(tld)?.let { it in names } ?: false

    /**
     * A set with the given TLDs added, for example `Tlds.iana() + "corp"`.
     *
     * @throws IllegalArgumentException if a value is not a valid label.
     */
    public operator fun plus(tlds: Iterable<String>): Tlds = Tlds(names + tlds.map(::normalize))

    /** A set with the given TLDs added, see [plus]. */
    public fun plus(vararg tlds: String): Tlds = plus(tlds.asList())

    /** A set with the given TLDs added. */
    public operator fun plus(tld: String): Tlds = plus(listOf(tld))

    /** A set with the TLDs of [other] added. */
    public operator fun plus(other: Tlds): Tlds = Tlds(names + other.names)

    /**
     * A set without the given TLDs.
     *
     * @throws IllegalArgumentException if a value is not a valid label.
     */
    public operator fun minus(tlds: Iterable<String>): Tlds = Tlds(names - tlds.map(::normalize).toSet())

    /** A set without the given TLDs, see [minus]. */
    public fun minus(vararg tlds: String): Tlds = minus(tlds.asList())

    /** A set without the given TLD. */
    public operator fun minus(tld: String): Tlds = minus(listOf(tld))

    /** A set without the TLDs of [other]. */
    public operator fun minus(other: Tlds): Tlds = Tlds(names - other.names)

    override fun equals(other: Any?): Boolean = other is Tlds && names == other.names

    override fun hashCode(): Int = names.hashCode()

    override fun toString(): String = "Tlds(${names.size})"

    public companion object {
        private val iana: Tlds by lazy {
            val data = TsvData.load("tlds.tsv")
            Tlds(data.rows(1).map { it[0] }.toSet())
        }

        /** The IANA root zone TLD list bundled with the library, see [DataVersions.tlds]. */
        @JvmStatic
        public fun iana(): Tlds = iana

        /**
         * A set of the given TLDs.
         *
         * @throws IllegalArgumentException if a value is not a valid label.
         */
        @JvmStatic
        public fun of(vararg tlds: String): Tlds = Tlds(tlds.map(::normalize).toSet())

        /**
         * A set of the given TLDs.
         *
         * @throws IllegalArgumentException if a value is not a valid label.
         */
        @JvmStatic
        public fun of(tlds: Iterable<String>): Tlds = Tlds(tlds.map(::normalize).toSet())

        /**
         * Reads a list in the format of the IANA `tlds-alpha-by-domain.txt`: one TLD per line, `#` starts a comment.
         * The stream is read to the end but not closed.
         *
         * @throws IllegalArgumentException if a value is not a valid label.
         */
        @JvmStatic
        public fun parseIana(input: InputStream): Tlds {
            val lines = input.bufferedReader(Charsets.UTF_8).readLines()
            return of(lines.map { it.substringBefore('#').trim() }.filter(String::isNotEmpty))
        }

        private fun normalizeOrNull(tld: String): String? {
            val result = Idna.toAscii(tld)
            return if (result.isValid && '.' !in result.value) result.value else null
        }

        private fun normalize(tld: String): String = requireNotNull(normalizeOrNull(tld)) { "Invalid top-level domain: $tld" }
    }
}
