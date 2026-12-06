package dev.upwake.url.build

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream

/**
 * Builds the binary resource with the Unicode data the library needs for UTS #46 and NFC.
 *
 * Layout: magic, a UTF header, then sections. A range table is a list of value names (or none for numeric values)
 * followed by sorted, non-overlapping `(start, end, value)` ranges stored as variable-length deltas.
 */
class UnicodeTables(
    private val version: String,
    private val sources: List<Source>,
) {
    private val idnaStatuses = listOf("valid", "mapped", "deviation", "disallowed", "ignored")

    fun build(
        idnaMapping: String,
        unicodeData: String,
        normalizationProps: String,
        bidiClass: String,
        joiningType: String,
        combiningClass: String,
        generalCategory: String,
    ): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { out ->
            out.writeInt(MAGIC)
            out.writeUTF(header())
            writeIdna(out, idnaMapping)
            writeNumeric(out, numericRanges(combiningClass) { it.toInt() })
            writeNamed(out, namedRanges(bidiClass, "Left_To_Right"))
            writeNamed(out, namedRanges(joiningType, "Non_Joining"))
            writeNumeric(out, numericRanges(generalCategory) { if (it.startsWith("M")) 1 else 0 })
            writeNumeric(out, numericRanges(property(normalizationProps, "Full_Composition_Exclusion")) { 1 })
            writeNumeric(out, numericRanges(property(normalizationProps, "NFC_QC")) { if (it == "N") 1 else 2 })
            writeDecompositions(out, unicodeData)
        }
        return bytes.toByteArray()
    }

    private fun header(): String =
        buildString {
            append("Source: https://www.unicode.org/Public/").append(version).append("/\n")
            append("Version: ").append(version).append('\n')
            sources.forEach {
                append("SHA-256 ")
                    .append(it.url.substringAfterLast('/'))
                    .append(": ")
                    .append(it.sha256)
                    .append('\n')
            }
            append("License: Unicode License v3 (https://www.unicode.org/license.txt)\n")
        }

    private fun writeIdna(
        out: DataOutputStream,
        text: String,
    ) {
        val rows =
            lines(text).map { fields ->
                val (start, end) = range(fields[0])
                val status = idnaStatuses.indexOf(fields[1])
                check(status >= 0) { "IdnaMappingTable: unknown status '${fields[1]}'" }
                val mapping =
                    fields
                        .getOrNull(2)
                        ?.split(' ')
                        ?.filter(String::isNotEmpty)
                        ?.map { it.toInt(16) }
                        .orEmpty()
                Triple(start to end, status, mapping)
            }
        check(rows.size > 1000) { "IdnaMappingTable has only ${rows.size} rows" }
        writeNames(out, idnaStatuses)
        varint(out, rows.size)
        var previous = -1
        rows.forEach { (range, status, mapping) ->
            check(range.first > previous) { "IdnaMappingTable is not sorted at ${range.first.toString(16)}" }
            varint(out, range.first - previous - 1)
            varint(out, range.second - range.first)
            out.writeByte(status)
            varint(out, mapping.size)
            mapping.forEach { varint(out, it) }
            previous = range.second
        }
    }

    private fun writeDecompositions(
        out: DataOutputStream,
        text: String,
    ) {
        val rows =
            lines(text).mapNotNull { fields ->
                val decomposition = fields[5]
                if (decomposition.isEmpty() || decomposition.startsWith("<")) {
                    null
                } else {
                    fields[0].toInt(16) to decomposition.split(' ').map { it.toInt(16) }
                }
            }
        check(rows.size > 1000) { "UnicodeData has only ${rows.size} canonical decompositions" }
        varint(out, rows.size)
        var previous = -1
        rows.forEach { (codePoint, mapping) ->
            varint(out, codePoint - previous - 1)
            varint(out, mapping.size)
            mapping.forEach { varint(out, it) }
            previous = codePoint
        }
    }

    private fun namedRanges(
        text: String,
        defaultValue: String,
    ): Pair<List<String>, List<IntArray>> {
        val values = IntArray(CODE_POINTS)
        val names = ArrayList<String>()

        fun index(name: String): Int = names.indexOf(name).takeIf { it >= 0 } ?: names.size.also { names += name }
        val missing =
            text
                .lines()
                .filter {
                    it.startsWith(
                        "# @missing:",
                    )
                }.map { it.removePrefix("# @missing:").split(';').map(String::trim) }
        check(missing.isNotEmpty()) { "No @missing defaults" }
        missing.forEach { (range, value) ->
            val (start, end) = range(range)
            values.fill(index(shortName(value, defaultValue)), start, end + 1)
        }
        lines(text).forEach { fields ->
            val (start, end) = range(fields[0])
            values.fill(index(fields[1]), start, end + 1)
        }
        return names to compress(values)
    }

    private fun shortName(
        longName: String,
        defaultValue: String,
    ): String =
        when (longName) {
            "Left_To_Right" -> "L"
            "Right_To_Left" -> "R"
            "Arabic_Letter" -> "AL"
            "European_Terminator" -> "ET"
            "Non_Joining" -> "U"
            else -> error("Unknown @missing value '$longName' (default $defaultValue)")
        }

    private fun numericRanges(
        rows: List<List<String>>,
        value: (String) -> Int,
    ): List<IntArray> {
        val values = IntArray(CODE_POINTS)
        rows.forEach { fields ->
            val (start, end) = range(fields[0])
            values.fill(value(fields.getOrElse(1) { "" }), start, end + 1)
        }
        return compress(values)
    }

    private fun numericRanges(
        text: String,
        value: (String) -> Int,
    ): List<IntArray> = numericRanges(lines(text), value)

    private fun property(
        text: String,
        name: String,
    ): List<List<String>> {
        val rows = lines(text).filter { it[1] == name }.map { listOf(it[0]) + it.drop(2) }
        check(rows.isNotEmpty()) { "DerivedNormalizationProps has no $name" }
        return rows
    }

    private fun compress(values: IntArray): List<IntArray> {
        val ranges = ArrayList<IntArray>()
        var start = 0
        while (start < values.size) {
            var end = start
            while (end + 1 < values.size && values[end + 1] == values[start]) {
                end++
            }
            if (values[start] != 0) {
                ranges += intArrayOf(start, end, values[start])
            }
            start = end + 1
        }
        return ranges
    }

    private fun writeNamed(
        out: DataOutputStream,
        table: Pair<List<String>, List<IntArray>>,
    ) {
        writeNames(out, table.first)
        writeNumeric(out, table.second)
    }

    private fun writeNames(
        out: DataOutputStream,
        names: List<String>,
    ) {
        varint(out, names.size)
        names.forEach(out::writeUTF)
    }

    private fun writeNumeric(
        out: DataOutputStream,
        ranges: List<IntArray>,
    ) {
        varint(out, ranges.size)
        var previous = -1
        ranges.forEach { (start, end, value) ->
            varint(out, start - previous - 1)
            varint(out, end - start)
            varint(out, value)
            previous = end
        }
    }

    private fun varint(
        out: DataOutputStream,
        value: Int,
    ) {
        check(value >= 0) { "Negative varint $value" }
        var rest = value
        while (rest >= 0x80) {
            out.writeByte((rest and 0x7F) or 0x80)
            rest = rest ushr 7
        }
        out.writeByte(rest)
    }

    private fun lines(text: String): List<List<String>> =
        text
            .lineSequence()
            .map { it.substringBefore('#').trim() }
            .filter(String::isNotEmpty)
            .map { line -> line.split(';').map(String::trim) }
            .toList()

    private fun range(text: String): Pair<Int, Int> {
        val parts = text.split("..")
        val start = parts[0].toInt(16)
        return start to (if (parts.size > 1) parts[1].toInt(16) else start)
    }

    companion object {
        const val MAGIC = 0x55564431
        private const val CODE_POINTS = 0x110000
    }
}
