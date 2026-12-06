package dev.upwake.url.idna

import dev.upwake.url.internal.idna.Uts46

/**
 * UTS #46 Unicode IDNA Compatibility Processing, nontransitional, on the Unicode data bundled with the library
 * (see [dev.upwake.url.data.DataVersions.unicode]). The result does not depend on the JDK.
 */
public object Idna {
    /**
     * Converts [domain] to its ASCII form (ToASCII), for example `bücher.de` to `xn--bcher-kva.de`.
     */
    @JvmStatic
    @JvmOverloads
    public fun toAscii(
        domain: String,
        options: IdnaOptions = IdnaOptions.DEFAULT,
    ): IdnaResult {
        val result = Uts46.toAscii(domain, options)
        return IdnaResult(result.ascii(), result.errors)
    }

    /**
     * Converts [domain] to its Unicode form (ToUnicode), for example `xn--bcher-kva.de` to `bücher.de`.
     * [IdnaFlag.VERIFY_DNS_LENGTH] does not apply to ToUnicode.
     */
    @JvmStatic
    @JvmOverloads
    public fun toUnicode(
        domain: String,
        options: IdnaOptions = IdnaOptions.DEFAULT,
    ): IdnaResult {
        val result = Uts46.toUnicode(domain, options)
        return IdnaResult(result.unicode(), result.errors)
    }
}
