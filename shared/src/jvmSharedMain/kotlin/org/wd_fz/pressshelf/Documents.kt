package org.wd_fz.pressshelf

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

fun exportDocx(handout: Handout): ByteArray {
    val output = ByteArrayOutputStream()
    ZipOutputStream(output).use { zip ->
        handout.parts().forEach { (path, content) ->
            zip.putNextEntry(ZipEntry(path).apply { time = 946684800000L })
            zip.write(content.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
    }
    return output.toByteArray()
}

/** The caller owns the stream, including streams returned by content providers. */
fun readPlainText(input: InputStream): String {
    val data = ByteArrayOutputStream()
    val chunk = ByteArray(8192)
    while (true) {
        val n = input.read(chunk)
        if (n < 0) break
        if (data.size() + n > MAX_TEXT_BYTES) throw UserError("Choose a text file up to 1 MiB.")
        data.write(chunk, 0, n)
    }
    val bytes = data.toByteArray()
    val isUtf16 = bytes.size > 1 && (
        (bytes[0].toInt() == -1 && bytes[1].toInt() == -2) ||
            (bytes[0].toInt() == -2 && bytes[1].toInt() == -1)
        )
    val charset = if (isUtf16) Charsets.UTF_16 else Charsets.UTF_8
    val text = try {
        charset.newDecoder().decode(ByteBuffer.wrap(bytes)).toString().removePrefix("\uFEFF")
    } catch (_: CharacterCodingException) {
        throw UserError("Save the text as UTF-8 or UTF-16 with a byte order mark.")
    }
    if ('\u0000' in text) throw UserError("Choose a plain text file.")
    if (text.isBlank()) throw UserError("The selected text file is empty.")
    return text.replace("\r\n", "\n").replace('\r', '\n')
}
