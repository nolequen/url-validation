package dev.upwake.url.internal.idna

/**
 * Unicode Normalization Form C on the bundled UCD data, independent of the JDK's Unicode version.
 */
internal object Nfc {
    private const val S_BASE = 0xAC00
    private const val L_BASE = 0x1100
    private const val V_BASE = 0x1161
    private const val T_BASE = 0x11A7
    private const val L_COUNT = 19
    private const val V_COUNT = 21
    private const val T_COUNT = 28
    private const val N_COUNT = V_COUNT * T_COUNT
    private const val S_COUNT = L_COUNT * N_COUNT

    fun normalize(text: String): String = if (isQuickNormalized(text)) text else compose(decompose(text))

    fun isNormalized(text: String): Boolean = isQuickNormalized(text) || normalize(text) == text

    private fun isQuickNormalized(text: String): Boolean {
        val tables = UnicodeTables.instance
        var lastClass = 0
        var index = 0
        while (index < text.length) {
            val c = text.codePointAt(index)
            if (c >= 0x300) {
                val combiningClass = tables.combiningClass(c)
                if (combiningClass != 0 && lastClass > combiningClass || tables.nfcQuickCheck(c) != 0) {
                    return false
                }
                lastClass = combiningClass
            } else {
                lastClass = 0
            }
            index += Character.charCount(c)
        }
        return true
    }

    private fun decompose(text: String): IntArray {
        val tables = UnicodeTables.instance
        val buffer = CodePoints(text.length + 8)
        var index = 0
        while (index < text.length) {
            val c = text.codePointAt(index)
            decompose(c, buffer, tables)
            index += Character.charCount(c)
        }
        val result = buffer.toArray()
        reorder(result, tables)
        return result
    }

    private fun decompose(
        codePoint: Int,
        buffer: CodePoints,
        tables: UnicodeTables,
    ) {
        val syllable = codePoint - S_BASE
        if (syllable in 0 until S_COUNT) {
            buffer.add(L_BASE + syllable / N_COUNT)
            buffer.add(V_BASE + syllable % N_COUNT / T_COUNT)
            val trailing = syllable % T_COUNT
            if (trailing != 0) {
                buffer.add(T_BASE + trailing)
            }
            return
        }
        val mapping = tables.decomposition(codePoint)
        if (mapping == null) {
            buffer.add(codePoint)
            return
        }
        mapping.forEach { decompose(it, buffer, tables) }
    }

    /** Canonical ordering: a stable sort by combining class of every run of non-starters. */
    private fun reorder(
        codePoints: IntArray,
        tables: UnicodeTables,
    ) {
        var start = 0
        while (start < codePoints.size) {
            if (tables.combiningClass(codePoints[start]) == 0) {
                start++
                continue
            }
            var end = start + 1
            while (end < codePoints.size && tables.combiningClass(codePoints[end]) != 0) {
                end++
            }
            if (end - start > 1) {
                codePoints
                    .copyOfRange(start, end)
                    .sortedBy(tables::combiningClass)
                    .forEachIndexed { index, c -> codePoints[start + index] = c }
            }
            start = end
        }
    }

    private fun compose(codePoints: IntArray): String {
        if (codePoints.isEmpty()) {
            return ""
        }
        val tables = UnicodeTables.instance
        var starterPosition = 0
        var starter = codePoints[0]
        var lastClass = tables.combiningClass(starter).let { if (it != 0) 256 else 0 }
        var target = 1
        for (i in 1 until codePoints.size) {
            val c = codePoints[i]
            val combiningClass = tables.combiningClass(c)
            val composite = composePair(starter, c, tables)
            if (composite >= 0 && (lastClass < combiningClass || lastClass == 0)) {
                codePoints[starterPosition] = composite
                starter = composite
                continue
            }
            if (combiningClass == 0) {
                starterPosition = target
                starter = c
            }
            lastClass = combiningClass
            codePoints[target++] = c
        }
        return String(codePoints, 0, target)
    }

    private fun composePair(
        first: Int,
        second: Int,
        tables: UnicodeTables,
    ): Int {
        val leading = first - L_BASE
        if (leading in 0 until L_COUNT) {
            val vowel = second - V_BASE
            if (vowel in 0 until V_COUNT) {
                return S_BASE + (leading * V_COUNT + vowel) * T_COUNT
            }
        }
        val syllable = first - S_BASE
        if (syllable in 0 until S_COUNT && syllable % T_COUNT == 0) {
            val trailing = second - T_BASE
            if (trailing in 1 until T_COUNT) {
                return first + trailing
            }
        }
        return tables.composition(first, second)
    }

    private class CodePoints(
        capacity: Int,
    ) {
        private var values = IntArray(capacity)
        private var size = 0

        fun add(value: Int) {
            if (size == values.size) {
                values = values.copyOf(size * 2)
            }
            values[size++] = value
        }

        fun toArray(): IntArray = values.copyOf(size)
    }
}
