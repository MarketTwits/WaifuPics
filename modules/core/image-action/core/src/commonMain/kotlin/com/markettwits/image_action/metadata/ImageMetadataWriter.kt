package com.markettwits.image_action.metadata

import com.markettwits.image_action.api.ImageExportMetadata
import kotlinx.io.Buffer
import kotlinx.io.readByteArray
import kotlinx.io.writeIntLe

internal enum class ExportImageFormat(val extension: String, val mimeType: String) {
    JPEG("jpg", "image/jpeg"),
    PNG("png", "image/png"),
    WEBP("webp", "image/webp");

    companion object {
        fun detect(bytes: ByteArray): ExportImageFormat? = when {
            bytes.matchesAt(0, jpegSignature) -> JPEG
            bytes.matchesAt(0, pngSignature) -> PNG
            bytes.matchesAt(0, "RIFF".encodeToByteArray()) && bytes.matchesAt(8, "WEBP".encodeToByteArray()) -> WEBP
            else -> null
        }
    }
}

internal fun ExportImageFormat.withMetadata(bytes: ByteArray, metadata: ImageExportMetadata?): ByteArray {
    if (metadata == null) return bytes
    val xmp = metadata.xmp()
    val exif = metadata.exif()
    return when (this) {
        ExportImageFormat.JPEG -> jpegWithMetadata(bytes, xmp, exif)
        ExportImageFormat.PNG -> pngWithMetadata(bytes, xmp, exif)
        ExportImageFormat.WEBP -> webpWithMetadata(bytes, xmp, exif)
    }
}

private val jpegSignature = byteArrayOf(0xFF.toByte(), 0xD8.toByte())
private val pngSignature = byteArrayOf(0x89.toByte(), 80, 78, 71, 13, 10, 26, 10)
private val jpegExifHeader = "Exif\u0000\u0000".encodeToByteArray()
private val jpegXmpHeader = "http://ns.adobe.com/xap/1.0/\u0000".encodeToByteArray()
private val jpegExtendedXmpHeader = "http://ns.adobe.com/xmp/extension/\u0000".encodeToByteArray()
private val pngXmpKeyword = "XML:com.adobe.xmp\u0000".encodeToByteArray()

private fun jpegWithMetadata(bytes: ByteArray, xmp: ByteArray, exif: ByteArray?): ByteArray {
    val xmpFits = xmp.size <= 0xFFFF - 2 - jpegXmpHeader.size
    val output = Buffer()
    output.write(jpegSignature)
    var offset = jpegSignature.size
    var hasExif = false

    // The compressed scan is opaque. APP segments before SOS carry the metadata.
    while (offset < bytes.size && bytes.unsigned(offset) == 0xFF) {
        val start = offset
        while (offset < bytes.size && bytes.unsigned(offset) == 0xFF) offset++
        if (offset == bytes.size) break
        val marker = bytes.unsigned(offset++)
        if (marker == 0xDA) {
            if (!hasExif && exif != null) output.writeJpegApp1(jpegExifHeader, exif)
            if (xmpFits) output.writeJpegApp1(jpegXmpHeader, xmp)
            output.write(bytes, start, bytes.size)
            return output.readByteArray()
        }
        if (marker == 0x01) {
            output.write(bytes, start, offset)
            continue
        }
        if (marker == 0xD9 || bytes.size - offset < 2) break
        val length = (bytes.unsigned(offset) shl 8) or bytes.unsigned(offset + 1)
        if (length < 2 || length > bytes.size - offset) break
        val payload = offset + 2
        val end = offset + length
        val isExif = marker == 0xE1 && bytes.matchesAt(payload, jpegExifHeader, end)
        val isXmp = marker == 0xE1 && (bytes.matchesAt(payload, jpegXmpHeader, end) ||
            bytes.matchesAt(payload, jpegExtendedXmpHeader, end))
        hasExif = hasExif || isExif
        if (!isXmp || !xmpFits) output.write(bytes, start, end)
        offset = end
    }
    return bytes
}

private fun Buffer.writeJpegApp1(header: ByteArray, data: ByteArray) {
    writeByte(0xFF.toByte())
    writeByte(0xE1.toByte())
    writeShort((2 + header.size + data.size).toShort())
    write(header)
    write(data)
}

private fun pngWithMetadata(bytes: ByteArray, xmp: ByteArray, exif: ByteArray?): ByteArray {
    val chunks = Buffer()
    val headerEnd = pngSignature.size + 25 // IHDR contains exactly 13 data bytes.
    if (bytes.size < headerEnd || bytes.readInt(8, littleEndian = false) != 13 ||
        bytes.decodeToString(12, 16) != "IHDR") return bytes
    var offset = headerEnd
    var hasExif = false
    while (bytes.size - offset >= 12) {
        val length = bytes.readInt(offset, littleEndian = false)
        if (length < 0 || length > bytes.size - offset - 12) break
        val type = bytes.decodeToString(offset + 4, offset + 8)
        val end = offset + 12 + length
        when (type) {
            "IHDR" -> return bytes
            "eXIf" -> hasExif = true
            "IEND" -> {
                val output = Buffer()
                output.write(bytes, 0, headerEnd)
                output.writePngChunk("iTXt", pngXmpKeyword + ByteArray(4) + xmp)
                if (!hasExif && exif != null) output.writePngChunk("eXIf", exif)
                output.write(chunks, chunks.size)
                output.write(bytes, offset, bytes.size)
                return output.readByteArray()
            }
        }
        val isXmp = (type == "iTXt" || type == "tEXt" || type == "zTXt") &&
            bytes.matchesAt(offset + 8, pngXmpKeyword, end - 4)
        if (!isXmp) chunks.write(bytes, offset, end)
        offset = end
    }
    return bytes
}

