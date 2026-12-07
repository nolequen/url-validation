package dev.upwake.url

import dev.upwake.url.data.Tlds
import dev.upwake.url.host.HostSyntax
import dev.upwake.url.host.IpPolicy
import dev.upwake.url.host.PortRange
import dev.upwake.url.host.TldPolicy
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test

class UrlPolicyTest {
    @Test
    fun `presets match the design table`() {
        val rfc = UrlPolicy.of(Preset.RFC3986)
        val web = UrlPolicy.of(Preset.WEB)
        val internal = UrlPolicy.of(Preset.INTERNAL)

        assertThat(listOf(rfc, web, internal).map { it.userInfo })
            .containsExactly(UserInfoPolicy.ALLOWED, UserInfoPolicy.FORBIDDEN, UserInfoPolicy.USER_ONLY)
        assertThat(listOf(rfc, web, internal).map { it.domain.syntax })
            .containsExactly(HostSyntax.REG_NAME, HostSyntax.LDH, HostSyntax.LDH_UNDERSCORE)
        assertThat(listOf(rfc, web, internal).map { it.hostPercentEncoding })
            .containsExactly(Allowance.ALLOWED, Allowance.FORBIDDEN, Allowance.FORBIDDEN)
        assertThat(
            listOf(rfc, web, internal).map { it.ip },
        ).containsExactly(IpPolicy.allowAll(), IpPolicy.globalOnly(), IpPolicy.allowAll())
        assertThat(listOf(rfc, web, internal).map { it.hostTypes.contains(HostType.IP_FUTURE) }).containsExactly(true, false, false)
        assertThat(
            listOf(rfc, web, internal).map {
                it.portRanges
            },
        ).containsExactly(emptyList(), listOf(PortRange.of(1, 65535)), listOf(PortRange.of(1, 65535)))
        assertThat(
            listOf(rfc, web, internal).map { it.emptyPort },
        ).containsExactly(Allowance.ALLOWED, Allowance.FORBIDDEN, Allowance.FORBIDDEN)
        assertThat(
            listOf(rfc, web, internal).map { it.pathAboveRoot },
        ).containsExactly(Allowance.ALLOWED, Allowance.FORBIDDEN, Allowance.ALLOWED)
        assertThat(listOf(rfc, web, internal).map { it.iri }).containsExactly(Allowance.FORBIDDEN, Allowance.ALLOWED, Allowance.ALLOWED)
        assertThat(listOf(rfc, web, internal).map { it.maxLength }).containsExactly(null, 8000, 8000)
        assertThat(
            listOf(rfc, web, internal).map {
                it.domain.singleLabel
            },
        ).containsExactly(Allowance.ALLOWED, Allowance.FORBIDDEN, Allowance.ALLOWED)
        assertThat(
            listOf(rfc, web, internal).map { it.domain.tlds },
        ).containsExactly(TldPolicy.none(), TldPolicy.of(Tlds.iana()), TldPolicy.anySyntactic())
        assertThat(listOf(rfc, web, internal).map { it.zoneId }).containsOnly(Allowance.FORBIDDEN)
        assertThat(listOf(rfc, web, internal).map { it.path }).containsOnly(Presence.OPTIONAL)
    }

    @Test
    fun `builder round-trips a policy`() {
        val policy =
            urlPolicy(Preset.WEB) {
                schemes("https")
                port(Presence.REQUIRED)
                path(Presence.FORBIDDEN)
                rule { emptyList() }
            }

        assertThat(policy.toBuilder().build()).isEqualTo(policy)
        assertThat(policy).isNotEqualTo(UrlPolicy.of(Preset.WEB))
    }

    @Test
    fun `scheme rules are validated`() {
        assertThatThrownBy { SchemePolicy.of() }.isInstanceOf(IllegalArgumentException::class.java)
        assertThatThrownBy { SchemePolicy.of("1http") }.hasMessageContaining("1http")
        assertThatThrownBy { SchemePolicy.registered() }.isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    fun `invalid port range names the values`() {
        assertThatThrownBy { PortRange.of(10, 70000) }.hasMessageContaining("10-70000")
    }

    @Test
    fun `empty host types are rejected`() {
        assertThatThrownBy { urlPolicy(Preset.WEB) { hostTypes() } }.hasMessageContaining("hostTypes")
    }

    @Test
    fun `custom code cannot reuse a standard id`() {
        assertThatThrownBy { CustomCode("scheme.not_allowed") }.hasMessageContaining("scheme.not_allowed")
    }

    @Test
    fun `standard codes are listed and looked up by id`() {
        assertThat(StandardCode.all()).contains(StandardCode.DOMAIN_TLD_UNKNOWN, StandardCode.HOST_ZONE_ID_FORBIDDEN)
        assertThat(StandardCode.all().map { it.id }).doesNotHaveDuplicates()
        assertThat(StandardCode.of("domain.tld_unknown")).isSameAs(StandardCode.DOMAIN_TLD_UNKNOWN)
    }
}
