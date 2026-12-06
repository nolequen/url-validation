package dev.upwake.url

import dev.upwake.url.internal.check.AuthorityCheck
import dev.upwake.url.internal.check.ComponentCheck
import dev.upwake.url.internal.check.HostCheck
import dev.upwake.url.internal.check.PathCheck
import dev.upwake.url.internal.check.PortCheck
import dev.upwake.url.internal.check.QueryFragmentCheck
import dev.upwake.url.internal.check.SchemeCheck
import dev.upwake.url.internal.check.UserInfoCheck
import dev.upwake.url.internal.check.violation
import dev.upwake.url.internal.parser.Chars
import dev.upwake.url.internal.parser.ParsedUrl
import dev.upwake.url.internal.parser.Parser
import java.util.function.Predicate

/**
 * Validates URLs against a [UrlPolicy]: input limits, RFC 3986/3987 syntax, then every component.
 * A syntax error stops validation with one violation; policy violations are all collected.
 *
 * Immutable and thread-safe; create it once and reuse it.
 */
public class UrlValidator(
    public val policy: UrlPolicy,
) {
    private val hostCheck = HostCheck(policy)
    private val beforeHost: List<ComponentCheck> = listOf(SchemeCheck(policy), AuthorityCheck(policy), UserInfoCheck(policy))
    private val afterHost: List<ComponentCheck> =
        listOf(
            PortCheck(policy),
            PathCheck(policy),
            QueryFragmentCheck(policy, Component.QUERY),
            QueryFragmentCheck(policy, Component.FRAGMENT),
        )

    /** Validates [input]. */
    public fun validate(input: String): ValidationResult<Url> {
        inputViolations(input)?.let { return ValidationResult.Invalid(it) }
        val parsed = Parser.parse(input)
        val error = parsed.error
        if (error != null) {
            return ValidationResult.Invalid(listOf(Violation(error.component, error.code, error.message, error.args, error.span)))
        }
        val url = checkNotNull(parsed.url)
        val violations = ArrayList<Violation>()
        beforeHost.forEach { violations += it.check(url) }
        val host = url.host?.let { hostCheck.check(it, input) }
        host?.let { violations += it.violations }
        afterHost.forEach { violations += it.check(url) }
        val result = toUrl(url, host?.host)
        policy.rules.forEach { violations += it.check(result) }
        return if (violations.isEmpty()) ValidationResult.Valid(result) else ValidationResult.Invalid(violations)
    }

    /** Whether [input] is valid. */
    public fun isValid(input: String): Boolean = validate(input).isValid

    /** This validator as a predicate of [isValid]. */
    public fun asPredicate(): Predicate<String> = Predicate(::isValid)

    private fun inputViolations(input: String): List<Violation>? {
        val limit = policy.maxLength
        if (limit != null && input.length > limit / 3) {
            val octets = utf8Length(input)
            if (octets > limit) {
                return listOf(
                    violation(
                        Component.INPUT,
                        StandardCode.INPUT_TOO_LONG,
                        "The input is longer than $limit octets",
                        Span(0, input.length),
                        mapOf("limit" to limit.toString(), "value" to octets.toString()),
                    ),
                )
            }
        }
        val violations = ArrayList<Violation>()
        val control = input.indexOfFirst { it.code < 0x20 || it.code == 0x7F }
        if (control >= 0) {
            val name = Chars.codePoint(input[control].code)
            violations +=
                violation(
                    Component.INPUT,
                    StandardCode.INPUT_CONTROL_CHAR,
                    "Control character $name is not allowed",
                    Span(control, control + 1),
                    mapOf("value" to name),
                )
        }
        val bidi = input.indexOfFirst(::isBidiControl)
        if (bidi >= 0) {
            val name = Chars.codePoint(input[bidi].code)
            violations +=
                violation(
                    Component.INPUT,
                    StandardCode.INPUT_BIDI_CONTROL,
                    "Bidirectional formatting character $name is not allowed",
                    Span(bidi, bidi + 1),
                    mapOf("value" to name),
                )
        }
        return violations.ifEmpty { null }
    }

    private fun utf8Length(input: String): Int {
        var octets = 0
        var index = 0
        while (index < input.length) {
            val c = input[index]
            octets +=
                when {
                    c.code < 0x80 -> 1
                    c.code < 0x800 -> 2
                    Character.isHighSurrogate(c) && index + 1 < input.length && Character.isLowSurrogate(input[index + 1]) -> {
                        index++
                        4
                    }
                    else -> 3
                }
            index++
        }
        return octets
    }

    private fun isBidiControl(c: Char): Boolean = c == '؜' || c in '‎'..'‏' || c in '‪'..'‮' || c in '⁦'..'⁩'

    private fun toUrl(
        url: ParsedUrl,
        host: dev.upwake.url.host.Host?,
    ): Url {
        val spans = LinkedHashMap<Component, Span>()
        spans[Component.SCHEME] = url.scheme.span
        url.userInfo?.let { spans[Component.USER_INFO] = it.span }
        url.host?.let { spans[Component.HOST] = it.span }
        url.port?.let { spans[Component.PORT] = it.span }
        spans[Component.PATH] = url.path.span
        url.query?.let { spans[Component.QUERY] = it.span }
        url.fragment?.let { spans[Component.FRAGMENT] = it.span }
        return Url(
            url.input,
            url.scheme.text,
            url.userInfo?.text,
            host,
            url.port?.text,
            url.path.text,
            url.query?.text,
            url.fragment?.text,
            spans,
        )
    }

    public companion object {
        private val web: UrlValidator by lazy { UrlValidator(UrlPolicy.of(Preset.WEB)) }

        /** A validator for [preset]. */
        @JvmStatic
        public fun of(preset: Preset): UrlValidator = if (preset == Preset.WEB) web else UrlValidator(UrlPolicy.of(preset))

        /** A validator for [Preset.WEB]; `getDefault()` in Java, where `default` is a keyword. */
        @JvmStatic
        @JvmName("getDefault")
        public fun default(): UrlValidator = web
    }
}
