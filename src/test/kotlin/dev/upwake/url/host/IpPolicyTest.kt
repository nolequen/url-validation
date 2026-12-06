package dev.upwake.url.host

import dev.upwake.url.data.IpRegistry
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource

class IpPolicyTest {
    private val registry = IpRegistry.embedded()

    private fun rejection(
        policy: IpPolicy,
        text: String,
    ): String? {
        val ipv4 = Ipv4Address.parseOrNull(text)
        return if (ipv4 != null) policy.rejection(ipv4, registry) else policy.rejection(Ipv6Address.parse(text), registry)
    }

    @ParameterizedTest
    @CsvSource(
        "127.0.0.1, LOOPBACK",
        "10.1.2.3, PRIVATE",
        "100.64.0.1, SHARED",
        "169.254.169.254, LINK_LOCAL",
        "0.0.0.0, UNSPECIFIED",
        "0.1.2.3, UNSPECIFIED",
        "192.0.2.1, DOCUMENTATION",
        "198.18.0.1, BENCHMARKING",
        "224.0.0.1, MULTICAST",
        "239.255.255.250, MULTICAST",
        "255.255.255.255, BROADCAST",
        "240.0.0.1, RESERVED",
        "192.0.0.8, OTHER_NON_GLOBAL",
        "::1, LOOPBACK",
        "::, UNSPECIFIED",
        "fe80::1, LINK_LOCAL",
        "fc00::1, PRIVATE",
        "fec0::1, PRIVATE",
        "ff02::1, MULTICAST",
        "2001:db8::1, DOCUMENTATION",
        "3fff::1, DOCUMENTATION",
        "2001::1, TRANSLATION",
        "4000::1, RESERVED",
        "::ffff:8.8.8.8, TRANSLATION",
        "::ffff:127.0.0.1, TRANSLATION",
        "::ffff:7f00:1, TRANSLATION",
        "64:ff9b::7f00:1, TRANSLATION",
        "64:ff9b::808:808, TRANSLATION",
        "64:ff9b:1:7f00:0:100::, TRANSLATION",
        "2002:7f00:1::, LOOPBACK",
        "2002:c000:0201::1, DOCUMENTATION",
        "::7f00:1, TRANSLATION",
    )
    fun `global only rejects non-global addresses with the narrowest category`(
        address: String,
        category: String,
    ) {
        assertThat(rejection(IpPolicy.globalOnly(), address)).isEqualTo(category)
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "8.8.8.8", "1.1.1.1", "192.0.0.9", "192.0.0.10", "192.31.196.1", "2001:4860:4860::8888", "2606:4700::1",
            "2002:808:808::1", "2001:1::1", "2001:4:112::1",
        ],
    )
    fun `global only accepts globally reachable addresses`(address: String) {
        assertThat(rejection(IpPolicy.globalOnly(), address)).isNull()
    }

    @Test
    fun `allow all accepts loopback`() {
        assertThat(rejection(IpPolicy.allowAll(), "127.0.0.1")).isNull()
    }

    @Test
    fun `forbidden categories reject only those categories`() {
        val policy = IpPolicy.forbidding(IpCategory.LOOPBACK, IpCategory.LINK_LOCAL)

        assertThat(listOf("127.0.0.1", "169.254.169.254", "10.0.0.1", "::ffff:127.0.0.1").map { rejection(policy, it) })
            .containsExactly("LOOPBACK", "LINK_LOCAL", null, "LOOPBACK")
    }

    @Test
    fun `allowing cidr overrides a forbidden category`() {
        val policy = IpPolicy.globalOnly().allow("10.1.0.0/16")

        assertThat(listOf("10.1.2.3", "10.2.0.1").map { rejection(policy, it) }).containsExactly(null, "PRIVATE")
    }

    @Test
    fun `denying cidr overrides an allowed address`() {
        val policy = IpPolicy.allowAll().deny("203.0.113.0/24", "2001:db8:1::/48")

        assertThat(listOf("203.0.113.7", "2001:db8:1::5", "8.8.8.8").map { rejection(policy, it) })
            .containsExactly("203.0.113.0/24", "2001:db8:1::/48", null)
    }

    @Test
    fun `narrower cidr wins and denial wins a tie`() {
        val policy = IpPolicy.allowAll().deny("10.0.0.0/8", "10.9.0.0/16").allow("10.1.0.0/16", "10.9.0.0/16")

        assertThat(listOf("10.1.0.1", "10.2.0.1", "10.9.0.1").map { rejection(policy, it) })
            .containsExactly(null, "10.0.0.0/8", "10.9.0.0/16")
    }

    @Test
    fun `denied ipv4 cidr also applies to the embedded address`() {
        val policy = IpPolicy.allowAll().deny("127.0.0.0/8")

        assertThat(rejection(policy, "::ffff:127.0.0.1")).isEqualTo("127.0.0.0/8")
    }

    @ParameterizedTest
    @ValueSource(
        strings = ["10.0.0.1/8", "10.0.0.0/33", "10.0.0.0", "::1/129", "example.com/8", "2001:db8::1/64", "2001:db8:0:1::/48", "::1/0"],
    )
    fun `malformed cidr is rejected`(cidr: String) {
        assertThatThrownBy { IpPolicy.allowAll().deny(cidr) }.isInstanceOf(IllegalArgumentException::class.java)
    }
}
