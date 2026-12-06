package dev.upwake.url.build

class Summary {
    private val sections = ArrayList<String>()

    fun diff(
        title: String,
        old: TsvResource?,
        new: TsvResource,
    ): Boolean {
        val before = old?.rows.orEmpty().associateBy { it[0] }
        val after = new.rows.associateBy { it[0] }
        val added = after.keys - before.keys
        val removed = before.keys - after.keys
        val changed = after.filter { (key, row) -> before[key] != null && before[key] != row }.keys
        val lines =
            buildList {
                if (added.isNotEmpty()) add("- Added: ${codes(added)}")
                if (removed.isNotEmpty()) add("- Removed: ${codes(removed)}")
                if (changed.isNotEmpty()) add("- Changed: ${codes(changed)}")
            }
        if (lines.isNotEmpty()) {
            sections += "### $title\n\n${lines.joinToString("\n")}\n"
        }
        return lines.isNotEmpty()
    }

    fun unclassified(
        title: String,
        entries: List<String>,
    ) {
        if (entries.isNotEmpty()) {
            sections += "### Unclassified $title\n\nAdd to `data/classification` before merging: ${codes(entries)}\n"
        }
    }

    fun render(): String = if (sections.isEmpty()) "No data changes.\n" else sections.joinToString("\n")

    private fun codes(values: Collection<String>): String = values.sorted().joinToString(", ") { "`$it`" }
}
