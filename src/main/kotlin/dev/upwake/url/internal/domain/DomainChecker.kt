package dev.upwake.url.internal.domain

import dev.upwake.url.Allowance
import dev.upwake.url.Component
import dev.upwake.url.Span
import dev.upwake.url.StandardCode
import dev.upwake.url.Violation
import dev.upwake.url.host.DomainPolicy
import dev.upwake.url.host.Host
import dev.upwake.url.host.HostSyntax
import dev.upwake.url.host.IdnMode
import dev.upwake.url.host.TldPolicy
import dev.upwake.url.idna.IdnaError
import dev.upwake.url.idna.IdnaFlag
import dev.upwake.url.internal.idna.Uts46
import dev.upwake.url.internal.idna.Uts46Label
import dev.upwake.url.internal.parser.Chars

internal class DomainOutcome(
    val domain: Host.Domain?,
    val violations: List<Violation>,
)

/**
 * DNS name checks for [HostSyntax.LDH] and [HostSyntax.LDH_UNDERSCORE], in the order of the technical design:
 * IDN mode, trailing dot, UTS #46 ToASCII, underscore rule, numeric last label, single label, TLD, special-use names.
 * A name under a special-use TLD entry (`local`, `test`, a custom `corp`) skips the TLD check: the entry's decision governs it.
 */
