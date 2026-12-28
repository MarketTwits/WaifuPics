package com.markettwits.core_ui.components.image

import coil3.ImageLoader
import coil3.decode.Decoder
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import okio.BufferedSource
import okio.IOException

data class OriginalDimensions(val width: Int, val height: Int)

/** Read only the encoded header, before the decoder samples an image to fit its viewport. */
internal object DimensionProbe : Decoder.Factory {
    private val known = MutableStateFlow<Map<String, OriginalDimensions>>(emptyMap())
    fun lookup(url: String) = known.value[url]

    override fun create(result: SourceFetchResult, options: Options, imageLoader: ImageLoader): Decoder? {
        val key = options.diskCacheKey ?: return null
        if (lookup(key) != null) return null
        val dimensions = try {
            result.source.source().peek().readDimensions()
        } catch (_: IOException) {
            null
        } ?: return null
        known.update { old ->
            if (old[key] == dimensions) old
            else (if (old.size >= 256) old - old.keys.first() else old) + (key to dimensions)
        }
        // Leave the actual decode to Coil.
        return null
    }
}

fun originalDimensions(url: String): OriginalDimensions? = DimensionProbe.lookup(url)

internal fun BufferedSource.readDimensions(): OriginalDimensions? {
    fun u8() = readByte().toInt() and 255
    fun le16() = readShortLe().toInt() and 65535
    fun le24() = le16() or (u8() shl 16)
    fun be16() = readShort().toInt() and 65535
    fun dimensions(w: Int, h: Int) = if (w > 0 && h > 0) OriginalDimensions(w, h) else null
    if (!request(10)) return null
    when (be16()) {
        0x8950 -> {
            if (!request(22) || readUtf8(6) != "NG\r\n\u001a\n" || readInt() != 13 || readUtf8(4) != "IHDR") return null
            return dimensions(readInt(), readInt())
        }
        0x4749 -> {
            if (readUtf8(4) !in listOf("F87a", "F89a")) return null
            return dimensions(le16(), le16())
        }
        0x5249 -> {
            if (!request(28) || readUtf8(2) != "FF") return null
            skip(4)
            if (readUtf8(4) != "WEBP") return null
            val type = readUtf8(4)
            skip(4)
            return when (type) {
                "VP8X" -> { skip(4); dimensions(le24() + 1, le24() + 1) }
                "VP8 " -> { skip(6); dimensions(le16() and 16383, le16() and 16383) }
                "VP8L" -> {
                    if (u8() != 0x2f) return null
                    val bits = readIntLe()
                    dimensions((bits and 16383) + 1, ((bits ushr 14) and 16383) + 1)
                }
                else -> null
            }
        }
        0xffd8 -> {
            var budget = 512 * 1024
            while (budget > 4 && request(4)) {
                if (u8() != 255) return null
                var marker = u8()
                while (marker == 255 && --budget > 4 && request(3)) marker = u8()
                if (marker == 0xda || marker == 0xd9) return null
                val length = be16()
                if (length < 2 || length > budget || !request(length - 2L)) return null
                if (marker in 0xc0..0xcf && marker != 0xc4 && marker != 0xc8 && marker != 0xcc) {
                    if (length < 7) return null
                    skip(1)
                    val height = be16()
                    return dimensions(be16(), height)
                }
                skip(length - 2L)
                budget -= length + 2
            }
        }
    }
    return null
}
