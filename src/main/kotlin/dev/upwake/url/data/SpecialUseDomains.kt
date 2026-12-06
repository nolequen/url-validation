package dev.upwake.url.data

import dev.upwake.url.internal.data.TsvData
import dev.upwake.url.internal.frozenSet

/**
 * What a special-use domain name is for, from the library's classification of the IANA registry.
 */
public enum class SpecialUseCategory {
    /** Resolved only locally: `localhost`, `local`, `home.arpa`. */
    LOCAL,

    /** Never resolves: `invalid`, `test`. */
    RESERVED_NONRESOLVING,

    /** Reserved for documentation: `example` and `example.com`, `example.net`, `example.org`. */
    DOCUMENTATION,

    /** Reverse DNS zones of special-purpose address ranges. */
    REVERSE_ZONE,

    /** Resolved by special means: `onion`, `alt`, `ipv4only.arpa` and other protocol names. */
    SPECIAL_RESOLUTION,

    /** Resolves in the public DNS without special handling. */
    PUBLIC,
}

/**
 * The IANA Special-Use Domain Names registry bundled with the library, with the category of each entry.
 * Entry names are lowercase ASCII without the trailing root dot, for example `localhost` or `home.arpa`.
 */
public class SpecialUseDomains private constructor(
    private val entries: Map<String, Entry>,
) {
    internal class Entry(
        val category: SpecialUseCategory?,
        val webAllowed: Boolean,
        val internalAllowed: Boolean,
    )

    private val names: Set<String> = entries.keys.frozenSet()

    /** The entry names. */
    public fun names(): Set<String> = names

    /** The category of the entry [name], or `null` if it is not an entry or not classified. */
    public fun categoryOf(name: String): SpecialUseCategory? = entries[name.lowercase().removeSuffix(".")]?.category

    internal fun entry(name: String): Entry? = entries[name]

    public companion object {
        private val embedded: SpecialUseDomains by lazy { load() }

        /** The registry bundled with the library, see [DataVersions.specialUse]. */
        @JvmStatic
        public fun embedded(): SpecialUseDomains = embedded

        private fun load(): SpecialUseDomains {
            val classification =
                TsvData.load("classification/special-use.tsv").rows(4).associate { row ->
                    val category =
                        SpecialUseCategory.entries.firstOrNull { it.name == row[1] }
                            ?: throw IllegalStateException("Data resource classification/special-use.tsv: unknown category ${row[1]}")
                    row[0] to Entry(category, row[2] == "ALLOW", row[3] == "ALLOW")
                }
            val entries =
                TsvData.load("special-use.tsv").rows(1).associate { row ->
                    row[0] to (classification[row[0]] ?: Entry(null, webAllowed = false, internalAllowed = true))
                }
            return SpecialUseDomains(entries)
        }
    }
}
