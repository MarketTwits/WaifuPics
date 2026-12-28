package com.markettwits.core_ui.components.image

import okio.Buffer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class OriginalDimensionsTest {
    @Test
    fun headersAreReadWithoutConsumingTheDecoderSource() {
        val png = Buffer().writeInt(0x89504e47.toInt()).writeInt(0x0d0a1a0a)
            .writeInt(13).writeUtf8("IHDR").writeInt(4096).writeInt(2048)
        val jpg = Buffer().writeShort(0xffd8).writeShort(0xffe1).writeShort(4).writeShort(0)
            .writeShort(0xffc2).writeShort(7).writeByte(8).writeShort(2048).writeShort(4096)
        val webp = Buffer().writeUtf8("RIFF").writeIntLe(22).writeUtf8("WEBPVP8X")
            .writeIntLe(10).writeInt(0).writeShortLe(4095).writeByte(0).writeShortLe(2047).writeByte(0)
        val gif = Buffer().writeUtf8("GIF89a").writeShortLe(4096).writeShortLe(2048)
        listOf(png, jpg, webp, gif).forEach {
            val before = it.size
            assertEquals(OriginalDimensions(4096, 2048), it.peek().readDimensions())
            assertEquals(before, it.size)
        }
        assertNull(Buffer().writeUtf8("not an image").readDimensions())
        assertNull(Buffer().writeShort(0xffd8).writeShort(0xffe0).writeShort(65000).writeInt(0).readDimensions())
    }
}
