package dev.upwake.url.internal.idna

import dev.upwake.url.idna.IdnaError
import dev.upwake.url.idna.IdnaFlag
import dev.upwake.url.idna.IdnaOptions
import dev.upwake.url.idna.Punycode

internal class Uts46Label(
    var unicode: String,
) {
    var ascii: String = unicode
    val errors: MutableSet<IdnaError> = LinkedHashSet()

    /** The first code point that caused [IdnaError.V7] or [IdnaError.U1], or -1. */
    var offending: Int = -1
}

internal class Uts46Result(
    val labels: List<Uts46Label>,
    val domainErrors: Set<IdnaError>,
) {
    val errors: Set<IdnaError> get() = domainErrors + labels.flatMap { it.errors }

    fun unicode(): String = labels.joinToString(".") { it.unicode }

    fun ascii(): String = labels.joinToString(".") { it.ascii }
}

/**
 * UTS #46 nontransitional processing on the bundled Unicode data.
 */
internal object Uts46 {
    private const val ZWNJ = 0x200C
    private const val ZWJ = 0x200D
    private const val VIRAMA = 9
    private const val MAX_LABEL = 63
    private val rtlAllowed =
        setOf(
            BidiClass.R,
            BidiClass.AL,
            BidiClass.AN,
            BidiClass.EN,
            BidiClass.ES,
            BidiClass.CS,
            BidiClass.ET,
            BidiClass.ON,
            BidiClass.BN,
            BidiClass.NSM,
        )
    private val ltrAllowed =
        setOf(BidiClass.L, BidiClass.EN, BidiClass.ES, BidiClass.CS, BidiClass.ET, BidiClass.ON, BidiClass.BN, BidiClass.NSM)

    fun toUnicode(
        input: String,
        options: IdnaOptions,
    ): Uts46Result = process(input, options, limitPunycode = false)

    fun toAscii(
        input: String,
        options: IdnaOptions,
    ): Uts46Result {
        val processed = process(input, options, limitPunycode = options.has(IdnaFlag.VERIFY_DNS_LENGTH))
        val domainErrors = LinkedHashSet(processed.domainErrors)
        processed.labels.forEach { label ->
            if (label.unicode.any { it.code >= 0x80 }) {
                val encoded = Punycode.encodeOrNull(label.unicode)
                if (encoded == null) {
                    label.errors += IdnaError.A3
                } else {
                    label.ascii = "xn--$encoded"
                }
            }
        }
        if (options.has(IdnaFlag.VERIFY_DNS_LENGTH)) {
            val labels = processed.labels
            val withoutRoot = if (labels.size > 1 && labels.last().ascii.isEmpty()) labels.dropLast(1) else labels
            val length = withoutRoot.sumOf { it.ascii.length } + withoutRoot.size - 1
            if (length !in 1..253) {
                domainErrors += IdnaError.A4_1
            }
            labels.forEach { if (it.ascii.length !in 1..63) it.errors += IdnaError.A4_2 }
        }
        return Uts46Result(processed.labels, domainErrors)
    }

    /**
     * With [limitPunycode], an `xn--` label longer than 63 characters gets [IdnaError.A4_2] without decoding: its
     * ASCII form cannot fit DNS limits, and decoding very long labels is quadratic.
     */
    private fun process(
        input: String,
        options: IdnaOptions,
        limitPunycode: Boolean,
    ): Uts46Result {
        val tables = UnicodeTables.instance
        val mapped = StringBuilder(input.length)
        var index = 0
        while (index < input.length) {
            val c = input.codePointAt(index)
            when (tables.idnaStatus(c)) {
                IdnaStatus.MAPPED -> tables.appendMapping(c, mapped)
                IdnaStatus.IGNORED -> Unit
                else -> mapped.appendCodePoint(c)
            }
            index += Character.charCount(c)
        }
        val normalized = Nfc.normalize(mapped.toString())
        val labels = normalized.split('.').map(::Uts46Label)
        labels.forEach { convertAndValidate(it, options, tables, limitPunycode) }
        if (options.has(IdnaFlag.CHECK_BIDI) && labels.any { isBidiLabel(it.unicode, tables) }) {
            labels.forEach { checkBidi(it, tables) }
        }
        val domainErrors = LinkedHashSet<IdnaError>()
        if (normalized.isEmpty() || labels.dropLast(1).any { it.unicode.isEmpty() }) {
            domainErrors += IdnaError.X4_2
        }
        return Uts46Result(labels, domainErrors)
    }

    private fun convertAndValidate(
        label: Uts46Label,
        options: IdnaOptions,
        tables: UnicodeTables,
        limitPunycode: Boolean,
    ) {
        val text = label.unicode
        if (!text.startsWith("xn--")) {
            validate(label, options, tables, punycode = false)
            return
        }
        if (limitPunycode && text.length > MAX_LABEL) {
            label.errors += IdnaError.A4_2
            return
        }
        if (text.any { it.code >= 0x80 }) {
            label.errors += IdnaError.P4
            return
        }
        val decoded = Punycode.decodeOrNull(text.substring(4))
        if (decoded == null) {
            if (!options.has(IdnaFlag.IGNORE_INVALID_PUNYCODE)) {
                label.errors += IdnaError.P4
            }
            return
        }
        label.unicode = decoded
        if (decoded.isEmpty() || decoded.all { it.code < 0x80 }) {
            label.errors += IdnaError.P4
        }
        validate(label, options, tables, punycode = true)
    }

