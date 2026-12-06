package dev.upwake.url.internal.check

import dev.upwake.url.Allowance
import dev.upwake.url.Component
import dev.upwake.url.HostType
import dev.upwake.url.StandardCode
import dev.upwake.url.UrlPolicy
import dev.upwake.url.Violation
import dev.upwake.url.data.IpRegistry
import dev.upwake.url.host.Host
import dev.upwake.url.host.HostSyntax
import dev.upwake.url.host.Ipv4Address
import dev.upwake.url.host.Ipv6Address
import dev.upwake.url.internal.domain.DomainChecker
import dev.upwake.url.internal.domain.Numeric
import dev.upwake.url.internal.parser.HostKind
import dev.upwake.url.internal.parser.ParsedHost
import dev.upwake.url.internal.parser.PercentDecoder

internal class HostOutcome(
    val host: Host?,
    val violations: List<Violation>,
)

/**
 * Checks the host by its type and resolves it into a [Host]. A name whose checks fail becomes a [Host.RegName], so
 * user rules still see it.
 */
internal class HostCheck(
    private val policy: UrlPolicy,
) {
    private val registry = IpRegistry.embedded()
    private val domains = if (policy.domain.syntax == HostSyntax.REG_NAME) null else DomainChecker(policy.domain)

    fun check(
        host: ParsedHost,
        input: String,
    ): HostOutcome {
        if (host.text.isEmpty()) {
            return HostOutcome(Host.RegName(""), emptyList())
        }
        val type =
            when (host.kind) {
                HostKind.REG_NAME -> HostType.DOMAIN
                HostKind.IPV4 -> HostType.IPV4
                HostKind.IPV6 -> HostType.IPV6
                HostKind.IP_FUTURE -> HostType.IP_FUTURE
            }
        if (type !in policy.hostTypes) {
            val violation =
                violation(
                    Component.HOST,
                    StandardCode.HOST_TYPE_NOT_ALLOWED,
                    "Host type $type is not allowed",
                    host.span,
                    mapOf("value" to type.name),
                )
            return HostOutcome(fallback(host), listOf(violation))
        }
        return when (host.kind) {
            HostKind.IPV4 -> ipv4(host)
            HostKind.IPV6 -> ipv6(host)
            HostKind.IP_FUTURE -> HostOutcome(Host.IpFuture(host.ipFutureVersion.orEmpty(), host.ipFutureAddress.orEmpty()), emptyList())
            HostKind.REG_NAME -> name(host, input)
        }
    }

    private fun ipv4(host: ParsedHost): HostOutcome {
        val address = Ipv4Address.of(host.ipv4.toInt())
        val rejection = policy.ip.rejection(address, registry)
        return HostOutcome(Host.Ipv4(address), listOfNotNull(rejection?.let { ipViolation(host, address.toString(), it) }))
    }

    private fun ipv6(host: ParsedHost): HostOutcome {
        val bits = checkNotNull(host.ipv6)
        val address = Ipv6Address.of(bits[0], bits[1])
        val violations = ArrayList<Violation>()
        if (host.zoneId != null && policy.zoneId == Allowance.FORBIDDEN) {
            violations +=
                violation(
                    Component.HOST,
                    StandardCode.HOST_ZONE_ID_FORBIDDEN,
                    "IPv6 zone identifiers are not allowed",
                    host.span,
                    mapOf("value" to host.zoneId),
                )
        }
        policy.ip.rejection(address, registry)?.let { violations += ipViolation(host, address.toString(), it) }
        return HostOutcome(Host.Ipv6(address, host.zoneId), violations)
    }

    private fun ipViolation(
        host: ParsedHost,
        address: String,
        entry: String,
    ): Violation =
        violation(
            Component.HOST,
            StandardCode.IP_CATEGORY_NOT_ALLOWED,
            "IP address $address is not allowed ($entry)",
            host.span,
            mapOf("value" to address, "entry" to entry),
        )

    private fun name(
        host: ParsedHost,
        input: String,
    ): HostOutcome {
        val violations = ArrayList<Violation>()
        if (host.hasPercent && policy.hostPercentEncoding == Allowance.FORBIDDEN) {
            violations +=
                violation(
                    Component.HOST,
                    StandardCode.HOST_PCT_ENCODED,
                    "Percent-encoding in the host is not allowed",
                    host.span,
                    mapOf("value" to host.text),
                )
            if (domains != null) {
                return HostOutcome(fallback(host), violations)
            }
        }
        if (domains == null) {
            if (policy.numericIpv4 == Allowance.FORBIDDEN && Numeric.isIpv4(host.text)) {
                violations +=
                    violation(
                        Component.HOST,
                        StandardCode.HOST_NUMERIC_IPV4,
                        "The host '${host.text}' is a numeric IPv4 form",
                        host.span,
                        mapOf("value" to host.text),
                    )
            }
            if (policy.iri == Allowance.FORBIDDEN && host.firstNonAscii >= 0) {
                violations += iriViolation(Component.HOST, input, host.firstNonAscii)
            }
            return HostOutcome(Host.RegName(host.text), violations)
        }
        val name = if (host.hasPercent) PercentDecoder.decode(host.text) else host.text
        if (name == null) {
            violations +=
                violation(
                    Component.HOST,
                    StandardCode.HOST_PCT_ENCODED,
                    "Percent-encoding in the host is not valid UTF-8",
                    host.span,
                    mapOf("value" to host.text),
                )
            return HostOutcome(fallback(host), violations)
        }
        val outcome = domains.check(name, input, host.span)
        return HostOutcome(outcome.domain ?: fallback(host), violations + outcome.violations)
    }

    private fun fallback(host: ParsedHost): Host = Host.RegName(host.text)
}
