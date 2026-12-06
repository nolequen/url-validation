package dev.upwake.url.idna

import dev.upwake.url.internal.idna.Nfc
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class ConformanceTest {
    private fun lines(name: String): List<String> {
        val stream = checkNotNull(javaClass.getResourceAsStream("/unicode/$name")) { "Missing $name" }
        return stream.bufferedReader(Charsets.UTF_8).use { it.readLines() }
    }

    private fun unescape(text: String): String {
        val result = StringBuilder()
        var index = 0
        while (index < text.length) {
            when {
                text.startsWith("\\u", index) -> {
                    result.append(text.substring(index + 2, index + 6).toInt(16).toChar())
                    index += 6
                }
                text.startsWith("\\x{", index) -> {
                    val end = text.indexOf('}', index)
                    result.appendCodePoint(text.substring(index + 3, end).toInt(16))
                    index = end + 1
                }
                else -> result.append(text[index++])
            }
        }
        return result.toString()
    }

    private fun value(
        column: String,
        fallback: String,
    ): String =
        when (column) {
            "" -> fallback
            "\"\"" -> ""
            else -> unescape(column)
        }

    private fun hasErrors(
        column: String,
        fallback: Boolean,
    ): Boolean = if (column.isEmpty()) fallback else column != "[]"

    @Test
    fun `uts 46 conforms to IdnaTestV2`() {
        val failures = ArrayList<String>()
        var cases = 0
        lines("IdnaTestV2.txt")
            .map { it.substringBefore('#').trim() }
            .filter(String::isNotEmpty)
            .forEach { line ->
                cases++
                val columns = line.split(';').map(String::trim)
                val source = value(columns[0], "")
                val unicode = value(columns[1], source)
                val unicodeErrors = hasErrors(columns[2], false)
                val ascii = value(columns[3], unicode)
                val asciiErrors = hasErrors(columns[4], unicodeErrors)
                val toUnicode = Idna.toUnicode(source)
                val toAscii = Idna.toAscii(source)
                if (!toUnicode.isValid != unicodeErrors || !unicodeErrors && toUnicode.value != unicode) {
                    failures += "toUnicode($line) = $toUnicode"
                }
                if (!toAscii.isValid != asciiErrors || !asciiErrors && toAscii.value != ascii) {
                    failures += "toAscii($line) = $toAscii"
                }
            }

        assertThat(cases).isGreaterThan(5000)
        assertThat(failures).describedAs("%d failures, first: %s", failures.size, failures.take(20)).isEmpty()
    }

    @Test
    fun `nfc conforms to NormalizationTest`() {
        val failures = ArrayList<String>()
        val partOne = HashSet<Int>()
        var part = ""
        lines("NormalizationTest.txt")
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .forEach { line ->
                if (line.startsWith("@")) {
                    part = line.substringBefore(' ')
                    return@forEach
                }
                val columns =
                    line.split(';').take(5).map { column ->
                        column.trim().split(' ').joinToString("") { String(Character.toChars(it.toInt(16))) }
                    }
                if (part == "@Part1") {
                    partOne += columns[0].codePointAt(0)
                }
                val (c1, c2, c3, c4, c5) = columns
                if (listOf(c1, c2, c3).any { Nfc.normalize(it) != c2 } || listOf(c4, c5).any { Nfc.normalize(it) != c4 }) {
                    failures += line
                }
            }
        (0..Character.MAX_CODE_POINT)
            .filter { it !in partOne && it !in 0xD800..0xDFFF }
            .forEach { codePoint ->
                val text = String(Character.toChars(codePoint))
                if (Nfc.normalize(text) != text) {
                    failures += "U+%04X is not stable".format(codePoint)
                }
            }

        assertThat(partOne).hasSizeGreaterThan(10000)
        assertThat(failures).describedAs("%d failures, first: %s", failures.size, failures.take(20)).isEmpty()
    }
}
