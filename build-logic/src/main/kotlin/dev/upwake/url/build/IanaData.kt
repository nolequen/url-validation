package dev.upwake.url.build

import org.w3c.dom.Element
import java.util.Locale
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

object IanaData {
    const val TLD_URL = "https://data.iana.org/TLD/tlds-alpha-by-domain.txt"
    const val SPECIAL_USE_URL = "https://www.iana.org/assignments/special-use-domain-names/special-use-domain-names.xml"
    const val URI_SCHEMES_URL = "https://www.iana.org/assignments/uri-schemes/uri-schemes.xml"
    const val IPV4_SPECIAL_URL = "https://www.iana.org/assignments/iana-ipv4-special-registry/iana-ipv4-special-registry.xml"
    const val IPV6_SPECIAL_URL = "https://www.iana.org/assignments/iana-ipv6-special-registry/iana-ipv6-special-registry.xml"

    private const val LICENSE = "CC0 1.0 (IANA and IETF joint statement, https://www.iana.org/help/licensing-terms)"
    private val tldPattern = Regex("[a-z0-9-]+")
    private val domainPattern = Regex("[a-z0-9-]+(\\.[a-z0-9-]+)*")
    private val schemePattern = Regex("[a-z][a-z0-9+.-]*")
    private val schemeStatuses = setOf("permanent", "provisional", "historical")
    private val reachability = setOf("true", "false", "n/a", "")

    fun tlds(source: Source): TsvResource {
        val lines = source.text.lines()
        val version =
            Regex("^# Version (\\d+),").find(lines.first())?.groupValues?.get(1)
                ?: error("TLD list: no version in the first line: ${lines.first()}")
        val tlds =
            lines
                .drop(1)
                .map(String::trim)
                .filter { it.isNotEmpty() && !it.startsWith("#") }
                .map { it.lowercase(Locale.ROOT) }
        check(tlds.isNotEmpty()) { "TLD list is empty" }
        tlds.forEach { check(tldPattern.matches(it)) { "TLD list: unexpected entry '$it'" } }
        return TsvResource(header(source, "Version", version), tlds.map(::listOf))
    }

    fun specialUse(source: Source): TsvResource {
        val registry = registry(source, "special-use-domain")
        val rows =
            records(registry).map { record ->
                val text = child(record, "name")?.textContent?.trim().orEmpty()
                val name = text.substringBefore(' ').lowercase(Locale.ROOT).removeSuffix(".")
                check(domainPattern.matches(name)) { "Special-use registry: unexpected name '$text'" }
                val status = if (text.contains("DEPRECATED", ignoreCase = true)) "deprecated" else "active"
                listOf(name, status)
            }
        return TsvResource(header(source, "Updated", updated(source)), rows)
    }

    fun uriSchemes(source: Source): TsvResource {
        val registry = registry(source, "uri-schemes-1")
        val rows =
            records(registry).map { record ->
                val text = child(record, "value")?.textContent?.trim().orEmpty()
                val scheme = text.substringBefore(' ').lowercase(Locale.ROOT)
                check(schemePattern.matches(scheme)) { "URI scheme registry: unexpected scheme '$text'" }
                val status =
                    child(record, "status")
                        ?.textContent
                        ?.trim()
                        ?.lowercase(Locale.ROOT)
                        .orEmpty()
                check(status in schemeStatuses) { "URI scheme registry: unexpected status '$status' of '$scheme'" }
                listOf(scheme, status)
            }
        return TsvResource(header(source, "Updated", updated(source)), rows.sortedBy { it[0] })
    }

    fun ipSpecial(
        source: Source,
        registryId: String,
    ): TsvResource {
        val registry = registry(source, registryId)
        val rows =
            records(registry).flatMap { record ->
                val name = child(record, "name")?.textContent?.trim().orEmpty()
                val global =
                    child(record, "global")
                        ?.textContent
                        ?.trim()
                        ?.substringBefore(' ')
                        ?.lowercase(Locale.ROOT)
                        .orEmpty()
                check(global in reachability) { "IP registry: unexpected Globally Reachable value '$global' of '$name'" }
                child(record, "address")
                    ?.textContent
                    .orEmpty()
                    .split(',')
                    .map(String::trim)
                    .filter(String::isNotEmpty)
                    .map { listOf(Cidr.parse(it).toString(), global, name) }
            }
        check(rows.isNotEmpty()) { "IP registry $registryId is empty" }
        return TsvResource(header(source, "Updated", updated(source)), rows)
    }

    private fun header(
        source: Source,
        versionKey: String,
        version: String,
    ): Map<String, String> =
        linkedMapOf(
            "Source" to source.url,
            versionKey to version,
            "SHA-256" to source.sha256,
            "License" to LICENSE,
        )

    private fun root(source: Source): Element {
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = true
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
        factory.isExpandEntityReferences = false
        factory.isXIncludeAware = false
        return factory.newDocumentBuilder().parse(source.bytes.inputStream()).documentElement
    }

    private fun updated(source: Source): String =
        child(root(source), "updated")?.textContent?.trim()
            ?: error("${source.url}: no <updated> element")

    private fun registry(
        source: Source,
        id: String,
    ): Element {
        val all = root(source).getElementsByTagNameNS("*", "registry")
        val registry =
            (0 until all.length)
                .map { all.item(it) as Element }
                .firstOrNull { it.getAttribute("id") == id }
        val result = checkNotNull(registry) { "${source.url}: no registry with id '$id'" }
        check(records(result).isNotEmpty()) { "${source.url}: registry '$id' has no records" }
        return result
    }

    private fun records(registry: Element): List<Element> = children(registry, "record")

    private fun child(
        element: Element,
        name: String,
    ): Element? = children(element, name).firstOrNull()

    private fun children(
        element: Element,
        name: String,
    ): List<Element> {
        val nodes = element.childNodes
        return (0 until nodes.length)
            .map { nodes.item(it) }
            .filterIsInstance<Element>()
            .filter { it.localName == name }
    }
}
