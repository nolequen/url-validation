package dev.upwake.url.host

import dev.upwake.url.Allowance
import dev.upwake.url.Component
import dev.upwake.url.Preset
import dev.upwake.url.Span
import dev.upwake.url.StandardCode
import dev.upwake.url.data.SpecialUseCategory
import dev.upwake.url.data.Tlds
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class DomainValidatorTest {
    private val web = DomainValidator.of(Preset.WEB)

    @Test
    fun `valid name gives both forms`() {
        val domain = web.validate("Bücher.Example.com.").orThrow()

        assertThat(domain.ascii).isEqualTo("xn--bcher-kva.example.com")
        assertThat(domain.unicode).isEqualTo("bücher.example.com")
        assertThat(domain.trailingDot).isTrue()
        assertThat(domain.labels).containsExactly("xn--bcher-kva", "example", "com")
    }

    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        value = [
            "a.b..com|domain.label_empty|4|4",
            "-a.com|domain.label_hyphen|0|2",
            "ab--c.com|domain.label_hyphen|0|5",
            "a b.com|domain.label_char|0|3",
            "x.123|domain.numeric_tld|2|5",
            "1.2.3.4|host.numeric_ipv4|0|7",
            "0x10.1|host.numeric_ipv4|0|6",
            "example.unknowntld|domain.tld_unknown|8|18",
            "com|domain.single_label|0|3",
            "aא.com|domain.idna|0|2",
            "a‍b.com|domain.idna|0|3",
            "a.invalid|domain.special_use|0|9",
            "home.arpa|domain.special_use|0|9",
            ".|domain.label_empty|0|1",
        ],
    )
    fun `invalid names have a code and a span`(
        name: String,
        code: String,
        start: Int,
        end: Int,
    ) {
        val violation = web.validate(name).violations.first()

        assertThat(violation.component).isEqualTo(Component.HOST)
        assertThat(violation.code).isEqualTo(StandardCode.of(code))
        assertThat(violation.span).isEqualTo(Span(start, end))
    }

    @Test
    fun `too long label and name`() {
        val label = "a".repeat(64)
        val name = (1..60).joinToString(".") { "abcd" } + ".com"

        assertThat(web.validate("$label.com").violations.map { it.code }).containsExactly(StandardCode.DOMAIN_LABEL_TOO_LONG)
        assertThat(web.validate(name).violations.map { it.code }).containsExactly(StandardCode.DOMAIN_TOO_LONG)
    }

    @Test
    fun `names of more than 127 labels are too long without further checks`() {
        val longest = (1..127).joinToString(".") { "a" }

        assertThat(DomainValidator(DomainPolicy.builder(Preset.WEB).tlds(TldPolicy.none()).build()).isValid(longest)).isTrue()
        assertThat(web.validate("$longest.a").violations.map { it.code }).containsExactly(StandardCode.DOMAIN_TOO_LONG)
    }

    @Test
    fun `ascii only mode rejects non-ascii`() {
        val validator = DomainValidator(DomainPolicy.builder(Preset.WEB).idn(IdnMode.ASCII_ONLY).build())

        assertThat(
            validator
                .validate("bücher.de")
                .violations
                .single()
                .code,
        ).isEqualTo(StandardCode.DOMAIN_IDN_FORBIDDEN)
        assertThat(validator.isValid("xn--bcher-kva.de")).isTrue()
    }

    @Test
    fun `trailing dot can be forbidden`() {
        val validator = DomainValidator(DomainPolicy.builder(Preset.WEB).trailingDot(Allowance.FORBIDDEN).build())

        assertThat(
            validator
                .validate("example.com.")
                .violations
                .single()
                .span,
        ).isEqualTo(Span(11, 12))
    }

    @Test
    fun `special-use decisions are overridable by name and category`() {
        val byName = DomainValidator(DomainPolicy.builder(Preset.WEB).specialUse("localhost", Allowance.ALLOWED).build())
        val byCategory =
            DomainValidator(DomainPolicy.builder(Preset.WEB).specialUse(SpecialUseCategory.LOCAL, Allowance.ALLOWED).build())
        val custom = DomainValidator(DomainPolicy.builder(Preset.WEB).specialUse("example.org", Allowance.FORBIDDEN).build())

        assertThat(byName.isValid("app.localhost")).isTrue()
        assertThat(byCategory.isValid("printer.local")).isTrue()
        assertThat(web.validate("app.localhost").violations.map { it.code }).containsExactly(StandardCode.DOMAIN_SPECIAL_USE)
        assertThat(
            custom
                .validate("www.example.org")
                .violations
                .single()
                .args,
        ).containsEntry("entry", "example.org")
    }

    @Test
    fun `documentation domains that resolve publicly pass the web preset`() {
        assertThat(web.isValid("example.com")).isTrue()
        assertThat(web.isValid("www.example")).isFalse()
    }

    @Test
    fun `any syntactic tld accepts letters and a-labels`() {
        val validator = DomainValidator(DomainPolicy.builder(Preset.WEB).tlds(TldPolicy.anySyntactic()).build())

        assertThat(validator.isValid("host.anything")).isTrue()
        assertThat(validator.isValid("host.xn--p1ai")).isTrue()
        assertThat(
            validator
                .validate("host.a-b")
                .violations
                .single()
                .code,
        ).isEqualTo(StandardCode.DOMAIN_TLD_UNKNOWN)
    }

    @Test
    fun `underscore syntax allows underscores only there`() {
        val internal = DomainValidator.of(Preset.INTERNAL)

        assertThat(internal.isValid("_sip._tcp.example.com")).isTrue()
        assertThat(
            internal
                .validate("a!b.com")
                .violations
                .single()
                .code,
        ).isEqualTo(StandardCode.DOMAIN_LABEL_CHAR)
    }

    @Test
    fun `custom tld set replaces iana`() {
        val validator = DomainValidator(DomainPolicy.builder(Preset.WEB).tlds(Tlds.of("corp")).build())

        assertThat(validator.isValid("host.corp")).isTrue()
        assertThat(validator.isValid("example.com")).isFalse()
    }

    @Test
    fun `reg-name syntax has no domain validator`() {
        assertThatThrownBy { DomainValidator.of(Preset.RFC3986) }.isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    fun `reg-name syntax with a tld set is rejected`() {
        assertThatThrownBy { DomainPolicy.builder(Preset.WEB).syntax(HostSyntax.REG_NAME).build() }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("REG_NAME")
    }
}
