package com.markettwits.image_action.impl

import com.markettwits.image_action.metadata.crc32
import kotlinx.io.Buffer
import kotlinx.io.readByteArray
import kotlinx.io.writeIntLe
import kotlinx.io.writeShortLe

/** One download for browsers that cannot share a selection of files. Entries are stored verbatim. */
internal fun zipOriginals(images: List<OriginalImage>): ByteArray {
    require(images.size <= 0xFFFF)
    val output = Buffer()
    val directory = Buffer()
    for ((index, image) in images.withIndex()) {
        val name = "${index + 1}-${image.fileName}".encodeToByteArray()
        val crc = image.bytes.crc32()
        val offset = output.size.toInt()
        output.writeIntLe(0x04034B50)
        output.writeZipEntryFields(name.size, image.bytes.size, crc)
        output.write(name)
        output.write(image.bytes)

        directory.writeIntLe(0x02014B50)
        directory.writeShortLe(20) // ZIP version made by.
        directory.writeZipEntryFields(name.size, image.bytes.size, crc)
        directory.writeShortLe(0) // Comment length.
        directory.writeShortLe(0) // Disk number.
        directory.writeShortLe(0) // Internal file attributes.
        directory.writeIntLe(0) // External file attributes.
        directory.writeIntLe(offset)
        directory.write(name)
    }

    val directoryOffset = output.size.toInt()
    val directorySize = directory.size.toInt()
    output.write(directory, directory.size)
    output.writeIntLe(0x06054B50)
    output.writeShortLe(0) // Current disk.
    output.writeShortLe(0) // Disk containing the directory.
    repeat(2) { output.writeShortLe(images.size.toShort()) }
    output.writeIntLe(directorySize)
    output.writeIntLe(directoryOffset)
    output.writeShortLe(0) // Comment length.
    return output.readByteArray()
}

private fun Buffer.writeZipEntryFields(nameSize: Int, size: Int, crc: Int) {
    writeShortLe(20) // Version needed to extract.
    writeShortLe(0x0800) // UTF-8 filename.
    writeShortLe(0) // Stored, with no compression.
    writeShortLe(0) // DOS time.
    writeShortLe(0x21) // January 1, 1980, the minimum DOS date.
    writeIntLe(crc)
    repeat(2) { writeIntLe(size) }
    writeShortLe(nameSize.toShort())
    writeShortLe(0) // Extra field length.
}
