package dev.upwake.url.build

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class IanaDataTest {
    private fun fixture(name: String): Source {
        val stream = checkNotNull(javaClass.getResourceAsStream("/iana/$name")) { "Missing fixture $name" }
        return Source("https://example.test/$name", stream.use { it.readBytes() })
    }

    @Test
    fun `tld list is lowercased and keeps the version`() {
        val resource = IanaData.tlds(fixture("tlds.txt"))

        assertThat(resource.rows).containsExactly(listOf("aaa"), listOf("com"), listOf("xn--p1ai"))
        assertThat(resource.header).containsEntry("Version", "2026120500").containsKey("SHA-256")
    }

    @ParameterizedTest
    @ValueSource(strings = ["AAA\nCOM\n", "# Version 2026120500, Last Updated\n", "# Version 1, x\nCO M\n"])
    fun `tld list in an unexpected format fails`(text: String) {
        assertThatThrownBy { IanaData.tlds(Source("https://example.test", text.toByteArray())) }
            .isInstanceOf(IllegalStateException::class.java)
    }

    @Test
    fun `special-use names drop the root dot and keep deprecation`() {
        val resource = IanaData.specialUse(fixture("special-use.xml"))

        assertThat(resource.rows).containsExactly(
            listOf("alt", "active"),
            listOf("eap-noob.arpa", "deprecated"),
            listOf("localhost", "active"),
        )
        assertThat(resource.header).containsEntry("Updated", "2026-05-22")
    }

    @Test
    fun `uri schemes come from the main registry only`() {
        val resource = IanaData.uriSchemes(fixture("uri-schemes.xml"))

        assertThat(resource.rows).containsExactly(
            listOf("https", "permanent"),
            listOf("ms-settings", "provisional"),
            listOf("shttp", "historical"),
        )
    }

    @Test
    fun `uri scheme with an unknown status fails`() {
        val xml =
            """
            <registry xmlns="http://www.iana.org/assignments"><updated>2026-01-01</updated>
            <registry id="uri-schemes-1"><record><value>x</value><status>Frozen</status></record></registry></registry>
            """.trimIndent()

        assertThatThrownBy { IanaData.uriSchemes(Source("https://example.test", xml.toByteArray())) }
            .hasMessageContaining("frozen")
    }

    @Test
    fun `ipv4 records split address lists and normalize reachability`() {
        val resource = IanaData.ipSpecial(fixture("ipv4-special.xml"), "iana-ipv4-special-registry-1")

        assertThat(resource.rows).containsExactly(
            listOf("127.0.0.0/8", "false", "Loopback"),
            listOf("192.0.0.170/32", "false", "NAT64/DNS64 Discovery"),
            listOf("192.0.0.171/32", "false", "NAT64/DNS64 Discovery"),
            listOf("192.88.99.0/24", "", "Deprecated (6to4 Relay Anycast)"),
        )
    }

    @Test
    fun `ipv6 records keep not applicable reachability`() {
        val resource = IanaData.ipSpecial(fixture("ipv6-special.xml"), "iana-ipv6-special-registry-1")

        assertThat(resource.rows.map { it.take(2) }).containsExactly(
            listOf("::ffff:0:0/96", "false"),
            listOf("2001::/32", "n/a"),
            listOf("2002::/16", "n/a"),
        )
    }

    @Test
    fun `missing registry fails instead of producing an empty resource`() {
        assertThatThrownBy { IanaData.ipSpecial(fixture("ipv4-special.xml"), "renamed-registry") }
            .hasMessageContaining("renamed-registry")
    }

    @Test
    fun `document type declarations are rejected`() {
        val xml = """<?xml version="1.0"?><!DOCTYPE r [<!ENTITY x "y">]><registry><updated>&x;</updated></registry>"""

        assertThatThrownBy { IanaData.specialUse(Source("https://example.test", xml.toByteArray())) }
            .hasMessageContaining("DOCTYPE")
    }
}
