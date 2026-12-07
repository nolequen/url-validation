# url-validation

[![CI](https://github.com/nolequen/url-validation/actions/workflows/ci.yml/badge.svg?branch=master)](https://github.com/nolequen/url-validation/actions/workflows/ci.yml)
[![Maven Central](https://img.shields.io/maven-central/v/dev.upwake/url-validation)](https://central.sonatype.com/artifact/dev.upwake/url-validation)
[![Coverage](https://codecov.io/gh/nolequen/url-validation/branch/master/graph/badge.svg)](https://codecov.io/gh/nolequen/url-validation)
[![License](https://img.shields.io/badge/license-Apache%202.0-blue)](LICENSE)
![Java 17+](https://img.shields.io/badge/Java-17%2B-blue)
![Kotlin 2.2+](https://img.shields.io/badge/Kotlin-2.2%2B-7F52FF?logo=kotlin&logoColor=white)

URL validation for the JVM with reasons instead of a boolean.

- RFC 3986 and RFC 3987 (IRI) parsing by a hand-written linear-time parser with exact error positions.
- DNS names with UTS #46 IDNA and NFC on bundled Unicode data, so results do not depend on the JDK.
- Bundled IANA data: TLDs, Special-Use Domain Names, URI Schemes, IPv4 and IPv6 Special-Purpose Address registries, updated weekly.
- SSRF-safe host handling: numeric IPv4 forms, percent-encoded hosts and IPv6 addresses that embed IPv4 cannot bypass the IP rules.
- Three presets with per-setting overrides, custom TLDs and custom rules.
- Kotlin-first API that works from Java; immutable, thread-safe validators; no runtime dependencies besides `kotlin-stdlib`. JVM 17+.

## Installation

```kotlin
dependencies {
    implementation("dev.upwake:url-validation:0.2.0")
}
```

Bundled data reaches you through patch releases. Let [Renovate](https://docs.renovatebot.com/) or
[Dependabot](https://docs.github.com/code-security/dependabot) update the dependency so new TLDs and registry entries arrive
without manual work. `DataVersions` tells which data a release contains.

## Examples

```kotlin
val validator = UrlValidator.default() // Preset.WEB

when (val result = validator.validate("https://user@localhost:8080/")) {
    is ValidationResult.Valid -> println(result.value.host)
    is ValidationResult.Invalid -> result.violations.forEach { println("${it.code} at ${it.span}: ${it.message}") }
}
// userinfo.forbidden at [8, 12): User information is not allowed
// domain.single_label at [13, 22): Single-label names are not allowed
// domain.special_use at [13, 22): 'localhost' is the special-use domain name 'localhost'

val url = validator.validate("https://Bücher.de/straße").orThrow()
(url.host as Host.Domain).ascii   // xn--bcher-kva.de
(url.host as Host.Domain).unicode // bücher.de
```

Internal services with their own TLD and a host allow-list:

```kotlin
val internal = UrlValidator(
    urlPolicy(Preset.INTERNAL) {
        schemes("https")
        domain { it.tlds(Tlds.iana() + "srv") }
        ip(IpPolicy.globalOnly().allow("10.20.0.0/16"))
        rule { url ->
            val host = url.host
            if (host is Host.Domain && host.ascii.endsWith(".mercury.sj.srv")) emptyList()
            else listOf(Violation(Component.HOST, CustomCode("host.not_listed"), "Unknown host", emptyMap(), url.span(Component.HOST)!!))
        }
    },
)
internal.isValid("https://gs-1.mercury.sj.srv/") // true
```

From Java:

```java
UrlPolicy policy = UrlPolicy.builder(Preset.WEB)
    .schemes("https")
    .domain(domain -> domain.tlds(Tlds.iana().plus("corp")))
    .ports(PortRange.of(443), PortRange.of(8443))
    .build();
ValidationResult<Url> result = new UrlValidator(policy).validate(input);
if (result instanceof ValidationResult.Invalid invalid) {
    invalid.getViolations().forEach(v -> log.warn("{}: {}", v.getCode().getId(), v.getMessage()));
}
```

Parts work on their own: `DomainValidator`, `Ipv4Address.parse`, `Ipv6Address.parse`, `Idna.toAscii`, `Idna.toUnicode`,
`Punycode`, `Tlds`, `IpRegistry`.

Every violation has a component, a stable code (`StandardCode`, or `CustomCode` for your rules), an English message,
arguments for your own or localized messages and a span in the input. `ValidationResult.Invalid.message` and the message of
`InvalidUrlException` join the messages of all violations with `"; "`.

## Presets

| Setting | `RFC3986` | `WEB` (default) | `INTERNAL` |
| --- | --- | --- | --- |
| Schemes | any by the grammar | http, https | http, https |
| User information | allowed | forbidden | user name without password |
| Host names | RFC 3986 reg-name | DNS name, IDN by UTS #46 | DNS name, IDN, underscores |
| Percent-encoding in the host | allowed | forbidden | forbidden |
| Numeric IPv4 forms (`127.1`) | pass as reg-name | forbidden | forbidden |
| TLD | not checked | IANA | any syntactically valid; single-label names allowed |
| Special-use names (`localhost`, `test`, `onion`...) | not checked | names that do not resolve in public DNS are forbidden | allowed |
| IP literals | any | globally reachable only | any |
| IPvFuture, zone id | IPvFuture allowed, zone id not | forbidden | forbidden |
| Port | any digits | 1-65535 | 1-65535 |
| Empty port (`host:`) | allowed | forbidden | forbidden |
| `..` above the root | allowed | forbidden | allowed |
| Non-ASCII in path, query, fragment | forbidden | allowed | allowed |
| Maximum length | none | 8000 octets | 8000 octets |

`RFC3986` checks syntax only and does not tell whether a URL is safe to fetch. Every setting can be changed with
`UrlPolicy.builder(preset)` or `urlPolicy(preset) { ... }`, including authority rules per scheme, IANA-registered schemes
only, each special-use entry or category, IP categories and CIDR lists, port ranges, path presence, empty path segments,
the strict or lenient character set of the query and fragment, and the UTS #46 flags.

## Differences from Apache Commons Validator

The table comes from the differential test (`src/test/resources/differential`), which runs the same corpus through both
libraries; every divergence is listed there with its reason.

| Input | Commons `UrlValidator` | `WEB` preset | Why |
| --- | --- | --- | --- |
| `https://user@example.com/` | valid | invalid | user information is forbidden by default |
| `https://127.0.0.1/`, `https://10.0.0.1/`, `https://[::1]/` | valid | invalid | only globally reachable IP literals |
| `http://[::ffff:127.0.0.1]/`, `http://[64:ff9b::7f00:1]/`, `http://[2002:7f00:1::]/` | valid | invalid | the embedded IPv4 address is checked too |
| `http://１２７．０．０．１/` | valid | invalid | a numeric IPv4 form after UTS #46 mapping is never a domain |
| `https://example.com:0/` | valid | invalid | ports 1-65535 |
| `https://example.com:/` | valid | invalid | empty port |
| `https://example.com/?a[0]=1` | valid | invalid | brackets in the query need the lenient character set |
| `https://example.com/é` | invalid | valid | IRIs (RFC 3987) are allowed |
| `https://example.com/a//b` | invalid | valid | RFC 3986 allows empty path segments |

Beyond the corpus: the TLD list and IDN processing are current (Commons relies on `java.net.IDN`, which implements
IDNA2003 on Unicode 3.2), results explain themselves, and every part of the policy is configurable per validator instance.

## Limitations

- No DNS lookups. IP rules apply to IP literals only: a name such as `127.0.0.1.nip.io` that resolves to a private address
  passes. Resolve the name and check the address with `IpRegistry` and `IpPolicy` before connecting if that matters.
- RFC 3986 semantics, not the WHATWG URL Standard: no error correction. Numeric IPv4 forms (`127.1`, `0x7f.0.0.1`,
  `2130706433`) are recognized and rejected, not converted.
- No normalization of the URL beyond the ASCII and Unicode forms of the host.
- No Public Suffix List.
- ISATAP addresses (`::5efe:a.b.c.d`) are not unpacked; Teredo `2001::/32` is treated as not globally reachable.
- JVM only, Java 17 or newer.

## License

Apache License 2.0. Bundled Unicode data is under the Unicode License v3 and IANA data under CC0 1.0; see `NOTICE` and
`THIRD-PARTY-NOTICES`.
