# Changelog

## 0.2.1 - 2026-12-28

### Special-Use Domain Names

- Added: `9.3.3.3.3.eth-addr.arpa`

### URI Schemes

- Added: `aauth`, `ngao`, `terraid`, `vtx`, `xcobean`, `xcolink`, `xcoswitch`

### Unclassified special-use names

Add to `data/classification` before merging: `9.3.3.3.3.eth-addr.arpa`

## 0.2.0 - 2026-12-07

- `ValidationResult.Invalid.message` joins the messages of all violations with `"; "`. The message of `InvalidUrlException` is now this text instead of the first violation with its component, code and span.
- Behavior change: `Preset.INTERNAL` accepts any syntactically valid TLD (`TldPolicy.anySyntactic()`) instead of IANA TLDs only, so private TLDs such as `.srv`, `.corp` or `.lan` pass. For the former check, set `domain { it.tlds(Tlds.iana()) }`.
- `UrlPolicy.Builder.path(Presence)` requires or forbids a path, with the violation codes `path.required` and `path.forbidden`.

## 0.1.1 - 2026-12-07

- The KDoc of `IpRegistry.isGloballyReachable(Ipv6Address)` notes that `IpPolicy.globalOnly()` also rejects IPv6 addresses outside `2000::/3`, such as NAT64 `64:ff9b::/96`.

## 0.1.0 - 2026-12-06

A rewrite in Kotlin under the coordinates `dev.upwake:url-validation`; the API of the former Java library is not kept.

- Validation results with violations: component, stable code, message, arguments and position.
- RFC 3986 and RFC 3987 parser, UTS #46 IDNA, NFC and Punycode on Unicode 18.0.0 data.
- Presets `RFC3986`, `WEB` and `INTERNAL` with per-setting overrides, Kotlin DSL and Java builder, custom rules.
- Bundled IANA data: TLD list, Special-Use Domain Names, URI Schemes, IPv4 and IPv6 Special-Purpose Address registries.
- SSRF-safe host checks, including numeric IPv4 forms and IPv6 addresses that embed IPv4.
