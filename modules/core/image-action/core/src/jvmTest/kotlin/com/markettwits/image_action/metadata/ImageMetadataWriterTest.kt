package com.markettwits.image_action.metadata

import com.markettwits.image_action.api.ImageExportMetadata
import org.w3c.dom.Element
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.StringReader
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64
import javax.imageio.ImageIO
import javax.xml.parsers.DocumentBuilderFactory
import org.xml.sax.InputSource
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class ImageMetadataWriterTest {
    private val metadata = ImageExportMetadata(
        id = 42,
        savedAt = 1_700_000_000_123,
        artist = "Мия & <Kai>",
        source = "https://example.test/art?x=1&y=2",
        tags = listOf("猫", "blue")
    )

    @Test
    fun jpegAndPngRetainPixelsAndEmbedFavoriteDate() {
        for (format in listOf(ExportImageFormat.JPEG, ExportImageFormat.PNG)) {
            val original = sampleImage(format)
            val exported = format.withMetadata(original, metadata)
            assertEquals(format, ExportImageFormat.detect(exported))
            assertContentEquals(pixels(original), pixels(exported))
            assertExifDate(exported)
            assertXmp(exported)
            assertContentEquals(exported, format.withMetadata(exported, metadata))
        }
    }

    @Test
    fun webpPreservesBitstreamAndAddsMetadataForLossyAndTransparentImages() {
        val fixtures = listOf(
            "UklGRi4AAABXRUJQVlA4ICIAAABQAQCdASoDAAUAAUAmJQBOgCgAAP77sCvtT7CO/AKVUAAA" to 0x0C,
            "UklGRh4AAABXRUJQVlA4TBEAAAAvAgABEAdQiH7Up7SBiOh/AAA=" to 0x1C
        )
        for ((fixture, flags) in fixtures) {
            val original = Base64.getDecoder().decode(fixture)
            val exported = ExportImageFormat.WEBP.withMetadata(original, metadata)
            assertEquals(ExportImageFormat.WEBP, ExportImageFormat.detect(exported))
            assertEquals(exported.size - 8, ByteBuffer.wrap(exported).order(ByteOrder.LITTLE_ENDIAN).getInt(4))
            assertEquals("VP8X", exported.decodeToString(12, 16))
            assertEquals(flags, exported[20].toInt())
            assertContentEquals(byteArrayOf(2, 0, 0, 4, 0, 0), exported.copyOfRange(24, 30))
            assertContentEquals(original.copyOfRange(12, original.size), exported.copyOfRange(30, original.size + 18))
            assertExifDate(exported)
            assertXmp(exported)
            assertContentEquals(exported, ExportImageFormat.WEBP.withMetadata(exported, metadata))
        }
    }

    @Test
    fun missingDateDoesNotBecomeExportTime() {
        val original = sampleImage(ExportImageFormat.PNG)
        assertSame(original, ExportImageFormat.PNG.withMetadata(original, null))
        val exported = ExportImageFormat.PNG.withMetadata(original, metadata.copy(savedAt = null))
        assertFalse(exported.decodeToString().contains("CreateDate"))
        assertFalse(exported.decodeToString().contains("eXIf"))
        assertTrue(exported.decodeToString().contains("Nekos API:42"))
    }

    private fun sampleImage(format: ExportImageFormat): ByteArray = ByteArrayOutputStream().use { stream ->
        val image = BufferedImage(3, 5, BufferedImage.TYPE_INT_RGB)
        image.setRGB(2, 4, 0x3F5DAB)
        assertTrue(ImageIO.write(image, format.extension, stream))
        stream.toByteArray()
    }

    private fun pixels(bytes: ByteArray): IntArray {
        val image = assertNotNull(ImageIO.read(bytes.inputStream()))
        return image.getRGB(0, 0, image.width, image.height, null, 0, image.width)
    }

    private fun assertExifDate(bytes: ByteArray) {
        val header = byteArrayOf(0x49, 0x49, 42, 0, 8, 0, 0, 0)
        val start = bytes.indices.first { bytes.copyOfRange(it, minOf(it + header.size, bytes.size)).contentEquals(header) }
        val tiff = ByteBuffer.wrap(bytes, start, bytes.size - start).slice().order(ByteOrder.LITTLE_ENDIAN)
        val ifd0 = tiff.getInt(4)
        assertEquals(0x8769, tiff.getShort(ifd0 + 2).toInt() and 0xFFFF)
        val exif = tiff.getInt(ifd0 + 10)
        val tags = (0 until tiff.getShort(exif)).associate { index ->
            val entry = exif + 2 + index * 12
            val size = tiff.getInt(entry + 4)
            val offset = if (size <= 4) entry + 8 else tiff.getInt(entry + 8)
            (tiff.getShort(entry).toInt() and 0xFFFF) to bytes.decodeToString(start + offset, start + offset + size)
        }
        assertEquals("2023:11:14 22:13:20\u0000", tags[0x9003])
        assertEquals("+00:00\u0000", tags[0x9011])
        assertEquals("123\u0000", tags[0x9291])
    }

    private fun assertXmp(bytes: ByteArray) {
        val xmp = bytes.decodeToString().substringAfter("<x:xmpmeta").substringBefore("</x:xmpmeta>")
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        val document = factory.newDocumentBuilder().parse(InputSource(StringReader("<x:xmpmeta$xmp</x:xmpmeta>")))
        fun value(namespace: String, tag: String): Element = document.getElementsByTagNameNS(namespace, tag).item(0) as Element
        val dc = "http://purl.org/dc/elements/1.1/"
        assertEquals("2023-11-14T22:13:20.123Z", value("http://ns.adobe.com/xap/1.0/", "CreateDate").textContent)
        assertEquals(metadata.artist, value(dc, "creator").textContent)
        assertEquals(metadata.source, value(dc, "source").textContent)
        assertEquals("猫blue", value(dc, "subject").textContent)
    }
}
