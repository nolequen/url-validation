package dev.upwake.url.data

import dev.upwake.url.host.IpCategory
import dev.upwake.url.host.Ipv4Address
import dev.upwake.url.host.Ipv6Address
import dev.upwake.url.internal.data.TsvData
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test

class DataTest {
    @Test
    fun `bundled data has versions`() {
        assertThat(DataVersions.tlds).matches("\\d{10}")
        assertThat(DataVersions.unicode).isEqualTo("18.0.0")
        assertThat(listOf(DataVersions.specialUse, DataVersions.uriSchemes, DataVersions.ipv4Special, DataVersions.ipv6Special))
            .allMatch { it.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) }
    }

    @Test
    fun `iana tlds include generic, country and idn tlds`() {
        val tlds = Tlds.iana()

        assertThat(listOf("com", "ru", "xn--p1ai", "рф", "COM")).allMatch { it in tlds }
        assertThat("zzzz" in tlds).isFalse()
    }

    @Test
    fun `tld sets combine`() {
        val tlds = Tlds.iana() + "corp" - "com"

        assertThat("corp" in tlds).isTrue()
        assertThat("com" in tlds).isFalse()
        assertThat(Tlds.of("рф")).isEqualTo(Tlds.of("XN--P1AI"))
    }

    @Test
    fun `tld list in iana format is parsed`() {
        val tlds = Tlds.parseIana("# Version 1\nCORP\nsrv\n\n".byteInputStream())

        assertThat(tlds.toSet()).containsExactlyInAnyOrder("corp", "srv")
    }

    @Test
    fun `invalid tld is rejected`() {
        assertThatThrownBy { Tlds.of("a.b") }.isInstanceOf(IllegalArgumentException::class.java).hasMessageContaining("a.b")
    }

    @Test
    fun `special-use entries are classified`() {
        val registry = SpecialUseDomains.embedded()

        assertThat(registry.names()).contains("localhost", "home.arpa", "onion")
        assertThat(registry.categoryOf("localhost.")).isEqualTo(SpecialUseCategory.LOCAL)
        assertThat(registry.categoryOf("10.in-addr.arpa")).isEqualTo(SpecialUseCategory.REVERSE_ZONE)
    }

    @Test
    fun `uri schemes have statuses`() {
        val schemes = UriSchemes.embedded()

        assertThat(schemes.statusOf("HTTPS")).isEqualTo(SchemeStatus.PERMANENT)
        assertThat(schemes.names(SchemeStatus.PERMANENT)).contains("http", "mailto", "urn")
        assertThat(schemes.statusOf("made-up")).isNull()
    }

    @Test
    fun `ip registry uses the narrowest range`() {
        val registry = IpRegistry.embedded()

        assertThat(registry.categoryOf(Ipv4Address.parse("192.0.0.9"))).isEqualTo(IpCategory.GLOBAL_EXCEPTION)
        assertThat(registry.isGloballyReachable(Ipv4Address.parse("192.0.0.9"))).isTrue()
        assertThat(registry.categoryOf(Ipv4Address.parse("192.0.0.100"))).isEqualTo(IpCategory.OTHER_NON_GLOBAL)
        assertThat(registry.categoryOf(Ipv4Address.parse("8.8.8.8"))).isNull()
        assertThat(registry.isGloballyReachable(Ipv6Address.parse("4000::1"))).isFalse()
    }

    @Test
    fun `missing resource fails with its name`() {
        assertThatThrownBy { TsvData.load("missing.tsv") }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessageContaining("missing.tsv")
    }
}
