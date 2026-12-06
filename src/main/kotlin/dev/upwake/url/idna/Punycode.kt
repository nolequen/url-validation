package dev.upwake.url.idna

/**
 * Punycode (RFC 3492): the Bootstring encoding of Unicode labels as ASCII, without the `xn--` prefix.
 */
public object Punycode {
    private const val BASE = 36
    private const val T_MIN = 1
    private const val T_MAX = 26
    private const val SKEW = 38
    private const val DAMP = 700
    private const val INITIAL_BIAS = 72
    private const val INITIAL_N = 0x80
    private const val DELIMITER = '-'

    /**
     * Encodes [input] to Punycode.
     *
     * @throws IllegalArgumentException if [input] contains an unpaired surrogate or the result would overflow.
     */
    @JvmStatic
    public fun encode(input: String): String = requireNotNull(encodeOrNull(input)) { "Cannot encode as Punycode: $input" }

    /**
     * Decodes Punycode [input].
     *
     * @throws IllegalArgumentException if [input] is not valid Punycode.
     */
    @JvmStatic
    public fun decode(input: String): String = requireNotNull(decodeOrNull(input)) { "Invalid Punycode: $input" }

    /** Encodes [input] to Punycode, or returns `null` on an unpaired surrogate or overflow. */
    @JvmStatic
    public fun encodeOrNull(input: String): String? {
        val codePoints = IntArray(input.codePointCount(0, input.length))
        var index = 0
        var count = 0
        while (index < input.length) {
            val c = input.codePointAt(index)
            if (c in 0xD800..0xDFFF) {
                return null
            }
            codePoints[count++] = c
            index += Character.charCount(c)
        }
        val output = StringBuilder()
        codePoints.filter { it < 0x80 }.forEach { output.append(it.toChar()) }
        val basic = output.length
        var handled = basic
        if (basic > 0) {
            output.append(DELIMITER)
        }
        var n = INITIAL_N
        var delta = 0L
        var bias = INITIAL_BIAS
        while (handled < codePoints.size) {
            val m = codePoints.filter { it >= n }.min()
            delta += (m - n).toLong() * (handled + 1)
            if (delta > Int.MAX_VALUE) {
                return null
            }
            n = m
            for (c in codePoints) {
                if (c < n) {
                    delta++
                    if (delta > Int.MAX_VALUE) {
                        return null
                    }
                }
                if (c == n) {
                    var q = delta.toInt()
                    var k = BASE
                    while (true) {
                        val t = threshold(k, bias)
                        if (q < t) {
                            break
                        }
                        output.append(digit(t + (q - t) % (BASE - t)))
                        q = (q - t) / (BASE - t)
                        k += BASE
                    }
                    output.append(digit(q))
                    bias = adapt(delta.toInt(), handled + 1, handled == basic)
                    delta = 0
                    handled++
                }
            }
            delta++
            n++
        }
        return output.toString()
    }

    /** Decodes Punycode [input], or returns `null` if it is invalid. */
    @JvmStatic
    public fun decodeOrNull(input: String): String? {
        val delimiter = input.lastIndexOf(DELIMITER)
        val output = ArrayList<Int>(input.length)
        for (i in 0 until maxOf(delimiter, 0)) {
            val c = input[i]
            if (c.code >= 0x80) {
                return null
            }
            output += c.code
        }
        var n = INITIAL_N
        var i = 0
        var bias = INITIAL_BIAS
        var position = if (delimiter > 0) delimiter + 1 else 0
        while (position < input.length) {
            val oldI = i
            var w = 1
            var k = BASE
            while (true) {
                if (position >= input.length) {
                    return null
                }
                val digit = value(input[position++])
                if (digit < 0 || digit > (Int.MAX_VALUE - i) / w) {
                    return null
                }
                i += digit * w
                val t = threshold(k, bias)
                if (digit < t) {
                    break
                }
                if (w > Int.MAX_VALUE / (BASE - t)) {
                    return null
                }
                w *= BASE - t
                k += BASE
            }
            val length = output.size + 1
            bias = adapt(i - oldI, length, oldI == 0)
            if (i / length > Int.MAX_VALUE - n) {
                return null
            }
            n += i / length
            i %= length
            if (n > Character.MAX_CODE_POINT || n in 0xD800..0xDFFF || n < 0x80) {
                return null
            }
            output.add(i, n)
            i++
        }
        val result = StringBuilder(output.size)
        output.forEach { result.appendCodePoint(it) }
        return result.toString()
    }

    private fun threshold(
        k: Int,
        bias: Int,
    ): Int =
        when {
            k <= bias -> T_MIN
            k >= bias + T_MAX -> T_MAX
            else -> k - bias
        }

    private fun adapt(
        delta: Int,
        points: Int,
        first: Boolean,
    ): Int {
        var d = if (first) delta / DAMP else delta / 2
        d += d / points
        var k = 0
        while (d > (BASE - T_MIN) * T_MAX / 2) {
            d /= BASE - T_MIN
            k += BASE
        }
        return k + (BASE - T_MIN + 1) * d / (d + SKEW)
    }

    private fun digit(value: Int): Char = if (value < 26) 'a' + value else '0' + (value - 26)

    private fun value(c: Char): Int =
        when (c) {
            in 'a'..'z' -> c - 'a'
            in 'A'..'Z' -> c - 'A'
            in '0'..'9' -> c - '0' + 26
            else -> -1
        }
}
