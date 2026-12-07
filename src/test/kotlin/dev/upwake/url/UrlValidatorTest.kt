package dev.upwake.url

import dev.upwake.url.host.Host
import dev.upwake.url.host.Ipv6Address
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource

class UrlValidatorTest {
    private val rfc3986 = UrlValidator.of(Preset.RFC3986)
    private val web = UrlValidator.default()
    private val internal = UrlValidator.of(Preset.INTERNAL)

    private fun codes(
        validator: UrlValidator,
        input: String,
    ): List<String> = validator.validate(input).violations.map { it.code.id }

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
            "foo://info.example.com?fred",
            "http://[v7.fe80::abcd]/",
            "http://127.1/",
            "http://a/b/c/../../../../g",
            "http://host:99999/",
            "http://host:/",
        ],
    )
    fun `rfc 3986 examples are valid under the rfc 3986 preset`(input: String) {
        assertThat(codes(rfc3986, input)).isEmpty()
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "https://example.com",
            "https://example.com/",
            "http://www.example.com:8080/a/b?q=1&r%5B%5D=2#frag",
            "https://bücher.de/straße?ü=1",
            "https://xn--bcher-kva.de/",
            "https://EXAMPLE.COM/",
            "https://example.com./",
            "https://sub.domain.example.co.uk/path",
            "https://8.8.8.8/",
            "https://[2001:4860:4860::8888]/",
            "https://example.com/a/../b",
            "https://пример.рф/",
            "https://example.com/?",
            "https://example.com/#",
            "https://a-b.example.com/",
        ],
    )
    fun `typical public urls are valid under the web preset`(input: String) {
        assertThat(codes(web, input)).isEmpty()
    }

    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        value = [
            "ftp://example.com/|scheme.not_allowed",
            "https://user@example.com/|userinfo.forbidden",
            "https://example.zzzz/|domain.tld_unknown",
            "https://localhost.localdomain.localhost/|domain.special_use",
            "https://service.local/|domain.special_use",
            "https://example.test/|domain.special_use",
            "https://com/|domain.single_label",
            "https://10.0.0.1/|ip.category_not_allowed",
            "https://[::1]/|ip.category_not_allowed",
            "https://[v1.x]/|host.type_not_allowed",
            "https://[2001:4860::1%25eth0]/|host.zone_id_forbidden",
            "https://example.com:0/|port.out_of_range",
            "https://example.com:65536/|port.out_of_range",
            "https://example.com:/|port.empty",
            "https://example.com/../a|path.above_root",
            "https://example.com/a?x[0]=1|query.char_lenient_only",
            "https://example.com/#a^b|fragment.char_lenient_only",
            "https://-a.example.com/|domain.label_hyphen",
            "https://a_b.example.com/|domain.label_char",
            "https://exa%6Dple.com/|host.pct_encoded",
            "https:example.com|authority.required",
            "https:///path|authority.required",
            "https://a..b.com/|domain.label_empty",
            "https://a.123/|domain.numeric_tld",
            "https://example.com/‎|input.bidi_control",
            "'https://example.com/\t'|input.control_char",
            "example.com|syntax.scheme_missing",
            "https://exa mple.com/|syntax.authority_char",
        ],
    )
    fun `web preset rejects with a specific code`(
        input: String,
        code: String,
    ) {
        assertThat(codes(web, input)).containsExactly(code)
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "http://my_service.example.com/",
            "http://localhost:8080/",
            "http://user@localhost/",
            "http://10.0.0.1/",
            "http://[::1]/",
            "http://gs-1.mercury.sj/",
            "http://gs-1.mercury.sj.srv:19100",
            "http://service.local/",
            "http://example.com/../a",
        ],
    )
    fun `internal preset allows internal hosts`(input: String) {
        assertThat(codes(internal, input)).isEmpty()
    }

    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        value = [
            "http://user:pass@localhost/|userinfo.password_forbidden",
            "http://gs-1.mercury.sj.s-v/|domain.tld_unknown",
            "http://127.1/|host.numeric_ipv4",
            "ftp://localhost/|scheme.not_allowed",
        ],
    )
    fun `internal preset rejects with a specific code`(
        input: String,
        code: String,
    ) {
        assertThat(codes(internal, input)).containsExactly(code)
    }

    @Test
    fun `custom tlds restrict internal hosts`() {
        val validator =
            UrlValidator(
                urlPolicy(Preset.INTERNAL) {
                    domain {
                        it.tlds(
                            dev.upwake.url.data.Tlds
                                .iana() + "srv",
                        )
                    }
                },
            )

        assertThat(validator.isValid("http://gs-1.mercury.sj.srv/")).isTrue()
        assertThat(codes(validator, "http://gs-1.mercury.sj.lan/")).containsExactly("domain.tld_unknown")
    }

    @Test
    fun `policy violations are all collected`() {
        assertThat(codes(web, "ftp://user@localhost:0/../x?a[]")).containsExactly(
            "scheme.not_allowed",
            "userinfo.forbidden",
            "domain.single_label",
            "domain.special_use",
            "port.out_of_range",
            "path.above_root",
            "query.char_lenient_only",
        )
    }

    @Test
    fun `violations of the readme example`() {
        val violations = web.validate("https://user@localhost:8080/").violations

        assertThat(violations.map { "${it.code} at ${it.span}: ${it.message}" }).containsExactly(
            "userinfo.forbidden at [8, 12): User information is not allowed",
            "domain.single_label at [13, 22): Single-label names are not allowed",
            "domain.special_use at [13, 22): 'localhost' is the special-use domain name 'localhost'",
        )
    }

    @Test
    fun `valid url exposes typed components`() {
        val url = web.validate("https://Bücher.de:8443/p?q#f").orThrow()

        assertThat(url.scheme).isEqualTo("https")
        assertThat(url.host).isEqualTo(Host.Domain("xn--bcher-kva.de", "bücher.de", false))
        assertThat((url.host as Host.Domain).unicode).isEqualTo("bücher.de")
        assertThat(url.portNumber).isEqualTo(8443)
        assertThat(url.query).isEqualTo("q")
        assertThat(url.span(Component.HOST)).isEqualTo(Span(8, 17))
    }

    @Test
    fun `ipv6 host is typed and canonical`() {
        val host =
            UrlValidator
                .of(Preset.INTERNAL)
                .validate("http://[2001:DB8::1]/")
                .orThrow()
                .host

        assertThat(host).isEqualTo(Host.Ipv6(Ipv6Address.parse("2001:db8::1"), null))
        assertThat(host.toString()).isEqualTo("[2001:db8::1]")
    }

    @Test
    fun `idna violation points at the label in the input`() {
        val violation = web.validate("https://good.ex­am．-bad.com/").violations.single()

        assertThat(violation.code).isEqualTo(StandardCode.DOMAIN_LABEL_HYPHEN)
        assertThat(violation.span).isEqualTo(Span(19, 23))
    }

    @Test
    fun `too long input is rejected before parsing`() {
        val result = web.validate("https://example.com/" + "a".repeat(8000))

        assertThat(result.violations.map { it.code }).containsExactly(StandardCode.INPUT_TOO_LONG)
        assertThat(result.violations.single().args).containsEntry("limit", "8000").containsEntry("value", "8020")
    }

    @Test
    fun `length is counted in utf-8 octets`() {
        val validator = UrlValidator(urlPolicy(Preset.WEB) { maxLength(30) })

        assertThat(validator.isValid("https://example.com/" + "a".repeat(10))).isTrue()
        assertThat(codes(validator, "https://example.com/" + "я".repeat(6))).containsExactly("input.too_long")
    }

    @Test
    fun `iri characters are rejected when iri is forbidden`() {
        val validator = UrlValidator(urlPolicy(Preset.WEB) { iri(Allowance.FORBIDDEN) })

        val violation = validator.validate("https://example.com/aé").violations.single()

        assertThat(violation.code).isEqualTo(StandardCode.IRI_NOT_ALLOWED)
        assertThat(violation.span).isEqualTo(Span(21, 22))
    }

    @Test
    fun `user rules run after built-in checks and see the parsed url`() {
        val onlyExample =
            UrlRule { url ->
                val host = url.host
                if (host is Host.Domain && host.ascii.endsWith("example.com")) {
                    emptyList()
                } else {
                    listOf(
                        Violation(
                            Component.HOST,
                            CustomCode("host.not_listed"),
                            "Host is not listed",
                            emptyMap(),
                            url.span(Component.HOST)!!,
                        ),
                    )
                }
            }
        val validator = UrlValidator(urlPolicy(Preset.WEB) { rule(onlyExample) })

        assertThat(validator.isValid("https://api.example.com/")).isTrue()
        assertThat(codes(validator, "ftp://other.org/")).containsExactly("scheme.not_allowed", "host.not_listed")
    }

    @Test
    fun `invalid message joins the messages of all violations`() {
        val result = web.validate("ftp://user@example.com/") as ValidationResult.Invalid

        assertThat(result.message).isEqualTo("Scheme 'ftp' is not allowed; User information is not allowed")
    }

    @Test
    fun `or throw uses the joined messages`() {
        assertThatThrownBy { web.validate("ftp://user@example.com/").orThrow() }
            .isInstanceOf(InvalidUrlException::class.java)
            .hasMessage("Scheme 'ftp' is not allowed; User information is not allowed")
    }

    @Test
    fun `predicate delegates to is valid`() {
        assertThat(listOf("https://example.com/", "nope").filter(web.asPredicate()::test)).containsExactly("https://example.com/")
    }

    @Test
    fun `authority rules follow the scheme`() {
        val validator = UrlValidator(urlPolicy(Preset.WEB) { schemes("http", "mailto", "file", "foo") })

        assertThat(codes(validator, "mailto:a@example.com")).isEmpty()
        assertThat(codes(validator, "mailto://example.com")).containsExactly("authority.forbidden")
        assertThat(codes(validator, "file:///etc/hosts")).isEmpty()
        assertThat(codes(validator, "file:/etc/hosts")).isEmpty()
        assertThat(codes(validator, "foo:bar")).isEmpty()
        assertThat(codes(validator, "foo:///bar")).containsExactly("authority.required")
    }

    @Test
    fun `registered scheme mode uses the iana registry`() {
        val validator =
            UrlValidator(urlPolicy(Preset.RFC3986) { schemes(SchemePolicy.registered(dev.upwake.url.data.SchemeStatus.PERMANENT)) })

        assertThat(validator.isValid("urn:isbn:0451450523")).isTrue()
        assertThat(codes(validator, "made-up:x")).containsExactly("scheme.not_allowed")
    }

    @Test
    fun `port presence and ranges are configurable`() {
        val validator =
            UrlValidator(
                urlPolicy(Preset.WEB) {
                    port(Presence.REQUIRED)
                    ports(
                        dev.upwake.url.host.PortRange
                            .of(8000, 8999),
                    )
                },
            )

        assertThat(codes(validator, "https://example.com:8080/")).isEmpty()
        assertThat(codes(validator, "https://example.com/")).containsExactly("port.required")
        assertThat(codes(validator, "https://example.com:9000/")).containsExactly("port.out_of_range")
        assertThat(codes(UrlValidator(urlPolicy(Preset.WEB) { port(Presence.FORBIDDEN) }), "https://example.com:443/"))
            .containsExactly("port.forbidden")
    }

    @Test
    fun `path presence is configurable`() {
        val required = UrlValidator(urlPolicy(Preset.WEB) { path(Presence.REQUIRED) })
        val forbidden = UrlValidator(urlPolicy(Preset.WEB) { path(Presence.FORBIDDEN) })

        val violation = required.validate("https://example.com").violations.single()

        assertThat(violation.code).isEqualTo(StandardCode.PATH_REQUIRED)
        assertThat(violation.span).isEqualTo(Span(19, 19))
        assertThat(codes(required, "https://example.com/")).isEmpty()
        assertThat(codes(forbidden, "http://example.com:8080")).isEmpty()
        assertThat(codes(forbidden, "http://example.com:8080?q")).isEmpty()
        assertThat(codes(forbidden, "http://example.com:8080/")).containsExactly("path.forbidden")
        assertThat(codes(forbidden, "http://example.com:8080/x")).containsExactly("path.forbidden")
    }

    @Test
    fun `empty segments, query and fragment can be forbidden`() {
        val validator =
            UrlValidator(
                urlPolicy(Preset.WEB) {
                    emptySegments(Allowance.FORBIDDEN)
                    query(Allowance.FORBIDDEN)
                    fragment(Allowance.FORBIDDEN)
                },
            )

        assertThat(
            codes(validator, "https://example.com/a//b?q#f"),
        ).containsExactly("path.empty_segment", "query.forbidden", "fragment.forbidden")
    }

    @Test
    fun `lenient characters pass with the lenient character set`() {
        val validator =
            UrlValidator(
                urlPolicy(Preset.WEB) {
                    queryCharacters(CharacterSet.LENIENT)
                    fragmentCharacters(CharacterSet.LENIENT)
                },
            )

        assertThat(validator.isValid("https://example.com/?a[0]={x}|y^#`z`")).isTrue()
    }
}
