package dev.upwake.url.internal.domain

/**
 * Numeric host forms that browsers (WHATWG URL) read as IPv4: one to four parts, each decimal, octal with a leading
 * `0` or hexadecimal with `0x`.
 */
internal object Numeric {
    /** A label of decimal digits, or `0x`/`0X` followed by hexadecimal digits (possibly none). */
    fun isNumericLabel(label: String): Boolean {
        if (label.isEmpty()) {
            return false
        }
        if (label.length >= 2 && label[0] == '0' && (label[1] == 'x' || label[1] == 'X')) {
            return label.drop(2).all(::isHex)
        }
        return label.all { it in '0'..'9' }
    }

    fun isIpv4(labels: List<String>): Boolean {
        val parts = if (labels.size > 1 && labels.last().isEmpty()) labels.dropLast(1) else labels
        return parts.size in 1..4 && parts.all(::isNumber)
    }

    fun isIpv4(name: String): Boolean = isIpv4(name.split('.'))

    private fun isNumber(part: String): Boolean =
        when {
            part.isEmpty() -> false
            part.length >= 2 && part[0] == '0' && (part[1] == 'x' || part[1] == 'X') -> part.drop(2).all(::isHex)
            part.length >= 2 && part[0] == '0' -> part.drop(1).all { it in '0'..'7' }
            else -> part.all { it in '0'..'9' }
        }

    private fun isHex(c: Char): Boolean = c in '0'..'9' || c in 'a'..'f' || c in 'A'..'F'
}
