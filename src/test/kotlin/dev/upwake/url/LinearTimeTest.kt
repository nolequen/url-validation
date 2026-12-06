package dev.upwake.url

import dev.upwake.url.idna.Punycode
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Assertions.assertTimeoutPreemptively
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.time.Duration

class LinearTimeTest {
    private val unlimited =
        listOf(
            UrlValidator(urlPolicy(Preset.RFC3986) { }),
            UrlValidator(urlPolicy(Preset.WEB) { unlimitedLength() }),
        )

    @ParameterizedTest
    @ValueSource(
        strings = [
            "http://%41", "http://h/%", "http://:", "http://[", "http://@", "http://h/a/../", "http://-a.", "http://a.",
            "http://h/?[", "http://h/#%2e", "http://[::1]:", "a:/", "http://\uFF0E", "http://\u00E9", "http://\u0301\u0316",
            "http://\u0316\u0301",
        ],
    )
    fun `megabyte inputs of repeated patterns are validated in linear time`(pattern: String) {
        val prefix = pattern.substringBefore("//") + "//"
        val unit = pattern.removePrefix(prefix).ifEmpty { pattern }
        val input = prefix + unit.repeat(1_000_000 / unit.length)

        assertTimeoutPreemptively(Duration.ofSeconds(20)) {
            unlimited.forEach { assertThat(it.validate(input)).isNotNull() }
        }
    }

    @Test
    fun `megabyte punycode label is validated in linear time`() {
        val input = "http://xn--" + Punycode.encode("é".repeat(300_000)) + ".com/"

        assertTimeoutPreemptively(Duration.ofSeconds(20)) {
            unlimited.forEach { assertThat(it.validate(input)).isNotNull() }
        }
    }
}
