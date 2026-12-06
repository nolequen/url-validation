package dev.upwake.url.internal.parser

import dev.upwake.url.Component
import dev.upwake.url.Span
import dev.upwake.url.StandardCode

internal enum class HostKind { REG_NAME, IPV4, IPV6, IP_FUTURE }

internal class ParsedHost(
    val text: String,
    val span: Span,
    val kind: HostKind,
    val hasPercent: Boolean,
    val firstNonAscii: Int,
    val ipv4: Long = -1,
    val ipv6: LongArray? = null,
    val zoneId: String? = null,
    val ipFutureVersion: String? = null,
    val ipFutureAddress: String? = null,
)

internal class ParsedPart(
    val text: String,
    val span: Span,
    val firstNonAscii: Int,
    val firstLenient: Int = -1,
)

internal class ParsedUrl(
    val input: String,
    val scheme: ParsedPart,
    val userInfo: ParsedPart?,
    val host: ParsedHost?,
    val port: ParsedPart?,
    val path: ParsedPart,
    val query: ParsedPart?,
    val fragment: ParsedPart?,
) {
    val hasAuthority: Boolean get() = host != null
}

internal class SyntaxError(
    val component: Component,
    val code: StandardCode,
    val message: String,
    val args: Map<String, String>,
    val span: Span,
)

internal class ParseResult private constructor(
    val url: ParsedUrl?,
    val error: SyntaxError?,
) {
    companion object {
        fun success(url: ParsedUrl): ParseResult = ParseResult(url, null)

        fun failure(error: SyntaxError): ParseResult = ParseResult(null, error)
    }
}