    private fun validate(
        label: Uts46Label,
        options: IdnaOptions,
        tables: UnicodeTables,
        punycode: Boolean,
    ) {
        val text = label.unicode
        if (text.isEmpty()) {
            return
        }
        val errors = label.errors
        if (punycode && !Nfc.isNormalized(text)) {
            errors += IdnaError.V1
        }
        if (options.has(IdnaFlag.CHECK_HYPHENS)) {
            if (text.length >= 4 && text[2] == '-' && text[3] == '-') {
                errors += IdnaError.V2
            }
            if (text.startsWith('-') || text.endsWith('-')) {
                errors += IdnaError.V3
            }
        } else if (text.startsWith("xn--")) {
            errors += IdnaError.V4
        }
        if ('.' in text) {
            errors += IdnaError.V5
        }
        if (tables.isMark(text.codePointAt(0))) {
            errors += IdnaError.V6
        }
        val std3 = options.has(IdnaFlag.USE_STD3_ASCII_RULES)
        var index = 0
        while (index < text.length) {
            val c = text.codePointAt(index)
            val status = tables.idnaStatus(c)
            if (status != IdnaStatus.VALID && status != IdnaStatus.DEVIATION) {
                errors += IdnaError.V7
                if (label.offending < 0) label.offending = c
            } else if (std3 && c < 0x80 && !(c in 'a'.code..'z'.code || c in '0'.code..'9'.code || c == '-'.code)) {
                errors += IdnaError.U1
                if (label.offending < 0) label.offending = c
            }
            index += Character.charCount(c)
        }
        if (options.has(IdnaFlag.CHECK_JOINERS)) {
            checkJoiners(label, tables)
        }
    }

    private fun checkJoiners(
        label: Uts46Label,
        tables: UnicodeTables,
    ) {
        val codePoints = label.unicode.codePoints().toArray()
        for (i in codePoints.indices) {
            val c = codePoints[i]
            if (c != ZWNJ && c != ZWJ) {
                continue
            }
            if (i > 0 && tables.combiningClass(codePoints[i - 1]) == VIRAMA) {
                continue
            }
            if (c == ZWJ) {
                label.errors += IdnaError.C2
                continue
            }
            if (!joinsBefore(codePoints, i, tables) || !joinsAfter(codePoints, i, tables)) {
                label.errors += IdnaError.C1
            }
        }
    }

    private fun joinsBefore(
        codePoints: IntArray,
        index: Int,
        tables: UnicodeTables,
    ): Boolean {
        var i = index - 1
        while (i >= 0 && tables.joiningType(codePoints[i]) == JoiningType.T) {
            i--
        }
        return i >= 0 && tables.joiningType(codePoints[i]).let { it == JoiningType.L || it == JoiningType.D }
    }

    private fun joinsAfter(
        codePoints: IntArray,
        index: Int,
        tables: UnicodeTables,
    ): Boolean {
        var i = index + 1
        while (i < codePoints.size && tables.joiningType(codePoints[i]) == JoiningType.T) {
            i++
        }
        return i < codePoints.size && tables.joiningType(codePoints[i]).let { it == JoiningType.R || it == JoiningType.D }
    }

    private fun isBidiLabel(
        text: String,
        tables: UnicodeTables,
    ): Boolean = text.codePoints().anyMatch { tables.bidiClass(it).let { c -> c == BidiClass.R || c == BidiClass.AL || c == BidiClass.AN } }

    private fun checkBidi(
        label: Uts46Label,
        tables: UnicodeTables,
    ) {
        val classes =
            label.unicode
                .codePoints()
                .toArray()
                .map(tables::bidiClass)
        if (classes.isEmpty()) {
            return
        }
        val first = classes.first()
        if (first != BidiClass.L && first != BidiClass.R && first != BidiClass.AL) {
            label.errors += IdnaError.B1
        }
        val last = classes.lastOrNull { it != BidiClass.NSM }
        if (first == BidiClass.R || first == BidiClass.AL) {
            if (classes.any { it !in rtlAllowed }) {
                label.errors += IdnaError.B2
            }
            if (last != BidiClass.R && last != BidiClass.AL && last != BidiClass.EN && last != BidiClass.AN) {
                label.errors += IdnaError.B3
            }
            if (BidiClass.EN in classes && BidiClass.AN in classes) {
                label.errors += IdnaError.B4
            }
        } else {
            if (classes.any { it !in ltrAllowed }) {
                label.errors += IdnaError.B5
            }
            if (last != BidiClass.L && last != BidiClass.EN) {
                label.errors += IdnaError.B6
            }
        }
    }
}
