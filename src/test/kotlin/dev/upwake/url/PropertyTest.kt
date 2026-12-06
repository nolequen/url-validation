package dev.upwake.url

import dev.upwake.url.host.Host
import dev.upwake.url.host.Ipv6Address
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.util.Locale
import kotlin.random.Random

class PropertyTest {
    private val iterations = 3000

    @ParameterizedTest
    @ValueSource(longs = [1, 2, 3])
    fun `arbitrary strings never throw and every span is inside the input`(seed: Long) {
        val generators = Generators(Random(seed))
        val validators =
            listOf(Preset.RFC3986, Preset.WEB, Preset.INTERNAL).map(UrlValidator::of) +
                UrlValidator(urlPolicy(Preset.WEB) { iri(Allowance.FORBIDDEN) })
        val failures = ArrayList<String>()
        val web = validators[1]
        var reachedHostChecks = 0
        repeat(iterations) {
            val input = generators.arbitrary()
            validators.forEach { validator ->
                val outcome = runCatching { validator.validate(input) }
                if (validator === web && outcome.getOrNull()?.let(::reachesHostChecks) == true) reachedHostChecks++
                val spans =
                    outcome
                        .getOrNull()
                        ?.violations
                        .orEmpty()
                        .map { it.span }
                val url = outcome.getOrNull()?.valueOrNull()
                val urlSpans = Component.entries.mapNotNull { url?.span(it) }
                if (outcome.isFailure || (spans + urlSpans).any { it.end > input.length }) {
                    failures += "seed $seed, ${validator.policy.domain.syntax}: ${escape(input)} -> ${outcome.exceptionOrNull() ?: spans}"
                } else if (url != null && !consistent(validator, url)) {
                    failures += "seed $seed, ${validator.policy.domain.syntax}: ${escape(input)} does not reassemble"
                }
            }
        }

        assertThat(failures).describedAs("%d failures, first: %s", failures.size, failures.take(5)).isEmpty()
        assertThat(reachedHostChecks).describedAs("inputs that reach the host checks").isGreaterThanOrEqualTo(iterations / 10)
    }

    @ParameterizedTest
    @ValueSource(longs = [1, 2, 3])
    fun `uris from the rfc 3986 grammar are valid and reassemble into the input`(seed: Long) {
        val generators = Generators(Random(seed))
        val validator = UrlValidator.of(Preset.RFC3986)
        val failures = ArrayList<String>()
        repeat(iterations) {
            val input = generators.uri()
            val result = validator.validate(input)
            val url = result.valueOrNull()
            if (url == null) {
                failures += "seed $seed: $input -> ${result.violations}"
            } else if (!consistent(validator, url)) {
                failures += "seed $seed: $input -> ${reassemble(url)}"
            }
        }

        assertThat(failures).describedAs("%d failures, first: %s", failures.size, failures.take(5)).isEmpty()
    }

    @ParameterizedTest
    @ValueSource(longs = [1, 2, 3])
    fun `ipv6 text forms parse back to the same value`(seed: Long) {
        val generators = Generators(Random(seed))
        val validator = UrlValidator.of(Preset.INTERNAL)
        val failures = ArrayList<String>()
        repeat(iterations) {
            val bits = generators.ipv6Bits()
            val expected = Ipv6Address.of(bits[0], bits[1])
            (generators.ipv6Forms(bits) + expected.toString()).forEach { form ->
                val host = validator.validate("http://[$form]/").valueOrNull()?.host
                if (Ipv6Address.parseOrNull(form) != expected || (host as? Host.Ipv6)?.address != expected) {
                    failures += "seed $seed: $form != $expected"
                }
            }
        }

        assertThat(failures).describedAs("%d failures, first: %s", failures.size, failures.take(5)).isEmpty()
    }

    private fun consistent(
        validator: UrlValidator,
        url: Url,
    ): Boolean {
        val scheme = url.span(Component.SCHEME) ?: return false
        if (url.input.substring(0, scheme.end).lowercase(Locale.ROOT) != url.scheme) return false
        val host = url.span(Component.HOST)
        if (host != null) {
            val text = url.input.substring(host.start, host.end)
            if (validator.validate("${url.scheme}://$text/").valueOrNull()?.host != url.host) return false
        } else if (url.host != null) {
            return false
        }
        return reassemble(url) == url.input
    }

    private fun reassemble(url: Url): String =
        buildString {
            append(url.input, 0, url.span(Component.SCHEME)!!.end).append(':')
            val host = url.span(Component.HOST)
            if (host != null) {
                append("//")
                url.userInfo?.let { append(it).append('@') }
                append(url.input, host.start, host.end)
                url.port?.let { append(':').append(it) }
            }
            append(url.path)
            url.query?.let { append('?').append(it) }
            url.fragment?.let { append('#').append(it) }
        }

    private fun reachesHostChecks(result: ValidationResult<Url>): Boolean =
        result.valueOrNull()?.host is Host.Domain ||
            result.violations.any { it.code.id.startsWith("domain.") || it.code.id.startsWith("host.") }

    private fun escape(input: String): String =
        input
            .map { if (it.code in 0x20..0x7E) it.toString() else "\\u%04X".format(it.code) }
            .joinToString("")
}
