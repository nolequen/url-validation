package dev.upwake.url.internal.ip

internal object IpText {
    const val INVALID: Long = -1

    /**
     * Parses a strict RFC 3986 `IPv4address` (four `dec-octet`s without leading zeros) in `text[start, end)`.
     * Returns the address as an unsigned 32-bit value, or [INVALID].
     */
    fun ipv4(
        text: CharSequence,
        start: Int,
        end: Int,
    ): Long {
        var result = 0L
        var octets = 0
        var index = start
        while (octets < 4) {
            val octetStart = index
            var value = 0
            while (index < end && index - octetStart < 3 && text[index] in '0'..'9') {
                value = value * 10 + (text[index] - '0')
                index++
            }
            val digits = index - octetStart
            if (digits == 0 || value > 255 || digits > 1 && text[octetStart] == '0') {
                return INVALID
            }
            result = (result shl 8) or value.toLong()
            octets++
            if (octets < 4) {
                if (index >= end || text[index] != '.') {
                    return INVALID
                }
                index++
            }
        }
        return if (index == end) result else INVALID
    }

    /**
     * Parses an RFC 4291 / RFC 3986 `IPv6address` in `text[start, end)` into two 64-bit halves.
     * Returns `null` if the text is not a valid address.
     */
    fun ipv6(
        text: CharSequence,
        start: Int,
        end: Int,
    ): LongArray? {
        val groups = IntArray(8)
        var count = 0
        var compressAt = -1
        var index = start
        if (end - start >= 2 && text[start] == ':' && text[start + 1] == ':') {
            compressAt = 0
            index += 2
            if (index == end) {
                return longArrayOf(0, 0)
            }
        } else if (index < end && text[index] == ':') {
            return null
        }
        while (index < end) {
            if (count == 8) {
                return null
            }
            val groupStart = index
            var value = 0
            while (index < end && index - groupStart < 4 && hex(text[index]) >= 0) {
                value = (value shl 4) or hex(text[index])
                index++
            }
            if (index < end && text[index] == '.') {
                if (count > 6) {
                    return null
                }
                val ipv4 = ipv4(text, groupStart, end)
                if (ipv4 == INVALID) {
                    return null
                }
                groups[count++] = (ipv4 ushr 16).toInt()
                groups[count++] = (ipv4 and 0xFFFF).toInt()
                break
            }
            if (index == groupStart) {
                return null
            }
            groups[count++] = value
            if (index == end) {
                break
            }
            if (text[index] != ':') {
                return null
            }
            index++
            if (index < end && text[index] == ':') {
                if (compressAt >= 0) {
                    return null
                }
                compressAt = count
                index++
                if (index == end) {
                    break
                }
            } else if (index == end) {
                return null
            }
        }
        if (compressAt < 0 && count != 8 || compressAt >= 0 && count > 7) {
            return null
        }
        val expanded = IntArray(8)
        if (compressAt < 0) {
            groups.copyInto(expanded)
        } else {
            groups.copyInto(expanded, 0, 0, compressAt)
            val tail = count - compressAt
            groups.copyInto(expanded, 8 - tail, compressAt, count)
        }
        var high = 0L
        var low = 0L
        for (i in 0 until 4) {
            high = (high shl 16) or expanded[i].toLong()
            low = (low shl 16) or expanded[i + 4].toLong()
        }
        return longArrayOf(high, low)
    }

    fun hex(char: Char): Int =
        when (char) {
            in '0'..'9' -> char - '0'
            in 'a'..'f' -> char - 'a' + 10
            in 'A'..'F' -> char - 'A' + 10
            else -> -1
        }
}
