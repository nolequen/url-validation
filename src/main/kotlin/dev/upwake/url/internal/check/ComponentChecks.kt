package dev.upwake.url.internal.check

import dev.upwake.url.Allowance
import dev.upwake.url.AuthorityRule
import dev.upwake.url.CharacterSet
import dev.upwake.url.Component
import dev.upwake.url.Presence
import dev.upwake.url.Span
import dev.upwake.url.StandardCode
import dev.upwake.url.UrlPolicy
import dev.upwake.url.UserInfoPolicy
import dev.upwake.url.Violation
import dev.upwake.url.internal.parser.Chars
import dev.upwake.url.internal.parser.ParsedPart
import dev.upwake.url.internal.parser.ParsedUrl

internal fun interface ComponentCheck {
    fun check(url: ParsedUrl): List<Violation>
}

internal fun violation(
    component: Component,
    code: StandardCode,
    message: String,
    span: Span,
    args: Map<String, String> = emptyMap(),
): Violation = Violation(component, code, message, args, span)

internal fun iriViolation(
    component: Component,
    input: String,
    index: Int,
): Violation {
    val c = input.codePointAt(index)
    val name = Chars.codePoint(c)
    return violation(
        component,
        StandardCode.IRI_NOT_ALLOWED,
        "Non-ASCII character $name is not allowed",
        Span(index, index + Character.charCount(c)),
        mapOf("value" to name),
    )
}

internal class SchemeCheck(
    private val policy: UrlPolicy,
) : ComponentCheck {
    override fun check(url: ParsedUrl): List<Violation> {
        val scheme = url.scheme
        if (policy.schemes.allows(scheme.text)) {
            return emptyList()
        }
        return listOf(
            violation(
                Component.SCHEME,
                StandardCode.SCHEME_NOT_ALLOWED,
                "Scheme '${scheme.text}' is not allowed",
                scheme.span,
                mapOf(
                    "value" to scheme.text,
                ),
            ),
        )
    }
}

internal class AuthorityCheck(
    private val policy: UrlPolicy,
) : ComponentCheck {
    override fun check(url: ParsedUrl): List<Violation> {
        val scheme = url.scheme.text
        val host = url.host
        val args = mapOf("value" to scheme)
        return when (policy.authorityRule(scheme)) {
            AuthorityRule.REQUIRED ->
                if (host == null || host.text.isEmpty()) {
                    val span = host?.span ?: Span(url.scheme.span.end, url.scheme.span.end + 1)
                    listOf(violation(Component.HOST, StandardCode.AUTHORITY_REQUIRED, "Scheme '$scheme' requires a host", span, args))
                } else {
                    emptyList()
                }
            AuthorityRule.OPTIONAL ->
                if (host != null && host.text.isEmpty()) {
                    listOf(
                        violation(
                            Component.HOST,
                            StandardCode.AUTHORITY_REQUIRED,
                            "Scheme '$scheme' requires a non-empty host",
                            host.span,
                            args,
                        ),
                    )
                } else {
                    emptyList()
                }
            AuthorityRule.EMPTY_HOST_ALLOWED -> emptyList()
            AuthorityRule.FORBIDDEN ->
                if (host != null) {
                    listOf(
                        violation(
                            Component.HOST,
                            StandardCode.AUTHORITY_FORBIDDEN,
                            "Scheme '$scheme' does not allow an authority",
                            host.span,
                            args,
                        ),
                    )
                } else {
                    emptyList()
                }
        }
    }
}

internal class UserInfoCheck(
    private val policy: UrlPolicy,
) : ComponentCheck {
    override fun check(url: ParsedUrl): List<Violation> {
        val userInfo = url.userInfo ?: return emptyList()
        val violations = ArrayList<Violation>()
        when (policy.userInfo) {
            UserInfoPolicy.FORBIDDEN ->
                violations +=
                    violation(Component.USER_INFO, StandardCode.USERINFO_FORBIDDEN, "User information is not allowed", userInfo.span)
            UserInfoPolicy.USER_ONLY ->
                if (':' in userInfo.text) {
                    violations +=
                        violation(
                            Component.USER_INFO,
                            StandardCode.USERINFO_PASSWORD_FORBIDDEN,
                            "A password in the URL is not allowed",
                            userInfo.span,
                        )
                }
            UserInfoPolicy.ALLOWED -> Unit
        }
        if (policy.iri == Allowance.FORBIDDEN && userInfo.firstNonAscii >= 0) {
            violations += iriViolation(Component.USER_INFO, url.input, userInfo.firstNonAscii)
        }
        return violations
    }
}

