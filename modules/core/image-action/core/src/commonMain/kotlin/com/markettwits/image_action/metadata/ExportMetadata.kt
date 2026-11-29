package com.markettwits.image_action.metadata

import com.markettwits.image_action.api.ImageExportMetadata
import kotlinx.io.Buffer
import kotlinx.io.readByteArray
import kotlinx.io.writeIntLe
import kotlinx.io.writeShortLe
import kotlin.time.Instant

internal fun ImageExportMetadata.xmp(): ByteArray = buildString {
    append(
        """
        <x:xmpmeta xmlns:x="adobe:ns:meta/">
          <rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#">
            <rdf:Description rdf:about="" xmlns:xmp="http://ns.adobe.com/xap/1.0/"
              xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:photoshop="http://ns.adobe.com/photoshop/1.0/">
        """.trimIndent()
    )
    savedAt?.let {
        val date = Instant.fromEpochMilliseconds(it).toString()
        append("<xmp:CreateDate>$date</xmp:CreateDate><photoshop:DateCreated>$date</photoshop:DateCreated>")
    }
    append("<xmp:CreatorTool>WaifuPics</xmp:CreatorTool>")
    append("<dc:identifier>Nekos API:$id</dc:identifier>")
    artist?.let { append("<dc:creator><rdf:Seq><rdf:li>${it.xmlText()}</rdf:li></rdf:Seq></dc:creator>") }
    source?.let { append("<dc:source>${it.xmlText()}</dc:source>") }
    if (tags.isNotEmpty()) {
        append("<dc:subject><rdf:Bag>")
        tags.forEach { append("<rdf:li>${it.xmlText()}</rdf:li>") }
        append("</rdf:Bag></dc:subject>")
    }
    append("</rdf:Description></rdf:RDF></x:xmpmeta>")
}.encodeToByteArray()

private fun String.xmlText(): String = buildString {
    for (character in this@xmlText) {
        when (character) {
            '&' -> append("&amp;")
            '<' -> append("&lt;")
            '>' -> append("&gt;")
            else -> if (character in ' '..'\uFFFD' || character == '\t' || character == '\n' ||
                character == '\r') append(character)
        }
    }
}

internal fun ImageExportMetadata.exif(): ByteArray? {
    val instant = savedAt?.let(Instant::fromEpochMilliseconds)?.toString() ?: return null
    if (instant.indexOf('T') != 10) return null // EXIF uses a four-digit year.
    val date = instant.substring(0, 10).replace('-', ':') + ' ' + instant.substring(11, 19) + '\u0000'
    val offset = "+00:00\u0000"
    val subseconds = instant.substring(19).removePrefix(".").removeSuffix("Z").padEnd(3, '0') + '\u0000'

    return Buffer().apply {
        write("II".encodeToByteArray())
        writeShortLe(42)
        writeIntLe(8) // TIFF header points to IFD0.
        writeShortLe(1)
        writeShortLe(0x8769.toShort()) // ExifIFD pointer.
        writeShortLe(4) // LONG
        writeIntLe(1)
        val exifDirectory = 26
        writeIntLe(exifDirectory)
        writeIntLe(0) // No thumbnail IFD.

        val tagCount = 4
        var valueOffset = exifDirectory + 2 + tagCount * 12 + 4
        writeShortLe(tagCount.toShort())
        writeShortLe(0x9000.toShort()) // ExifVersion
        writeShortLe(7) // UNDEFINED
        writeIntLe(4)
        write("0232".encodeToByteArray())
        for ((tag, value) in listOf(0x9003 to date, 0x9011 to offset, 0x9291 to subseconds)) {
            writeShortLe(tag.toShort())
            writeShortLe(2) // ASCII
            writeIntLe(value.length)
            if (value.length <= 4) {
                write(value.padEnd(4, '\u0000').encodeToByteArray())
            } else {
                writeIntLe(valueOffset)
                valueOffset += value.length
            }
        }
        writeIntLe(0)
        write(date.encodeToByteArray())
        write(offset.encodeToByteArray())
    }.readByteArray()
}
