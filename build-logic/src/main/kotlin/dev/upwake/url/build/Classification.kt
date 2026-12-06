package dev.upwake.url.build

object Classification {
    const val REGISTRY_SOURCE = "iana"

    private val specialUseCategories =
        setOf("LOCAL", "RESERVED_NONRESOLVING", "DOCUMENTATION", "REVERSE_ZONE", "SPECIAL_RESOLUTION", "PUBLIC")
    private val decisions = setOf("ALLOW", "DENY")
    private val ipCategories =
        setOf(
            "LOOPBACK",
            "PRIVATE",
            "LINK_LOCAL",
            "SHARED",
            "DOCUMENTATION",
            "BENCHMARKING",
            "MULTICAST",
            "BROADCAST",
            "UNSPECIFIED",
            "RESERVED",
            "TRANSLATION",
            "OTHER_NON_GLOBAL",
            "GLOBAL_EXCEPTION",
        )
    private val globalValues = setOf("true", "false")

    fun unclassifiedSpecialUse(
        registry: TsvResource,
        classification: TsvResource,
    ): List<String> {
        val classified = classification.rows.map { it[0] }.toSet()
        return registry.rows.map { it[0] }.filter { it !in classified }
    }

    fun unclassifiedIp(
        registries: List<TsvResource>,
        classification: TsvResource,
    ): List<String> {
        val classified = classification.rows.map { Cidr.parse(it[0]) }.toSet()
        return registries.flatMap { it.rows }.map { it[0] }.filter { Cidr.parse(it) !in classified }
    }

    fun checkSpecialUse(
        registry: TsvResource,
        classification: TsvResource,
    ): List<String> {
        val errors = ArrayList<String>()
        val names = registry.rows.map { it[0] }.toSet()
        val seen = HashSet<String>()
        classification.rows.forEach { row ->
            val name = row[0]
            if (row.size != 5) {
                errors += "special-use.tsv: '$name' must have 5 columns: name, category, web, internal, source"
                return@forEach
            }
            if (!seen.add(name)) {
                errors += "special-use.tsv: '$name' is classified twice"
            }
            if (row[1] !in specialUseCategories) {
                errors += "special-use.tsv: '$name' has unknown category '${row[1]}', expected one of $specialUseCategories"
            }
            if (row[2] !in decisions || row[3] !in decisions) {
                errors += "special-use.tsv: '$name' decisions must be ALLOW or DENY"
            }
            if (name !in names) {
                errors += "special-use.tsv: '$name' is no longer in the Special-Use Domain Names registry"
            }
        }
        unclassifiedSpecialUse(registry, classification).forEach {
            errors += "special-use.tsv: registry entry '$it' has no classification"
        }
        return errors
    }

    fun checkIp(
        registries: List<TsvResource>,
        classification: TsvResource,
    ): List<String> {
        val errors = ArrayList<String>()
        val reachability = registries.flatMap { it.rows }.associate { Cidr.parse(it[0]) to it[1] }
        val seen = HashSet<Cidr>()
        classification.rows.forEach { row ->
            val text = row[0]
            if (row.size != 4) {
                errors += "ip.tsv: '$text' must have 4 columns: cidr, category, global, source"
                return@forEach
            }
            val cidr = runCatching { Cidr.parse(text) }.getOrNull()
            if (cidr == null) {
                errors += "ip.tsv: '$text' is not a valid CIDR"
                return@forEach
            }
            if (!seen.add(cidr)) {
                errors += "ip.tsv: '$text' is classified twice"
            }
            if (row[1] !in ipCategories) {
                errors += "ip.tsv: '$text' has unknown category '${row[1]}', expected one of $ipCategories"
            }
            if (row[2] !in globalValues) {
                errors += "ip.tsv: '$text' global must be true or false"
            }
            val registered = reachability[cidr]
            if (row[3] == REGISTRY_SOURCE && registered == null) {
                errors += "ip.tsv: '$text' is no longer in the IANA special-purpose registries"
            }
            if (row[3] != REGISTRY_SOURCE && registered != null) {
                errors += "ip.tsv: '$text' is in the IANA special-purpose registries, its source must be '$REGISTRY_SOURCE'"
            }
            if (registered in globalValues && registered != row[2]) {
                errors += "ip.tsv: '$text' global=${row[2]} contradicts Globally Reachable=$registered in the registry"
            }
        }
        unclassifiedIp(registries, classification).forEach {
            errors += "ip.tsv: registry entry '$it' has no classification"
        }
        return errors
    }
}
