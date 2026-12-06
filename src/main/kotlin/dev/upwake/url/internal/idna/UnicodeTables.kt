package dev.upwake.url.internal.idna

import java.io.DataInputStream

internal enum class IdnaStatus { VALID, MAPPED, DEVIATION, DISALLOWED, IGNORED }

internal enum class BidiClass { L, R, AL, EN, ES, ET, AN, CS, NSM, BN, B, S, WS, ON, LRE, LRO, RLE, RLO, PDF, LRI, RLI, FSI, PDI }

internal enum class JoiningType { U, C, D, L, R, T }

internal class RangeTable(
    private val starts: IntArray,
    private val ends: IntArray,
    private val values: IntArray,
) {
    fun index(codePoint: Int): Int {
        var low = 0
        var high = starts.size - 1
        while (low <= high) {
            val middle = (low + high) ushr 1
            when {
                codePoint < starts[middle] -> high = middle - 1
                codePoint > ends[middle] -> low = middle + 1
                else -> return middle
            }
        }
        return -1
    }

    operator fun get(codePoint: Int): Int {
        val index = index(codePoint)
        return if (index < 0) 0 else values[index]
    }
}

internal class UnicodeTables private constructor(
    val version: String,
    private val idna: RangeTable,
    private val idnaStatus: Array<IdnaStatus>,
    private val mappingStart: IntArray,
    private val mappingLength: IntArray,
    private val mappingPool: IntArray,
    private val combiningClass: RangeTable,
    private val bidi: RangeTable,
    private val bidiClasses: Array<BidiClass>,
    private val joining: RangeTable,
    private val joiningTypes: Array<JoiningType>,
    private val marks: RangeTable,
    private val compositionExclusions: RangeTable,
    private val nfcQuickCheck: RangeTable,
    private val decompositions: Map<Int, IntArray>,
    private val compositions: Map<Long, Int>,
) {
    fun idnaStatus(codePoint: Int): IdnaStatus {
        val index = idna.index(codePoint)
        return if (index < 0) IdnaStatus.DISALLOWED else idnaStatus[index]
    }

    fun appendMapping(
        codePoint: Int,
        target: StringBuilder,
    ) {
        val index = idna.index(codePoint)
        for (i in mappingStart[index] until mappingStart[index] + mappingLength[index]) {
            target.appendCodePoint(mappingPool[i])
        }
    }

    fun combiningClass(codePoint: Int): Int = combiningClass[codePoint]

    fun bidiClass(codePoint: Int): BidiClass = bidiClasses[bidi[codePoint]]

    fun joiningType(codePoint: Int): JoiningType = joiningTypes[joining[codePoint]]

    fun isMark(codePoint: Int): Boolean = marks[codePoint] != 0

    /** `0` for NFC_QC=Yes, `1` for No, `2` for Maybe. */
    fun nfcQuickCheck(codePoint: Int): Int = nfcQuickCheck[codePoint]

    fun decomposition(codePoint: Int): IntArray? = decompositions[codePoint]

    fun composition(
        first: Int,
        second: Int,
    ): Int = compositions[pair(first, second)] ?: -1

    companion object {
        private const val RESOURCE = "/dev/upwake/url/data/unicode.bin"
        private const val MAGIC = 0x55564431

        val instance: UnicodeTables by lazy { load() }

        private fun pair(
            first: Int,
            second: Int,
        ): Long = (first.toLong() shl 21) or second.toLong()

        private fun load(): UnicodeTables {
            val stream =
                UnicodeTables::class.java.getResourceAsStream(RESOURCE)
                    ?: throw IllegalStateException("Data resource unicode.bin is missing")
            return try {
                DataInputStream(stream.buffered()).use(::read)
            } catch (e: java.io.IOException) {
                throw IllegalStateException("Data resource unicode.bin is corrupt", e)
            }
        }

        private fun read(input: DataInputStream): UnicodeTables {
            check(input.readInt() == MAGIC) { "Data resource unicode.bin has an unknown format" }
            val header = input.readUTF()
            val version =
                header.lineSequence().firstOrNull { it.startsWith("Version: ") }?.removePrefix("Version: ")
                    ?: throw IllegalStateException("Data resource unicode.bin has no version")
            val statuses = names(input).map { IdnaStatus.valueOf(it.uppercase()) }
            val count = varint(input)
            val starts = IntArray(count)
            val ends = IntArray(count)
            val status = IntArray(count)
            val mappingStart = IntArray(count)
            val mappingLength = IntArray(count)
            val pool = ArrayList<Int>()
            var previous = -1
            for (i in 0 until count) {
                starts[i] = previous + 1 + varint(input)
                ends[i] = starts[i] + varint(input)
                status[i] = input.readUnsignedByte()
                mappingStart[i] = pool.size
                mappingLength[i] = varint(input)
                repeat(mappingLength[i]) { pool += varint(input) }
                previous = ends[i]
            }
            val combiningClass = ranges(input)
            val bidiNames = names(input).map(BidiClass::valueOf)
            val bidi = ranges(input)
            val joiningNames = names(input).map(JoiningType::valueOf)
            val joining = ranges(input)
            val marks = ranges(input)
            val exclusions = ranges(input)
            val quickCheck = ranges(input)
            val decompositions = HashMap<Int, IntArray>()
            previous = -1
            repeat(varint(input)) {
                val codePoint = previous + 1 + varint(input)
                decompositions[codePoint] = IntArray(varint(input)) { varint(input) }
                previous = codePoint
            }
            check(input.read() == -1) { "Data resource unicode.bin has trailing data" }
            val compositions = HashMap<Long, Int>()
            decompositions.forEach { (codePoint, mapping) ->
                if (mapping.size == 2 && exclusions[codePoint] == 0) {
                    compositions[pair(mapping[0], mapping[1])] = codePoint
                }
            }
            return UnicodeTables(
                version,
                RangeTable(starts, ends, IntArray(count) { it }),
                Array(count) { statuses[status[it]] },
                mappingStart,
                mappingLength,
                pool.toIntArray(),
                combiningClass,
                bidi,
                bidiNames.toTypedArray(),
                joining,
                joiningNames.toTypedArray(),
                marks,
                exclusions,
                quickCheck,
                decompositions,
                compositions,
            )
        }

        private fun names(input: DataInputStream): List<String> = List(varint(input)) { input.readUTF() }

        private fun ranges(input: DataInputStream): RangeTable {
            val count = varint(input)
            val starts = IntArray(count)
            val ends = IntArray(count)
            val values = IntArray(count)
            var previous = -1
            for (i in 0 until count) {
                starts[i] = previous + 1 + varint(input)
                ends[i] = starts[i] + varint(input)
                values[i] = varint(input)
                previous = ends[i]
            }
            return RangeTable(starts, ends, values)
        }

        private fun varint(input: DataInputStream): Int {
            var result = 0
            var shift = 0
            while (true) {
                val byte = input.readUnsignedByte()
                result = result or ((byte and 0x7F) shl shift)
                if (byte < 0x80) {
                    return result
                }
                shift += 7
            }
        }
    }
}