private fun Buffer.writePngChunk(type: String, data: ByteArray) {
    val payload = type.encodeToByteArray() + data
    writeInt(data.size)
    write(payload)
    writeInt(payload.crc32())
}

internal fun ByteArray.crc32(): Int {
    var crc = -1
    for (byte in this) {
        crc = crc xor (byte.toInt() and 0xFF)
        repeat(8) { crc = (crc ushr 1) xor (0xEDB88320.toInt() and -(crc and 1)) }
    }
    return crc.inv()
}

private fun webpWithMetadata(bytes: ByteArray, xmp: ByteArray, exif: ByteArray?): ByteArray {
    if (bytes.size < 20 || bytes.readInt(4, littleEndian = true) != bytes.size - 8) return bytes
    val chunks = Buffer()
    var extendedHeader: ByteArray? = null
    var simpleHeader: ByteArray? = null
    var hasExif = false
    var offset = 12
    while (offset < bytes.size) {
        if (bytes.size - offset < 8) return bytes
        val length = bytes.readInt(offset + 4, littleEndian = true)
        val payload = offset + 8
        if (length < 0 || length > bytes.size - payload - (length and 1)) return bytes
        val end = payload + length + (length and 1)
        val type = bytes.decodeToString(offset, offset + 4)
        when (type) {
            "VP8X" -> {
                if (length != 10) return bytes
                extendedHeader = bytes.copyOfRange(payload, payload + length)
            }
            "VP8 ", "VP8L" -> if (extendedHeader == null) {
                simpleHeader = bytes.webpCanvasHeader(type, payload, length) ?: return bytes
            }
            "EXIF" -> hasExif = true
        }
        if (type != "VP8X" && type != "XMP ") chunks.write(bytes, offset, end)
        offset = end
    }
    val header = extendedHeader ?: simpleHeader ?: return bytes
    header[0] = (header[0].toInt() or 0x04 or (if (hasExif || exif != null) 0x08 else 0)).toByte()
    val webp = Buffer().apply {
        write("WEBP".encodeToByteArray())
        writeWebpChunk("VP8X", header)
        write(chunks, chunks.size)
        if (!hasExif && exif != null) writeWebpChunk("EXIF", exif)
        writeWebpChunk("XMP ", xmp)
    }
    return Buffer().apply {
        write("RIFF".encodeToByteArray())
        writeIntLe(webp.size.toInt())
        write(webp, webp.size)
    }.readByteArray()
}

private fun ByteArray.webpCanvasHeader(type: String, offset: Int, length: Int): ByteArray? {
    val width: Int
    val height: Int
    var flags = 0
    if (type == "VP8L") {
        if (length < 5 || unsigned(offset) != 0x2F) return null
        val bits = readInt(offset + 1, littleEndian = true)
        width = bits and 0x3FFF
        height = (bits ushr 14) and 0x3FFF
        if (bits and (1 shl 28) != 0) flags = 0x10
    } else {
        if (length < 10 || !matchesAt(offset + 3, byteArrayOf(0x9D.toByte(), 1, 0x2A))) return null
        width = ((unsigned(offset + 6) or (unsigned(offset + 7) shl 8)) and 0x3FFF) - 1
        height = ((unsigned(offset + 8) or (unsigned(offset + 9) shl 8)) and 0x3FFF) - 1
        if (width < 0 || height < 0) return null
    }
    // VP8X stores one less than each canvas dimension, little-endian.
    return byteArrayOf(flags.toByte(), 0, 0, 0,
        width.toByte(), (width ushr 8).toByte(), 0, height.toByte(), (height ushr 8).toByte(), 0)
}

private fun Buffer.writeWebpChunk(type: String, data: ByteArray) {
    write(type.encodeToByteArray())
    writeIntLe(data.size)
    write(data)
    if (data.size % 2 != 0) writeByte(0)
}

private fun ByteArray.unsigned(index: Int): Int = this[index].toInt() and 0xFF

private fun ByteArray.matchesAt(offset: Int, signature: ByteArray, limit: Int = size): Boolean =
    signature.size <= limit - offset && signature.indices.all { this[offset + it] == signature[it] }

private fun ByteArray.readInt(offset: Int, littleEndian: Boolean): Int {
    var result = 0
    for (index in 0..3) {
        val position = if (littleEndian) 3 - index else index
        result = (result shl 8) or unsigned(offset + position)
    }
    return result
}