internal class DomainChecker(
    private val policy: DomainPolicy,
) {
    private val options =
        policy.idnaOptions.with(IdnaFlag.VERIFY_DNS_LENGTH).let {
            if (policy.syntax == HostSyntax.LDH) it.with(IdnaFlag.USE_STD3_ASCII_RULES) else it.without(IdnaFlag.USE_STD3_ASCII_RULES)
        }

    /**
     * Checks [name]; [input] and [span] locate the host in the validated input. [name] differs from the input text
     * only when percent-encoding was decoded, and then violations point at the whole host.
     */
    fun check(
        name: String,
        input: String,
        span: Span,
    ): DomainOutcome {
        val located = span.length == name.length && input.regionMatches(span.start, name, 0, name.length)
        val report = Report(name, span, located)
        if (policy.idn == IdnMode.ASCII_ONLY) {
            val index = name.indexOfFirst { it.code >= 0x80 }
            if (index >= 0) {
                report.add(
                    StandardCode.DOMAIN_IDN_FORBIDDEN,
                    "Internationalized domain names are not allowed",
                    mapOf("value" to name),
                    report.char(index),
                )
                return report.outcome(null)
            }
        }
        val trailingDot = name.isNotEmpty() && name.last() in DOTS
        val body = if (trailingDot) name.dropLast(1) else name
        if (body.isEmpty()) {
            report.add(StandardCode.DOMAIN_LABEL_EMPTY, "The domain name is empty", mapOf("value" to name), span)
            return report.outcome(null)
        }
        if (body.count { it in DOTS } + 1 > MAX_LABELS) {
            report.add(
                StandardCode.DOMAIN_TOO_LONG,
                "The domain name has more than $MAX_LABELS labels, so it is longer than 253 characters in ASCII form",
                mapOf("value" to name, "limit" to "253"),
                span,
            )
            return report.outcome(null)
        }
        if (trailingDot && policy.trailingDot == Allowance.FORBIDDEN) {
            report.add(
                StandardCode.DOMAIN_TRAILING_DOT,
                "A trailing dot is not allowed",
                mapOf("value" to name),
                report.char(
                    name.length - 1,
                ),
            )
        }
        val result = Uts46.toAscii(body, options)
        if (result.errors.isNotEmpty()) {
            idnaViolations(result.labels, result.domainErrors, body, report)
            return report.outcome(null)
        }
        val labels = result.labels.map { it.ascii }
        val ascii = labels.joinToString(".")
        if (policy.syntax == HostSyntax.LDH_UNDERSCORE) {
            labels.forEachIndexed { index, label ->
                val bad = label.firstOrNull { !(it in 'a'..'z' || it in '0'..'9' || it == '-' || it == '_') }
                if (bad != null) {
                    report.add(
                        StandardCode.DOMAIN_LABEL_CHAR,
                        "Label '$label' contains character ${Chars.codePoint(bad.code)}, which is not allowed",
                        mapOf("label" to label, "value" to Chars.codePoint(bad.code)),
                        report.label(body, index, labels.size),
                    )
                }
            }
        }
        if (Numeric.isNumericLabel(labels.last())) {
            if (Numeric.isIpv4(labels)) {
                report.add(StandardCode.HOST_NUMERIC_IPV4, "The host '$name' is a numeric IPv4 form", mapOf("value" to name), span)
            } else {
                report.add(
                    StandardCode.DOMAIN_NUMERIC_TLD,
                    "The last label '${labels.last()}' is numeric, so the name is not a domain",
                    mapOf("label" to labels.last()),
                    report.label(body, labels.size - 1, labels.size),
                )
            }
            return report.outcome(null)
        }
        if (labels.size == 1 && policy.singleLabel == Allowance.FORBIDDEN) {
            report.add(StandardCode.DOMAIN_SINGLE_LABEL, "Single-label names are not allowed", mapOf("value" to ascii), span)
        }
        val special = policy.specialUseDecision(ascii)
        if (labels.size > 1 && (special == null || '.' in special.first)) {
            checkTld(labels.last(), report, report.label(body, labels.size - 1, labels.size))
        }
        if (special != null && special.second == Allowance.FORBIDDEN) {
            report.add(
                StandardCode.DOMAIN_SPECIAL_USE,
                "'$ascii' is the special-use domain name '${special.first}'",
                mapOf("entry" to special.first, "value" to ascii),
                span,
            )
        }
        if (report.violations.isNotEmpty()) {
            return report.outcome(null)
        }
        val unicode = if (labels.any { it.startsWith("xn--") }) Uts46.toUnicode(ascii, options).unicode() else ascii
        return report.outcome(Host.Domain(ascii, unicode, trailingDot))
    }

    private fun checkTld(
        tld: String,
        report: Report,
        span: Span,
    ) {
        val unknown =
            when (policy.tlds.mode()) {
                TldPolicy.Mode.REGISTRY ->
                    policy.tlds.tlds
                        ?.toSet()
                        ?.contains(tld) != true
                TldPolicy.Mode.ANY -> !(tld.startsWith("xn--") || tld.all { it in 'a'..'z' })
                TldPolicy.Mode.NONE -> false
            }
        if (unknown) {
            report.add(StandardCode.DOMAIN_TLD_UNKNOWN, "Unknown top-level domain '$tld'", mapOf("label" to tld), span)
        }
    }

    private fun idnaViolations(
        labels: List<Uts46Label>,
        domainErrors: Set<IdnaError>,
        body: String,
        report: Report,
    ) {
        if (IdnaError.A4_1 in domainErrors) {
            report.add(
                StandardCode.DOMAIN_TOO_LONG,
                "The domain name is longer than 253 characters in ASCII form",
                mapOf("value" to report.name, "limit" to "253"),
                report.span,
            )
        }
        var emptyReported = false
        labels.forEachIndexed { index, label ->
            val span = report.label(body, index, labels.size)
            val other = ArrayList<IdnaError>()
            label.errors.forEach { error ->
                when (error) {
                    IdnaError.A4_2 ->
                        if (label.ascii.isEmpty()) {
                            emptyReported = true
                            report.add(
                                StandardCode.DOMAIN_LABEL_EMPTY,
                                "The domain name has an empty label",
                                mapOf("value" to report.name),
                                span,
                            )
                        } else {
                            report.add(
                                StandardCode.DOMAIN_LABEL_TOO_LONG,
                                "Label '${label.unicode}' is longer than 63 characters in ASCII form",
                                mapOf("label" to label.unicode, "limit" to "63"),
                                span,
                            )
                        }
                    IdnaError.V2, IdnaError.V3 ->
                        report.addOnce(
                            StandardCode.DOMAIN_LABEL_HYPHEN,
                            "Label '${label.unicode}' starts or ends with a hyphen, or has hyphens in the third and fourth positions",
                            mapOf("label" to label.unicode),
                            span,
                        )
                    IdnaError.U1, IdnaError.V7 -> {
                        val value = Chars.codePoint(label.offending)
                        report.addOnce(
                            StandardCode.DOMAIN_LABEL_CHAR,
                            "Label '${label.unicode}' contains character $value, which is not allowed",
                            mapOf("label" to label.unicode, "value" to value),
                            span,
                        )
                    }
                    else -> other += error
                }
            }
            if (other.isNotEmpty()) {
                val codes = other.joinToString(",")
                report.add(
                    StandardCode.DOMAIN_IDNA,
                    "Label '${label.unicode}' fails UTS #46 processing: $codes",
                    mapOf("label" to label.unicode, "value" to codes),
                    span,
                )
            }
        }
        if (IdnaError.X4_2 in domainErrors && !emptyReported) {
            report.add(StandardCode.DOMAIN_LABEL_EMPTY, "The domain name has an empty label", mapOf("value" to report.name), report.span)
        }
    }

    private class Report(
        val name: String,
        val span: Span,
        private val located: Boolean,
    ) {
        val violations = ArrayList<Violation>()
        private val reported = HashSet<Pair<StandardCode, Span>>()
        private var labelStarts: List<Int>? = null

        fun add(
            code: StandardCode,
            message: String,
            args: Map<String, String>,
            span: Span,
        ) {
            violations += Violation(Component.HOST, code, message, args, span)
            reported += code to span
        }

        fun addOnce(
            code: StandardCode,
            message: String,
            args: Map<String, String>,
            span: Span,
        ) {
            if (code to span !in reported) {
                add(code, message, args, span)
            }
        }

        fun char(index: Int): Span =
            if (located) Span(span.start + index, span.start + index + Character.charCount(name.codePointAt(index))) else span

        /** The span of label [index] of [count] in the input, found by the four UTS #46 dots, or the whole host. */
        fun label(
            body: String,
            index: Int,
            count: Int,
        ): Span {
            if (!located) {
                return span
            }
            val starts =
                labelStarts ?: buildList {
                    add(0)
                    body.forEachIndexed { i, c -> if (c in DOTS) add(i + 1) }
                }.also { labelStarts = it }
            if (starts.size != count) {
                return span
            }
            val end = if (index + 1 < starts.size) starts[index + 1] - 1 else body.length
            return Span(span.start + starts[index], span.start + end)
        }

        fun outcome(domain: Host.Domain?): DomainOutcome = DomainOutcome(domain, violations)
    }

    private companion object {
        val DOTS = charArrayOf('.', '。', '．', '｡')
        const val MAX_LABELS = 127
    }
}
