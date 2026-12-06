package dev.upwake.url.internal.parser

internal object Chars {
    private const val SUB_DELIMS = "!$&'()*+,;="
    private const val LENIENT = "[]{}|^`"

    fun alpha(c: Int): Boolean = c in 'a'.code..'z'.code || c in 'A'.code..'Z'.code

    fun digit(c: Int): Boolean = c in '0'.code..'9'.code

    fun unreserved(c: Int): Boolean = alpha(c) || digit(c) || c == '-'.code || c == '.'.code || c == '_'.code || c == '~'.code

    fun subDelim(c: Int): Boolean = c < 0x80 && SUB_DELIMS.indexOf(c.toChar()) >= 0

    fun pchar(c: Int): Boolean = unreserved(c) || subDelim(c) || c == ':'.code || c == '@'.code

    fun schemeChar(c: Int): Boolean = alpha(c) || digit(c) || c == '+'.code || c == '-'.code || c == '.'.code

    fun lenient(c: Int): Boolean = c < 0x80 && LENIENT.indexOf(c.toChar()) >= 0

    /** RFC 3987 `ucschar`. */
    fun ucschar(c: Int): Boolean =
        c in 0xA0..0xD7FF ||
            c in 0xF900..0xFDCF ||
            c in 0xFDF0..0xFFEF ||
            c in 0x10000..0xEFFFD &&
            c and 0xFFFF <= 0xFFFD &&
            c !in 0xE0000..0xE0FFF

    /** RFC 3987 `iprivate`. */
    fun iprivate(c: Int): Boolean = c in 0xE000..0xF8FF || c in 0xF0000..0xFFFFD || c in 0x100000..0x10FFFD

    fun hex(c: Int): Boolean = digit(c) || c in 'a'.code..'f'.code || c in 'A'.code..'F'.code

    fun codePoint(c: Int): String = "U+" + Integer.toHexString(c).uppercase().padStart(4, '0')
}
