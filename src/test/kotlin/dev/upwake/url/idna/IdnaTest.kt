package dev.upwake.url.idna

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource

class IdnaTest {
    @ParameterizedTest
    @CsvSource(
        "bücher, bcher-kva",
        "пример, e1afmkfd",
        "München, Mnchen-3ya",
        "abc, abc-",
        "ü, tda",
        "ليهمابتكلموشعربي؟, egbpdaj6bu4bxfgehfvwxn",
        "他们为什么不说中文, ihqwcrb4cv8a8dqg056pqjye",
    )
    fun `punycode round-trips rfc 3492 samples`(
        unicode: String,
        punycode: String,
    ) {
        assertThat(Punycode.encode(unicode)).isEqualTo(punycode)
        assertThat(Punycode.decode(punycode)).isEqualTo(unicode)
    }

    @ParameterizedTest
    @ValueSource(strings = ["-", "a-é", "99999999999999999", "a-!"])
    fun `invalid punycode is rejected`(input: String) {
        assertThat(Punycode.decodeOrNull(input)).isNull()
    }

    @Test
    fun `unpaired surrogate cannot be encoded`() {
        assertThatThrownBy { Punycode.encode("a\uD800") }.isInstanceOf(IllegalArgumentException::class.java)
    }

    @ParameterizedTest
    @CsvSource(
        "Bücher.de, xn--bcher-kva.de",
        "ＥＸＡＭＰＬＥ．ｃｏｍ, example.com",
        "faß.de, xn--fa-hia.de",
        "пример.рф, xn--e1afmkfd.xn--p1ai",
        "a­b.com, ab.com",
    )
    fun `to ascii maps and encodes`(
        input: String,
        expected: String,
    ) {
        assertThat(Idna.toAscii(input)).isEqualTo(IdnaResult(expected, emptySet()))
    }

    @Test
    fun `to unicode decodes punycode`() {
        assertThat(Idna.toUnicode("xn--bcher-kva.xn--p1ai").value).isEqualTo("bücher.рф")
    }

    @Test
    fun `underscore is valid without std3 rules`() {
        val options = IdnaOptions.DEFAULT.without(IdnaFlag.USE_STD3_ASCII_RULES)

        assertThat(Idna.toAscii("my_host.example", options).isValid).isTrue()
        assertThat(Idna.toAscii("my_host.example").errors).containsExactly(IdnaError.U1)
    }

    @Test
    fun `hyphen checks can be turned off`() {
        val options = IdnaOptions.DEFAULT.without(IdnaFlag.CHECK_HYPHENS)

        assertThat(Idna.toAscii("r3---sn-apo3qvuoxuxbt-j5pe.example", options).isValid).isTrue()
        assertThat(Idna.toAscii("r3---sn-apo3qvuoxuxbt-j5pe.example").errors).containsExactly(IdnaError.V2)
    }

    @Test
    fun `bidi check can be turned off`() {
        val options = IdnaOptions.DEFAULT.without(IdnaFlag.CHECK_BIDI)

        assertThat(Idna.toAscii("aא.example").errors).contains(IdnaError.B5)
        assertThat(Idna.toAscii("aא.example", options).isValid).isTrue()
    }

    @Test
    fun `joiner check can be turned off`() {
        val options = IdnaOptions.DEFAULT.without(IdnaFlag.CHECK_JOINERS)

        assertThat(Idna.toAscii("a‍b.example").errors).containsExactly(IdnaError.C2)
        assertThat(Idna.toAscii("a‍b.example", options).isValid).isTrue()
    }

    @Test
    fun `length checks can be turned off`() {
        val long = "a".repeat(64) + ".example"

        assertThat(Idna.toAscii(long).errors).containsExactly(IdnaError.A4_2)
        assertThat(Idna.toAscii(long, IdnaOptions.DEFAULT.without(IdnaFlag.VERIFY_DNS_LENGTH)).isValid).isTrue()
    }

    @Test
    fun `invalid punycode can be ignored`() {
        val options = IdnaOptions.DEFAULT.with(IdnaFlag.IGNORE_INVALID_PUNYCODE)

        assertThat(Idna.toAscii("xn--a-!.example").errors).contains(IdnaError.P4)
        assertThat(Idna.toAscii("xn--a-!.example", options).errors).doesNotContain(IdnaError.P4)
    }
}
