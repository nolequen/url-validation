package dev.upwake.url.internal.parser

import dev.upwake.url.Component
import dev.upwake.url.Span
import dev.upwake.url.StandardCode
import dev.upwake.url.internal.ip.IpText
import java.util.Locale

/**
 * Recursive-descent parser of absolute URIs (RFC 3986, appendix A) with the IRI extensions of RFC 3987.
 * IRI characters are always accepted and recorded; whether they are allowed is up to the policy.
 * Runs in linear time: the only look-ahead is the bounded search for the ends of the scheme and the authority.
 */
internal class Parser private constructor(
    private val input: String,
) {
    private var error: SyntaxError? = null

    private class Scan(
        val firstNonAscii: Int,
        val firstLenient: Int,
        val hasPercent: Boolean,
    )

    private enum class Grammar(
        val component: Component,
        val code: StandardCode,
        val noun: String,
    ) {
        USER_INFO(Component.USER_INFO, StandardCode.SYNTAX_AUTHORITY_CHAR, "user information"),
        HOST(Component.HOST, StandardCode.SYNTAX_AUTHORITY_CHAR, "host"),
        PATH(Component.PATH, StandardCode.SYNTAX_PATH_CHAR, "path"),
        QUERY(Component.QUERY, StandardCode.SYNTAX_QUERY_CHAR, "query"),
        FRAGMENT(Component.FRAGMENT, StandardCode.SYNTAX_FRAGMENT_CHAR, "fragment"),
        ;

        fun ascii(c: Int): Boolean =
            when (this) {
                USER_INFO -> Chars.unreserved(c) || Chars.subDelim(c) || c == ':'.code
                HOST -> Chars.unreserved(c) || Chars.subDelim(c)
                PATH -> Chars.pchar(c) || c == '/'.code
                QUERY, FRAGMENT -> Chars.pchar(c) || c == '/'.code || c == '?'.code
            }

        fun nonAscii(c: Int): Boolean = Chars.ucschar(c) || this == QUERY && Chars.iprivate(c)

        fun lenientAllowed(): Boolean = this == QUERY || this == FRAGMENT
    }

    private fun parse(): ParseResult {
        val n = input.length
        var colon = 0
        while (colon < n && input[colon] != ':' && input[colon] != '/' && input[colon] != '?' && input[colon] != '#') {
            colon++
        }
        if (colon == 0 || colon == n || input[colon] != ':') {
            return ParseResult.failure(
                SyntaxError(
                    Component.SCHEME,
                    StandardCode.SYNTAX_SCHEME_MISSING,
                    "The input is not an absolute URL: it has no scheme",
                    emptyMap(),
                    Span(0, n),
                ),
            )
        }
        var index = 0
        while (index < colon) {
            val c = input.codePointAt(index)
            if (!Chars.schemeChar(c) || index == 0 && !Chars.alpha(c)) {
                return ParseResult.failure(charError(Component.SCHEME, StandardCode.SYNTAX_SCHEME_CHAR, "scheme", index))
            }
            index++
        }
        val scheme = ParsedPart(input.substring(0, colon).lowercase(Locale.ROOT), Span(0, colon), -1)
        var position = colon + 1
        var userInfo: ParsedPart? = null
        var host: ParsedHost? = null
        var port: ParsedPart? = null
        if (input.startsWith("//", position)) {
            val start = position + 2
            var end = start
            while (end < n && input[end] != '/' && input[end] != '?' && input[end] != '#') {
                end++
            }
            var hostStart = start
            val at = input.indexOf('@', start)
            if (at in start until end) {
                val scan = scan(start, at, Grammar.USER_INFO) ?: return failed()
                userInfo = ParsedPart(input.substring(start, at), Span(start, at), scan.firstNonAscii)
                hostStart = at + 1
            }
            val portStart: Int
            if (hostStart < end && input[hostStart] == '[') {
                val close = input.indexOf(']', hostStart)
                if (close !in hostStart until end) {
                    return ParseResult.failure(
                        SyntaxError(
                            Component.HOST,
                            StandardCode.SYNTAX_IPV6,
                            "The IP literal has no closing bracket",
                            mapOf("value" to input.substring(hostStart, end)),
                            Span(hostStart, end),
                        ),
                    )
                }
                host = ipLiteral(hostStart, close + 1) ?: return failed()
                portStart = close + 1
                if (portStart < end && input[portStart] != ':') {
                    return ParseResult.failure(charError(Component.HOST, StandardCode.SYNTAX_AUTHORITY_CHAR, "host", portStart))
                }
            } else {
                var hostEnd = hostStart
                while (hostEnd < end && input[hostEnd] != ':') {
                    hostEnd++
                }
                host = regNameOrIpv4(hostStart, hostEnd) ?: return failed()
                portStart = hostEnd
            }
            if (portStart < end) {
                for (digit in portStart + 1 until end) {
                    if (!Chars.digit(input[digit].code)) {
                        return ParseResult.failure(charError(Component.PORT, StandardCode.SYNTAX_PORT_CHAR, "port", digit))
                    }
                }
                port = ParsedPart(input.substring(portStart + 1, end), Span(portStart + 1, end), -1)
            }
            position = end
        }
        var pathEnd = position
        while (pathEnd < n && input[pathEnd] != '?' && input[pathEnd] != '#') {
            pathEnd++
        }
        val pathScan = scan(position, pathEnd, Grammar.PATH) ?: return failed()
        val path = ParsedPart(input.substring(position, pathEnd), Span(position, pathEnd), pathScan.firstNonAscii)
        position = pathEnd
        var query: ParsedPart? = null
        if (position < n && input[position] == '?') {
            var queryEnd = position + 1
            while (queryEnd < n && input[queryEnd] != '#') {
                queryEnd++
            }
            val scan = scan(position + 1, queryEnd, Grammar.QUERY) ?: return failed()
            query = ParsedPart(input.substring(position + 1, queryEnd), Span(position + 1, queryEnd), scan.firstNonAscii, scan.firstLenient)
            position = queryEnd
        }
        var fragment: ParsedPart? = null
        if (position < n) {
            val scan = scan(position + 1, n, Grammar.FRAGMENT) ?: return failed()
            fragment = ParsedPart(input.substring(position + 1, n), Span(position + 1, n), scan.firstNonAscii, scan.firstLenient)
        }
        return ParseResult.success(ParsedUrl(input, scheme, userInfo, host, port, path, query, fragment))
    }

    private fun failed(): ParseResult = ParseResult.failure(checkNotNull(error))

    private fun scan(
        start: Int,
        end: Int,
        grammar: Grammar,
    ): Scan? {
        var firstNonAscii = -1
        var firstLenient = -1
        var hasPercent = false
        var index = start
        while (index < end) {
            val c = input.codePointAt(index)
            when {
                c == '%'.code -> {
                    if (!percentEncoded(index, end, grammar.component)) {
                        return null
                    }
                    hasPercent = true
                    index += 3
                    continue
                }
                c < 0x80 && grammar.ascii(c) -> Unit
                c < 0x80 && grammar.lenientAllowed() && Chars.lenient(c) -> {
                    if (firstLenient < 0) {
                        firstLenient = index
                    }
                }
                c >= 0x80 && grammar.nonAscii(c) -> {
                    if (firstNonAscii < 0) {
                        firstNonAscii = index
                    }
                }
                else -> {
                    error = charError(grammar.component, grammar.code, grammar.noun, index)
                    return null
                }
            }
            index += Character.charCount(c)
        }
        return Scan(firstNonAscii, firstLenient, hasPercent)
    }

    private fun percentEncoded(
        index: Int,
        end: Int,
        component: Component,
    ): Boolean {
        if (index + 2 < end && Chars.hex(input[index + 1].code) && Chars.hex(input[index + 2].code)) {
            return true
        }
        val spanEnd = minOf(index + 3, end)
        error =
            SyntaxError(
                component,
                StandardCode.SYNTAX_PCT_ENCODING,
                "A percent sign must be followed by two hexadecimal digits",
                mapOf("value" to input.substring(index, spanEnd)),
                Span(index, spanEnd),
            )
        return false
    }

    private fun regNameOrIpv4(
        start: Int,
        end: Int,
    ): ParsedHost? {
        val scan = scan(start, end, Grammar.HOST) ?: return null
        val text = input.substring(start, end)
        val ipv4 = if (scan.hasPercent || scan.firstNonAscii >= 0) IpText.INVALID else IpText.ipv4(input, start, end)
        val kind = if (ipv4 == IpText.INVALID) HostKind.REG_NAME else HostKind.IPV4
        return ParsedHost(text, Span(start, end), kind, scan.hasPercent, scan.firstNonAscii, ipv4 = ipv4)
    }

    private fun ipLiteral(
        start: Int,
        end: Int,
    ): ParsedHost? {
        val contentStart = start + 1
        val contentEnd = end - 1
        val span = Span(start, end)
        val text = input.substring(start, end)
        if (contentStart < contentEnd && (input[contentStart] == 'v' || input[contentStart] == 'V')) {
            return ipFuture(contentStart, contentEnd, span, text)
        }
        val percent = input.indexOf('%', contentStart).takeIf { it in contentStart until contentEnd } ?: contentEnd
        val ipv6 = IpText.ipv6(input, contentStart, percent)
        if (ipv6 == null) {
            error = SyntaxError(Component.HOST, StandardCode.SYNTAX_IPV6, "Malformed IPv6 address", mapOf("value" to text), span)
            return null
        }
        if (percent == contentEnd) {
            return ParsedHost(text, span, HostKind.IPV6, false, -1, ipv6 = ipv6)
        }
        val zone = zoneId(percent, contentEnd) ?: return null
        return ParsedHost(text, span, HostKind.IPV6, true, -1, ipv6 = ipv6, zoneId = zone)
    }

    private fun zoneId(
        percent: Int,
        end: Int,
    ): String? {
        val zoneStart = percent + 3
        val valid =
            input.startsWith("%25", percent) &&
                zoneStart < end &&
                (zoneStart until end).all { input[it].code < 0x80 && (Chars.unreserved(input[it].code) || input[it] == '%') }
        val decoded = if (valid && validPercents(zoneStart, end)) PercentDecoder.decode(input, zoneStart, end) else null
        if (decoded == null) {
            error =
                SyntaxError(
                    Component.HOST,
                    StandardCode.SYNTAX_ZONE_ID,
                    "Malformed zone identifier: expected %25 followed by unreserved or percent-encoded UTF-8 characters (RFC 6874)",
                    mapOf("value" to input.substring(percent, end)),
                    Span(percent, end),
                )
        }
        return decoded
    }

    private fun validPercents(
        start: Int,
        end: Int,
    ): Boolean {
        var index = start
        while (index < end) {
            if (input[index] == '%') {
                if (index + 2 >= end || !Chars.hex(input[index + 1].code) || !Chars.hex(input[index + 2].code)) {
                    return false
                }
                index += 3
            } else {
                index++
            }
        }
        return true
    }

    private fun ipFuture(
        start: Int,
        end: Int,
        span: Span,
        text: String,
    ): ParsedHost? {
        var index = start + 1
        while (index < end && Chars.hex(input[index].code)) {
            index++
        }
        val dot = index
        val valid =
            dot > start + 1 &&
                dot < end - 1 &&
                input[dot] == '.' &&
                (dot + 1 until end).all {
                    val c = input[it].code
                    Chars.unreserved(c) || Chars.subDelim(c) || c == ':'.code
                }
        if (!valid) {
            error = SyntaxError(Component.HOST, StandardCode.SYNTAX_IPVFUTURE, "Malformed IPvFuture address", mapOf("value" to text), span)
            return null
        }
        return ParsedHost(
            text,
            span,
            HostKind.IP_FUTURE,
            false,
            -1,
            ipFutureVersion = input.substring(start + 1, dot).lowercase(Locale.ROOT),
            ipFutureAddress = input.substring(dot + 1, end),
        )
    }

    private fun charError(
        component: Component,
        code: StandardCode,
        noun: String,
        index: Int,
    ): SyntaxError {
        val c = input.codePointAt(index)
        val name = Chars.codePoint(c)
        return SyntaxError(
            component,
            code,
            "Character $name is not allowed in the $noun",
            mapOf("value" to name),
            Span(index, index + Character.charCount(c)),
        )
    }

    companion object {
        fun parse(input: String): ParseResult = Parser(input).parse()
    }
}
