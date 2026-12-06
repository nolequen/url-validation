package dev.upwake.url

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class SsrfCorpusTest {
    private val web = UrlValidator.default()

    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        value = [
            "http://127.1/|host.numeric_ipv4",
            "http://0x7f.0.0.1/|host.numeric_ipv4",
            "http://2130706433/|host.numeric_ipv4",
            "http://017700000001/|host.numeric_ipv4",
            "http://foo.0x1/|domain.numeric_tld",
            "http://１２７．０．０．１/|host.numeric_ipv4",
            "http://127。0。0。1/|host.numeric_ipv4",
            "http://[::ffff:127.0.0.1]/|ip.category_not_allowed",
            "http://[::ffff:7f00:1]/|ip.category_not_allowed",
            "http://[64:ff9b::7f00:1]/|ip.category_not_allowed",
            "http://[64:ff9b:1:7f00:0:100::]/|ip.category_not_allowed",
            "http://[2002:7f00:1::]/|ip.category_not_allowed",
            "http://[fec0::1]/|ip.category_not_allowed",
            "http://loca%6Chost/|host.pct_encoded",
            "http://localhost./|domain.special_use",
            "http://LOCALHOST/|domain.special_use",
            "https://good.com@evil.com/|userinfo.forbidden",
            "http://example.com/a/%2e%2e/%2e%2e|path.above_root",
            "http://169.254.169.254/latest/meta-data/|ip.category_not_allowed",
            "http://0.0.0.0/|ip.category_not_allowed",
            "http://[::]/|ip.category_not_allowed",
            "http://localhost.localdomain.localhost/|domain.special_use",
        ],
    )
    fun `ssrf bypass is rejected by the web preset`(
        input: String,
        code: String,
    ) {
        assertThat(web.validate(input).violations.map { it.code.id }).contains(code)
    }

    @Test
    fun `names resolving to private addresses pass without dns`() {
        assertThat(web.isValid("http://127.0.0.1.nip.io/")).isTrue()
    }
}
