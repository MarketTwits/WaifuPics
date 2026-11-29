package com.markettwits.image_action.impl

import com.markettwits.image_action.api.ImageExportMetadata
import com.sun.net.httpserver.HttpServer
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.runBlocking
import java.net.InetSocketAddress
import java.util.Base64
import java.util.zip.ZipFile
import kotlin.io.path.createTempFile
import kotlin.io.path.writeBytes
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

class OriginalImageDownloaderTest {
    private val gif = Base64.getDecoder().decode(
        "R0lGODlhAgACAIEAAP8AAAAAAAAAAAAAACH/C05FVFNDQVBFMi4wAwEAAAAh+QQACgAAACwAAAAAAgACAAAIBgABCAQQEAAh" +
            "+QQBCgABACwAAAAAAgACAIEAAP8AAAAAAAAAAAAIBgABCAQQEAA7"
    )

    @Test
    fun downloaderPreservesOriginalAnimationAfterRedirect() = runBlocking<Unit> {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/preview.jpg") { exchange ->
            exchange.responseHeaders.add("Location", "/original.gif")
            exchange.sendResponseHeaders(302, -1)
            exchange.close()
        }
        server.createContext("/original.gif") { exchange ->
            exchange.responseHeaders.add("Content-Type", "application/octet-stream")
            exchange.sendResponseHeaders(200, gif.size.toLong())
            exchange.responseBody.use { it.write(gif) }
        }
        server.createContext("/missing.gif") { exchange ->
            exchange.sendResponseHeaders(404, -1)
            exchange.close()
        }
        server.start()
        try {
            HttpClient(OkHttp).use { client ->
                val downloader = OriginalImageDownloader(client)
                val base = "http://127.0.0.1:${server.address.port}"
                val original = downloader.download("$base/preview.jpg")
                assertEquals("original.gif", original.fileName)
                assertEquals("image/gif", original.mimeType)
                assertContentEquals(gif, original.bytes)
                assertSame(original.bytes, original.exportBytes(null))
                assertSame(original.bytes, original.exportBytes(ImageExportMetadata(42, 1L)))
                assertFailsWith<IllegalStateException> { downloader.download("$base/missing.gif") }
            }
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun zipFallbackKeepsEveryOriginalIncludingDuplicateNames() {
        val webp = Base64.getDecoder().decode("UklGRh4AAABXRUJQVlA4TBEAAAAvAgABEAdQiH7Up7SBiOh/AAA=")
        val originals = listOf(
            OriginalImage.fromResponse(gif, "image/jpeg", "猫.gif"),
            OriginalImage.fromResponse(webp, "image/jpeg", "猫.webp"),
            OriginalImage.fromResponse(gif, null, "猫.gif")
        )
        val file = createTempFile(suffix = ".zip")
        try {
            file.writeBytes(zipOriginals(originals))
            ZipFile(file.toFile()).use { zip ->
                assertEquals(originals.size, zip.size())
                originals.forEachIndexed { index, image ->
                    val entry = zip.getEntry("${index + 1}-${image.fileName}")
                    assertEquals(0, entry.method)
                    assertContentEquals(image.bytes, zip.getInputStream(entry).use { it.readBytes() })
                }
            }
        } finally {
            java.nio.file.Files.deleteIfExists(file)
        }
    }
}
