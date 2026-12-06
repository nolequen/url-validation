package dev.upwake.url.internal.parser

import dev.upwake.url.internal.ip.IpText
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction

internal object PercentDecoder {
    /**
     * Decodes the percent-encoding in `text[start, end)`, which the parser has already validated, as UTF-8.
     * Returns `null` if the octets are not valid UTF-8.
     */
    fun decode(
        text: String,
        start: Int = 0,
        end: Int = text.length,
    ): String? {
        val bytes = ByteArrayOutputStream(end - start)
        var index = start
        while (index < end) {
            if (text[index] == '%') {
                bytes.write((IpText.hex(text[index + 1]) shl 4) or IpText.hex(text[index + 2]))
                index += 3
                continue
            }
            var runEnd = index
            while (runEnd < end && text[runEnd] != '%') {
                runEnd++
            }
            bytes.writeBytes(text.substring(index, runEnd).toByteArray(Charsets.UTF_8))
            index = runEnd
        }
        val decoder =
            Charsets.UTF_8
                .newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
        return try {
            decoder.decode(ByteBuffer.wrap(bytes.toByteArray())).toString()
        } catch (_: CharacterCodingException) {
            null
        }
    }
}
