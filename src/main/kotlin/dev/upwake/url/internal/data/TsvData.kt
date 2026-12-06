package dev.upwake.url.internal.data

import java.io.InputStream

internal class TsvData(
    val name: String,
    val header: Map<String, String>,
    val rows: List<List<String>>,
) {
    fun headerValue(key: String): String = header[key] ?: throw IllegalStateException("Data resource $name has no '$key' header")

    fun rows(columns: Int): List<List<String>> {
        rows.forEach { row ->
            check(row.size >= columns) { "Data resource $name: expected $columns columns in $row" }
        }
        return rows
    }

    companion object {
        private const val ROOT = "/dev/upwake/url/data/"

        fun load(name: String): TsvData {
            val stream =
                TsvData::class.java.getResourceAsStream(ROOT + name)
                    ?: throw IllegalStateException("Data resource $name is missing")
            val data = stream.use { parse(name, it) }
            check(data.rows.isNotEmpty()) { "Data resource $name is empty" }
            return data
        }

        fun parse(
            name: String,
            stream: InputStream,
        ): TsvData {
            val header = LinkedHashMap<String, String>()
            val rows = ArrayList<List<String>>()
            stream.bufferedReader(Charsets.UTF_8).lineSequence().filter { it.isNotEmpty() }.forEach { line ->
                if (line.startsWith("# ")) {
                    val separator = line.indexOf(": ")
                    if (separator > 0) {
                        header[line.substring(2, separator)] = line.substring(separator + 2)
                    }
                } else if (!line.startsWith("#")) {
                    rows += line.split('\t')
                }
            }
            return TsvData(name, header, rows)
        }
    }
}
