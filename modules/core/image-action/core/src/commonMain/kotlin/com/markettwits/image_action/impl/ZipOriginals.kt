package com.markettwits.image_action.impl

import com.markettwits.image_action.metadata.crc32
import kotlinx.io.Buffer
import kotlinx.io.readByteArray
import kotlinx.io.writeIntLe
import kotlinx.io.writeShortLe

/** One download for browsers that cannot share a selection of files. Entries are stored verbatim. */
internal data class ZipEntry<T>(val name: String, val size: Int, val crc: Int, val content: T)

internal fun zipOriginals(images: List<OriginalImage>): ByteArray {
    val output = Buffer()
    writeZip(images.map { ZipEntry(it.fileName, it.bytes.size, it.bytes.crc32(), it.bytes) },
        { output.write(it) }, { output.write(it) })
    return output.readByteArray()
}

// Browser callers can interleave small headers and existing File objects without copying the album.
internal fun <T> writeZip(images: List<ZipEntry<T>>, header: (ByteArray) -> Unit, data: (T) -> Unit) {
    require(images.size <= 0xFFFF)
    val directory = Buffer()
    var offset = 0L
    for ((index, image) in images.withIndex()) {
        val name = "${index + 1}-${image.name}".encodeToByteArray()
        val local = Buffer()
        local.writeIntLe(0x04034B50)
        local.writeZipEntryFields(name.size, image.size, image.crc)
        local.write(name)
        directory.writeIntLe(0x02014B50)
        directory.writeShortLe(20)
        directory.writeZipEntryFields(name.size, image.size, image.crc)
        directory.writeShortLe(0)
        directory.writeShortLe(0)
        directory.writeShortLe(0)
        directory.writeIntLe(0)
        directory.writeIntLe(offset.toInt())
        directory.write(name)
        offset += local.size + image.size
        header(local.readByteArray())
        data(image.content)
    }
    val directorySize = directory.size
    require(offset + directorySize + 22 < 0xffffffffL)
    directory.writeIntLe(0x06054B50)
    directory.writeShortLe(0)
    directory.writeShortLe(0)
    repeat(2) { directory.writeShortLe(images.size.toShort()) }
    directory.writeIntLe(directorySize.toInt())
    directory.writeIntLe(offset.toInt())
    directory.writeShortLe(0)
    header(directory.readByteArray())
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
