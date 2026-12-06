package dev.upwake.url.data

import dev.upwake.url.internal.data.TsvData
import dev.upwake.url.internal.frozenSet

/**
 * The registration status of a URI scheme in the IANA registry.
 */
public enum class SchemeStatus {
    PERMANENT,
    PROVISIONAL,
    HISTORICAL,
}

/**
 * The IANA URI Schemes registry bundled with the library.
 */
public class UriSchemes private constructor(
    private val statuses: Map<String, SchemeStatus>,
) {
    /** The status of [scheme] (case-insensitive), or `null` if it is not registered. */
    public fun statusOf(scheme: String): SchemeStatus? = statuses[scheme.lowercase()]

    /** The lowercase names of the schemes with one of the given statuses. */
    public fun names(vararg statuses: SchemeStatus): Set<String> =
        this.statuses
            .filterValues { it in statuses }
            .keys
            .frozenSet()

    public companion object {
        private val embedded: UriSchemes by lazy {
            val statuses =
                TsvData.load("uri-schemes.tsv").rows(2).associate { row ->
                    val status =
                        SchemeStatus.entries.firstOrNull { it.name.equals(row[1], ignoreCase = true) }
                            ?: throw IllegalStateException("Data resource uri-schemes.tsv: unknown status ${row[1]}")
                    row[0] to status
                }
            UriSchemes(statuses)
        }

        /** The registry bundled with the library, see [DataVersions.uriSchemes]. */
        @JvmStatic
        public fun embedded(): UriSchemes = embedded
    }
}