internal class PortCheck(
    private val policy: UrlPolicy,
) : ComponentCheck {
    override fun check(url: ParsedUrl): List<Violation> {
        val port = url.port
        if (port == null) {
            if (policy.port == Presence.REQUIRED) {
                val span = url.host?.span ?: url.scheme.span
                return listOf(violation(Component.PORT, StandardCode.PORT_REQUIRED, "A port is required", Span(span.end, span.end)))
            }
            return emptyList()
        }
        if (port.text.isEmpty()) {
            if (policy.port == Presence.REQUIRED) {
                return listOf(violation(Component.PORT, StandardCode.PORT_REQUIRED, "A port is required", port.span))
            }
            if (policy.emptyPort == Allowance.FORBIDDEN) {
                return listOf(violation(Component.PORT, StandardCode.PORT_EMPTY, "An empty port is not allowed", port.span))
            }
            return emptyList()
        }
        val args = mapOf("value" to port.text)
        if (policy.port == Presence.FORBIDDEN) {
            return listOf(violation(Component.PORT, StandardCode.PORT_FORBIDDEN, "A port is not allowed", port.span, args))
        }
        val ranges = policy.portRanges
        val number = port.text.toIntOrNull()
        if (ranges.isNotEmpty() && (number == null || ranges.none { number in it })) {
            return listOf(
                violation(Component.PORT, StandardCode.PORT_OUT_OF_RANGE, "Port ${port.text} is outside $ranges", port.span, args),
            )
        }
        return emptyList()
    }
}

internal class PathCheck(
    private val policy: UrlPolicy,
) : ComponentCheck {
    override fun check(url: ParsedUrl): List<Violation> {
        val path = url.path
        if (policy.path == Presence.REQUIRED && path.text.isEmpty()) {
            return listOf(violation(Component.PATH, StandardCode.PATH_REQUIRED, "A path is required", path.span))
        }
        val args = mapOf("value" to path.text)
        if (policy.path == Presence.FORBIDDEN && path.text.isNotEmpty()) {
            return listOf(violation(Component.PATH, StandardCode.PATH_FORBIDDEN, "A path is not allowed", path.span, args))
        }
        val violations = ArrayList<Violation>()
        if (policy.pathAboveRoot == Allowance.FORBIDDEN && climbsAboveRoot(path.text)) {
            violations +=
                violation(Component.PATH, StandardCode.PATH_ABOVE_ROOT, "The path climbs above the root with '..'", path.span, args)
        }
        if (policy.emptySegments == Allowance.FORBIDDEN && "//" in path.text) {
            violations += violation(Component.PATH, StandardCode.PATH_EMPTY_SEGMENT, "The path has an empty segment", path.span, args)
        }
        if (policy.iri == Allowance.FORBIDDEN && path.firstNonAscii >= 0) {
            violations += iriViolation(Component.PATH, url.input, path.firstNonAscii)
        }
        return violations
    }

    /** Counts depth over the segments; `%2e` is a dot (RFC 3986, section 6.2.2.2). */
    private fun climbsAboveRoot(path: String): Boolean {
        val segments = path.split('/')
        var depth = 0
        segments.forEachIndexed { index, raw ->
            if (index == 0 && raw.isEmpty()) {
                return@forEachIndexed
            }
            when (raw.replace("%2e", ".", ignoreCase = true)) {
                "." -> Unit
                ".." -> if (depth == 0) return true else depth--
                else -> if (index < segments.size - 1 || raw.isNotEmpty()) depth++
            }
        }
        return false
    }
}

internal class QueryFragmentCheck(
    private val policy: UrlPolicy,
    private val component: Component,
) : ComponentCheck {
    override fun check(url: ParsedUrl): List<Violation> {
        val part: ParsedPart
        val allowance: Allowance
        val characters: CharacterSet
        val forbiddenCode: StandardCode
        val lenientCode: StandardCode
        if (component == Component.QUERY) {
            part = url.query ?: return emptyList()
            allowance = policy.query
            characters = policy.queryCharacters
            forbiddenCode = StandardCode.QUERY_FORBIDDEN
            lenientCode = StandardCode.QUERY_CHAR_LENIENT_ONLY
        } else {
            part = url.fragment ?: return emptyList()
            allowance = policy.fragment
            characters = policy.fragmentCharacters
            forbiddenCode = StandardCode.FRAGMENT_FORBIDDEN
            lenientCode = StandardCode.FRAGMENT_CHAR_LENIENT_ONLY
        }
        val noun = component.name.lowercase()
        if (allowance == Allowance.FORBIDDEN) {
            return listOf(violation(component, forbiddenCode, "A $noun is not allowed", part.span))
        }
        val violations = ArrayList<Violation>()
        if (characters == CharacterSet.STRICT && part.firstLenient >= 0) {
            val index = part.firstLenient
            val name = Chars.codePoint(url.input[index].code)
            violations +=
                violation(
                    component,
                    lenientCode,
                    "Character $name must be percent-encoded in the $noun",
                    Span(index, index + 1),
                    mapOf(
                        "value" to name,
                    ),
                )
        }
        if (policy.iri == Allowance.FORBIDDEN && part.firstNonAscii >= 0) {
            violations += iriViolation(component, url.input, part.firstNonAscii)
        }
        return violations
    }
}
