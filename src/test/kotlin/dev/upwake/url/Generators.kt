package dev.upwake.url

import kotlin.random.Random

class Generators(
    private val random: Random,
) {
    private val alpha = ('a'..'z') + ('A'..'Z')
    private val digits = ('0'..'9').toList()
    private val hex = digits + ('a'..'f') + ('A'..'F')
    private val unreserved = alpha + digits + listOf('-', '.', '_', '~')
    private val subDelims = "!$&'()*+,;=".toList()
    private val pchar = unreserved + subDelims + listOf(':', '@')

    fun uri(): String =
        buildString {
            append(scheme())
            append(':')
            when (random.nextInt(4)) {
                0 -> append("//").append(authority()).append(pathAbEmpty())
                1 -> append(pathAbsolute())
                2 -> append(pathRootless())
                else -> Unit
            }
            if (random.nextBoolean()) append('?').append(queryOrFragment())
            if (random.nextBoolean()) append('#').append(queryOrFragment())
        }

    fun arbitrary(): String =
        when (random.nextInt(3)) {
            0 -> noise()
            1 -> (if (random.nextBoolean()) "http://" else "https://") + hostNoise() + (if (random.nextBoolean()) "/" + noise() else "")
            else -> mutate(uri())
        }

    private val pieces =
        listOf(
            "http://",
            "https://",
            "//",
            "[",
            "]",
            "::",
            ":",
            "@",
            "%",
            "%25",
            "%2e",
            "%zz",
            "xn--",
            ".",
            "..",
            "/",
            "?",
            "#",
            "127",
            "0x",
            "é",
            "．",
            "。",
            "́",
            "‎",
            "‍",
            "\uD800",
            "\uDC00",
            "😀",
            "￾",
            "",
            "\u0000",
            "\u007F",
            "­",
            "א",
            " ",
            "\t",
        )

    private val hostPieces =
        listOf(
            "[",
            "]",
            "%25",
            "%FF",
            "%41",
            "%2e",
            "xn--",
            ".",
            ":",
            "::",
            "@",
            "a",
            "z9",
            "-",
            "1",
            "255",
            "0x7f",
            "v1.",
            "fe80",
            "64:ff9b",
            "\u00E9",
            "\u00DF",
            "\uFF0E",
            "\u200D",
            "\uD800",
            "\uD83D\uDE00",
            "\u0301".repeat(40),
            "a".repeat(64),
            "xn--" + "a".repeat(64),
        )

    private fun noise(): String =
        buildString {
            repeat(random.nextInt(0, 24)) {
                if (random.nextInt(3) == 0) {
                    append(pieces.random(random))
                } else {
                    append(random.nextInt(0x20, 0x7F).toChar())
                }
            }
        }

    private val labelPieces = hostPieces.filter { piece -> piece.none { it in "[]:@." } } + listOf("example", "com")

    private fun hostNoise(): String =
        if (random.nextBoolean()) {
            buildString {
                repeat(random.nextInt(1, 16)) {
                    append(hostPieces.random(random))
                }
            }
        } else {
            (0 until random.nextInt(1, 6)).joinToString(".") {
                (0 until random.nextInt(1, 4)).joinToString("") { labelPieces.random(random) }
            }
        }

    private fun mutate(input: String): String =
        buildString {
            append(input)
            repeat(random.nextInt(1, 4)) {
                val index = random.nextInt(length + 1)
                when (random.nextInt(3)) {
                    0 -> insert(index, (pieces + hostPieces).random(random))
                    1 -> if (index < length) deleteCharAt(index)
                    else -> if (index < length) setCharAt(index, random.nextInt(0x20, 0x7F).toChar())
                }
            }
        }

    fun ipv6Bits(): LongArray {
        val groups = IntArray(8) { if (random.nextInt(3) == 0) 0 else random.nextInt(0x10000) }
        var high = 0L
        var low = 0L
        for (i in 0 until 4) {
            high = (high shl 16) or groups[i].toLong()
            low = (low shl 16) or groups[i + 4].toLong()
        }
        return longArrayOf(high, low)
    }

    fun ipv6Forms(bits: LongArray): List<String> {
        val groups = (0 until 8).map { ((if (it < 4) bits[0] else bits[1]) ushr (48 - 16 * (it % 4)) and 0xFFFF).toInt() }
        val plain = groups.map { Integer.toHexString(it) }
        val forms = mutableListOf(groups.joinToString(":") { "%04x".format(it) }, plain.joinToString(":"))
        forms += plain.joinToString(":") { group -> group.map { if (random.nextBoolean()) it.uppercaseChar() else it }.joinToString("") }
        val zeroRuns = groups.indices.filter { groups[it] == 0 }
        if (zeroRuns.isNotEmpty()) {
            val start = zeroRuns.random(random)
            var end = start
            while (end + 1 < 8 && groups[end + 1] == 0 && random.nextInt(4) != 0) {
                end++
            }
            forms += plain.subList(0, start).joinToString(":") + "::" + plain.subList(end + 1, 8).joinToString(":")
        }
        val tail = "${groups[6] ushr 8}.${groups[6] and 0xFF}.${groups[7] ushr 8}.${groups[7] and 0xFF}"
        forms += plain.subList(0, 6).joinToString(":") + ":" + tail
        return forms
    }

    private fun scheme(): String = alpha.random(random) + chars(0, 6, alpha + digits + listOf('+', '-', '.'))

    private fun authority(): String =
        buildString {
            if (random.nextInt(4) == 0) append(encoded(0, 8, unreserved + subDelims + ':')).append('@')
            append(host())
            if (random.nextInt(3) == 0) append(':').append(chars(0, 6, digits))
        }

    private fun host(): String =
        when (random.nextInt(5)) {
            0 -> (1..4).joinToString(".") { random.nextInt(256).toString() }
            1 -> "[" + ipv6Forms(ipv6Bits()).random(random) + "]"
            2 -> "[v" + chars(1, 2, hex) + "." + chars(1, 6, unreserved + subDelims + ':') + "]"
            else -> encoded(0, 12, unreserved + subDelims)
        }

    private fun pathAbEmpty(): String = (0 until random.nextInt(4)).joinToString("") { "/" + segment(0) }

    private fun pathAbsolute(): String = "/" + if (random.nextBoolean()) pathRootless() else ""

    private fun pathRootless(): String = segment(1) + pathAbEmpty()

    private fun segment(minimum: Int): String = encoded(minimum, 8, pchar)

    private fun queryOrFragment(): String = encoded(0, 10, pchar + listOf('/', '?'))

    private fun encoded(
        minimum: Int,
        maximum: Int,
        alphabet: List<Char>,
    ): String =
        buildString {
            while (length < minimum || length < maximum && random.nextInt(maximum + 1) != 0) {
                if (random.nextInt(8) == 0) {
                    append('%').append(hex.random(random)).append(hex.random(random))
                } else {
                    append(alphabet.random(random))
                }
            }
        }

    private fun chars(
        minimum: Int,
        maximum: Int,
        alphabet: List<Char>,
    ): String = (0 until random.nextInt(minimum, maximum + 1)).map { alphabet.random(random) }.joinToString("")
}
