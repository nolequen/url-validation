package dev.upwake.url.internal

import dev.upwake.url.Component
import dev.upwake.url.Span
import dev.upwake.url.StandardCode
import dev.upwake.url.internal.parser.HostKind
import dev.upwake.url.internal.parser.ParsedUrl
import dev.upwake.url.internal.parser.Parser
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource

class ParserTest {
    private fun parsed(input: String): ParsedUrl {
        val result = Parser.parse(input)
        assertThat(result.error).describedAs("error for %s", input).isNull()
        return checkNotNull(result.url)
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "ftp://ftp.is.co.za/rfc/rfc1808.txt",
            "http://www.ietf.org/rfc/rfc2396.txt",
            "ldap://[2001:db8::7]/c=GB?objectClass?one",
            "mailto:John.Doe@example.com",
            "news:comp.infosystems.www.servers.unix",
            "tel:+1-816-555-1212",
            "telnet://192.0.2.16:80/",
            "urn:oasis:names:specification:docbook:dtd:xml:4.1.2",
            "foo://example.com:8042/over/there?name=ferret#nose",
            "file:///etc/hosts",
            "http://[fe80::1%25eth0]/",
            "http://[v7.fe80::abcd]/",
            "http://user:pass@host:/",
            "a:",
            "http://пример.рф/путь?запрос#фрагмент",
            "http://example.com/?",
        ],
    )
    fun `rfc 3986 and rfc 3987 examples parse`(input: String) {
        assertThat(Parser.parse(input).error).isNull()
    }

    @Test
    fun `components and spans of a full url`() {
        val url = parsed("HTTP://user:pw@Example.com:8080/a/b?q=1#frag")

        assertThat(url.scheme.text).isEqualTo("http")
        assertThat(url.userInfo?.text).isEqualTo("user:pw")
        assertThat(url.host?.text).isEqualTo("Example.com")
        assertThat(url.host?.span).isEqualTo(Span(15, 26))
        assertThat(url.port?.text).isEqualTo("8080")
        assertThat(url.path.text).isEqualTo("/a/b")
        assertThat(url.query?.text).isEqualTo("q=1")
        assertThat(url.fragment?.span).isEqualTo(Span(40, 44))
    }

    @ParameterizedTest
    @CsvSource(
        "http://127.0.0.1/, IPV4",
        "http://127.1/, REG_NAME",
        "http://[::1]/, IPV6",
        "http://[v1.x]/, IP_FUTURE",
        "http://example.com/, REG_NAME",
        "http://loca%6Chost/, REG_NAME",
    )
    fun `host kind follows the fixed order`(
        input: String,
        kind: String,
    ) {
        assertThat(parsed(input).host?.kind).isEqualTo(HostKind.valueOf(kind))
    }

    @Test
    fun `zone id is decoded`() {
        assertThat(parsed("http://[fe80::1%25en%301]/").host?.zoneId).isEqualTo("en01")
    }

    @Test
    fun `absent and empty query differ`() {
        assertThat(parsed("http://h/p").query).isNull()
        assertThat(parsed("http://h/p?").query?.text).isEmpty()
    }

    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        value = [
            "//example.com/|SCHEME|syntax.scheme_missing|0|14",
            "/path|SCHEME|syntax.scheme_missing|0|5",
            ":x|SCHEME|syntax.scheme_missing|0|2",
            "1http://x|SCHEME|syntax.scheme_char|0|1",
            "ht_tp://x|SCHEME|syntax.scheme_char|2|3",
            "http://exa mple.com/|HOST|syntax.authority_char|10|11",
            "http://a@b@c/|HOST|syntax.authority_char|10|11",
            "http://us<er@host/|USER_INFO|syntax.authority_char|9|10",
            "http://host:8o/|PORT|syntax.port_char|13|14",
            "http://host/a b|PATH|syntax.path_char|13|14",
            "http://host/?a\"b|QUERY|syntax.query_char|14|15",
            "http://host/#a#b|FRAGMENT|syntax.fragment_char|14|15",
            "http://host/%zz|PATH|syntax.pct_encoding|12|15",
            "http://host/%4|PATH|syntax.pct_encoding|12|14",
            "http://[::1/|HOST|syntax.ipv6|7|11",
            "http://[1::2::3]/|HOST|syntax.ipv6|7|16",
            "http://[::1]x/|HOST|syntax.authority_char|12|13",
            "http://[vz.x]/|HOST|syntax.ipvfuture|7|13",
            "http://[fe80::1%eth0]/|HOST|syntax.zone_id|15|20",
            "http://[fe80::1%25]/|HOST|syntax.zone_id|15|18",
            "http://[fe80::1%25a%FF]/|HOST|syntax.zone_id|15|22",
        ],
    )
    fun `syntax errors point at the offending part`(
        input: String,
        component: Component,
        code: String,
        start: Int,
        end: Int,
    ) {
        val error = checkNotNull(Parser.parse(input).error)

        assertThat(error.component).isEqualTo(component)
        assertThat(error.code).isEqualTo(StandardCode.of(code))
        assertThat(error.span).isEqualTo(Span(start, end))
    }

    @Test
    fun `lenient characters are recorded, not rejected, in query and fragment`() {
        val url = parsed("http://h/?a[0]=1#x|y")

        assertThat(url.query?.firstLenient).isEqualTo(11)
        assertThat(url.fragment?.firstLenient).isEqualTo(18)
    }

    @Test
    fun `iri characters are recorded per component`() {
        val url = parsed("http://h/aé?😀")

        assertThat(url.path.firstNonAscii).isEqualTo(10)
        assertThat(url.query?.firstNonAscii).isEqualTo(12)
    }

    @ParameterizedTest
    @ValueSource(strings = ["http://h/￾", "http://h/\uD800", "http://h/\u0085", "http://h/#"])
    fun `non-ascii outside the iri grammar is rejected`(input: String) {
        assertThat(Parser.parse(input).error).isNotNull()
    }
}
