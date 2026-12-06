package dev.upwake.url.data

import dev.upwake.url.internal.data.TsvData
import dev.upwake.url.internal.idna.UnicodeTables

/**
 * Versions of the data bundled with the library.
 */
public object DataVersions {
    /** The version of the IANA TLD list, for example `2026120500`. */
    @JvmStatic
    public val tlds: String by lazy { TsvData.load("tlds.tsv").headerValue("Version") }

    /** The last update date of the IANA Special-Use Domain Names registry. */
    @JvmStatic
    public val specialUse: String by lazy { TsvData.load("special-use.tsv").headerValue("Updated") }

    /** The last update date of the IANA URI Schemes registry. */
    @JvmStatic
    public val uriSchemes: String by lazy { TsvData.load("uri-schemes.tsv").headerValue("Updated") }

    /** The last update date of the IANA IPv4 Special-Purpose Address registry. */
    @JvmStatic
    public val ipv4Special: String by lazy { TsvData.load("ipv4-special.tsv").headerValue("Updated") }

    /** The last update date of the IANA IPv6 Special-Purpose Address registry. */
    @JvmStatic
    public val ipv6Special: String by lazy { TsvData.load("ipv6-special.tsv").headerValue("Updated") }

    /** The Unicode version of the IDNA and normalization data, for example `18.0.0`. */
    @JvmStatic
    public val unicode: String get() = UnicodeTables.instance.version
}
