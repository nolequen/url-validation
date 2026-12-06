package dev.upwake.url.build

import java.io.File

class TsvResource(
    val header: Map<String, String>,
    val rows: List<List<String>>,
) {
    fun render(): String =
        buildString {
            header.forEach { (key, value) ->
                append("# ")
                    .append(key)
                    .append(": ")
                    .append(value)
                    .append('\n')
            }
            rows.forEach { append(it.joinToString("\t")).append('\n') }
        }

    fun writeIfRowsChanged(file: File): Boolean {
        if (read(file)?.rows == rows) {
            return false
        }
        file.parentFile.mkdirs()
        file.writeText(render())
        return true
    }

    companion object {
        fun parse(text: String): TsvResource {
            val header = LinkedHashMap<String, String>()
            val rows = ArrayList<List<String>>()
            text.lineSequence().filter { it.isNotEmpty() }.forEach { line ->
                if (line.startsWith("# ")) {
                    val separator = line.indexOf(": ")
                    check(separator > 0) { "Malformed header line: $line" }
                    header[line.substring(2, separator)] = line.substring(separator + 2)
                } else if (!line.startsWith("#")) {
                    rows += line.split('\t')
                }
            }
            return TsvResource(header, rows)
        }

        fun read(file: File): TsvResource? = if (file.isFile) parse(file.readText()) else null
    }
}
