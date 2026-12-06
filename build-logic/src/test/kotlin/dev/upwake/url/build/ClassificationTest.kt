package dev.upwake.url.build

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class ClassificationTest {
    private val specialUseRegistry = TsvResource(emptyMap(), listOf(listOf("localhost", "active"), listOf("alt", "active")))
    private val ipRegistry =
        TsvResource(
            emptyMap(),
            listOf(listOf("127.0.0.0/8", "false", "Loopback"), listOf("2002::/16", "n/a", "6to4")),
        )

    @Test
    fun `complete special-use classification passes`() {
        val classification =
            TsvResource(
                emptyMap(),
                listOf(
                    listOf("localhost", "LOCAL", "DENY", "ALLOW", "RFC 6761"),
                    listOf("alt", "SPECIAL_RESOLUTION", "DENY", "ALLOW", "RFC 9476"),
                ),
            )

        assertThat(Classification.checkSpecialUse(specialUseRegistry, classification)).isEmpty()
    }

    @Test
    fun `new special-use entry without classification fails`() {
        val classification = TsvResource(emptyMap(), listOf(listOf("localhost", "LOCAL", "DENY", "ALLOW", "RFC 6761")))

        assertThat(Classification.checkSpecialUse(specialUseRegistry, classification))
            .containsExactly("special-use.tsv: registry entry 'alt' has no classification")
    }

    @Test
    fun `special-use classification of a removed entry fails`() {
        val classification =
            TsvResource(
                emptyMap(),
                listOf(
                    listOf("localhost", "LOCAL", "DENY", "ALLOW", "RFC 6761"),
                    listOf("alt", "SPECIAL_RESOLUTION", "DENY", "ALLOW", "RFC 9476"),
                    listOf("gone", "LOCAL", "MAYBE", "ALLOW", "RFC 1"),
                ),
            )

        assertThat(Classification.checkSpecialUse(specialUseRegistry, classification)).containsExactly(
            "special-use.tsv: 'gone' decisions must be ALLOW or DENY",
            "special-use.tsv: 'gone' is no longer in the Special-Use Domain Names registry",
        )
    }

    @Test
    fun `ip classification matches the registry with added ranges`() {
        val classification =
            TsvResource(
                emptyMap(),
                listOf(
                    listOf("127.0.0.0/8", "LOOPBACK", "false", "iana"),
                    listOf("2002:0::/16", "TRANSLATION", "true", "iana"),
                    listOf("224.0.0.0/4", "MULTICAST", "false", "RFC 5771"),
                ),
            )

        assertThat(Classification.checkIp(listOf(ipRegistry), classification)).isEmpty()
    }

    @Test
    fun `ip classification contradicting the registry fails`() {
        val classification =
            TsvResource(
                emptyMap(),
                listOf(
                    listOf("127.0.0.0/8", "LOOPBACK", "true", "iana"),
                    listOf("2002::/16", "TRANSLATION", "true", "RFC 3056"),
                    listOf("10.0.0.0/8", "PRIVATE", "false", "iana"),
                ),
            )

        assertThat(Classification.checkIp(listOf(ipRegistry), classification)).containsExactly(
            "ip.tsv: '127.0.0.0/8' global=true contradicts Globally Reachable=false in the registry",
            "ip.tsv: '2002::/16' is in the IANA special-purpose registries, its source must be 'iana'",
            "ip.tsv: '10.0.0.0/8' is no longer in the IANA special-purpose registries",
        )
    }

    @Test
    fun `unclassified ip range is reported`() {
        val classification = TsvResource(emptyMap(), listOf(listOf("127.0.0.0/8", "LOOPBACK", "false", "iana")))

        assertThat(Classification.unclassifiedIp(listOf(ipRegistry), classification)).containsExactly("2002::/16")
    }
}
