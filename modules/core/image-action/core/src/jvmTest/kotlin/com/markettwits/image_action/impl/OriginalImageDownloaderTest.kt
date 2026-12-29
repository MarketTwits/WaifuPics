package com.markettwits.image_action.impl

import coil3.disk.DiskCache
import okio.Path.Companion.toOkioPath
import java.nio.file.Files
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import com.markettwits.image_action.api.*
import kotlin.test.assertTrue
import kotlin.test.assertNull
import java.util.concurrent.atomic.AtomicInteger
import com.sun.net.httpserver.HttpServer
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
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

    @Test fun clipboardCarriesPixelsAndNoPath() {
        val clipboard = java.awt.datatransfer.Clipboard("Private test")
        clipboard.setContents(clipboardImage(gif), null)
        val pixels = clipboard.getData(java.awt.datatransfer.DataFlavor.imageFlavor) as java.awt.image.BufferedImage
        assertEquals(2, pixels.width)
        assertEquals(2, pixels.height)
        assertEquals(0xffff0000.toInt(), pixels.getRGB(0, 0))
        assertTrue(!clipboard.isDataFlavorAvailable(java.awt.datatransfer.DataFlavor.stringFlavor))
    }

    @Test fun cacheFillIsSharedBetweenIndependentConsumers() = runBlocking {
        val root = Files.createTempDirectory("wp-shared")
        val disk = DiskCache.Builder().directory(root.toOkioPath()).maxSizeBytes(1024 * 1024).build()
        val url = "https://example.invalid/fixture.gif"
        try {
            HttpClient(OkHttp).use { client ->
                val downloader = OriginalImageDownloader(client, OriginalCache { disk })
                lateinit var export: Deferred<OriginalImage>
                OriginalRequests.forUrl(url) {
                    export = async(start = CoroutineStart.UNDISPATCHED) { downloader.download(url) }
                    val editor = checkNotNull(disk.openEditor(url))
                    disk.fileSystem.write(editor.metadata) {}
                    disk.fileSystem.write(editor.data) { write(gif) }
                    editor.commit()
                }
                assertContentEquals(gif, export.await().bytes)
            }
        } finally {
            disk.shutdown()
            root.toFile().deleteRecursively()
        }
    }

    @Test fun adaptivePreloadHasHysteresisAndRecovers() {
        assertEquals(Prefetch.Fast, Prefetch.Normal.after(200))
        assertEquals(Prefetch.Fast, Prefetch.Fast.after(500))
        assertEquals(Prefetch.Normal, Prefetch.Fast.after(900))
        assertEquals(0, Prefetch.Normal.after(3000).neighbours)
        assertEquals(Prefetch.Slow, Prefetch.Slow.after(1900))
        assertEquals(Prefetch.Normal, Prefetch.Slow.after(900))
    }

    @Test fun backgroundTrimKeepsBudgetAndAllowsNewOriginals() = runBlocking {
        val cache = OriginalCache()
        val image = OriginalImage(gif, checkNotNull(OriginalInfo.detect(gif, null, "one.gif")))
        cache.setLimit(8)
        cache.put("one", image)
        assertEquals(gif.size.toLong() * 2, cache.cachedBytes(sequenceOf("one", "one")))
        assertNull(cache.cachedBytes(sequenceOf("one", "missing")))
        assertEquals(gif.size.toLong(), cache.usage.value.memoryBytes)
        cache.releaseMemory()
        assertNull(cache.get("one"))
        assertEquals(0L, cache.usage.value.memoryBytes)
        assertEquals(8, cache.usage.value.limitMiB)
        cache.put("two", image)
        assertSame(image, cache.get("two"))
    }

    @Test
    fun offlineCopiesSurviveRestartAndCacheEvictionAndSkipExistingOnRetry() = runBlocking<Unit> {
        val root = Files.createTempDirectory("wp-offline")
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val requests = AtomicInteger()
        server.createContext("/image") { exchange ->
            requests.incrementAndGet()
            exchange.sendResponseHeaders(200, gif.size.toLong())
            exchange.responseBody.use { it.write(gif) }
        }
        server.createContext("/bad") { exchange ->
            exchange.sendResponseHeaders(503, -1)
            exchange.close()
        }
        server.start()
        val base = "http://127.0.0.1:${server.address.port}"
        val urls = listOf("$base/image", "$base/bad", "$base/image")
        try {
            HttpClient(OkHttp).use { client ->
                val cache = OriginalCache()
                val files = OfflineDirectory(okio.FileSystem.SYSTEM, root.toOkioPath())
                val library = OfflineOriginals(OriginalImageDownloader(client, cache, files), files)
                val events = mutableListOf<Int>()
                assertEquals(1, library.prepare(urls) { done, _ -> events.add(done) })
                assertEquals(listOf(0, 1, 2), events)
                assertEquals(OfflineUsage(1, 2, gif.size.toLong()), library.usage(urls))
                cache.refresh(clear = true)
                assertEquals(1, library.prepare(urls) { _, total -> assertEquals(1, total) })
                assertEquals(1, requests.get())
                server.stop(0)
                val reopened = OfflineDirectory(okio.FileSystem.SYSTEM, root.toOkioPath())
                val downloader = OriginalImageDownloader(client, offline = reopened)
                val output = okio.Buffer()
                downloader.copyOriginal(urls.first(), output)
                assertContentEquals(gif, output.readByteArray())
                assertContentEquals(gif, downloader.download(urls.first()).bytes)
                library.clear()
                assertEquals(OfflineUsage(0, 2, 0), library.usage(urls))
            }
        } finally {
            server.stop(0)
            root.toFile().deleteRecursively()
        }
    }

    @Test
    fun cancellingOfflinePreparationPreservesCompletedOriginals() = runBlocking<Unit> {
        val root = Files.createTempDirectory("wp-offline-cancel")
        try {
            HttpClient(OkHttp).use { client ->
                val cache = OriginalCache()
                val files = OfflineDirectory(okio.FileSystem.SYSTEM, root.toOkioPath())
                val library = OfflineOriginals(OriginalImageDownloader(client, cache, files), files)
                val urls = listOf("https://example.com/1.gif", "https://example.com/2.gif")
                val original = OriginalImage(gif, checkNotNull(OriginalInfo.detect(gif, null, "test.gif")))
                urls.forEach { cache.put(it, original) }
                val job = launch {
                    library.prepare(urls) { done, _ -> if (done == 1) cancel() }
                }
                job.join()
                assertTrue(job.isCancelled)
                assertEquals(1, library.usage(urls).available)
                assertEquals(0, library.prepare(urls) { _, total -> assertEquals(1, total) })
                assertEquals(2, library.usage(urls).available)
            }
        } finally {
            root.toFile().deleteRecursively()
        }
    }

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
    fun diskEntriesSurviveNewDownloaderAndClearingReallyEvicts() = runBlocking<Unit> {
        val root = Files.createTempDirectory("wp-cache")
        val disk = DiskCache.Builder().directory(root.toOkioPath()).maxSizeBytes(1024 * 1024).build()
        val requests = AtomicInteger()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/art.gif") { exchange ->
            requests.incrementAndGet()
            exchange.sendResponseHeaders(200, gif.size.toLong())
            exchange.responseBody.use { it.write(gif) }
        }
        server.start()
        try {
            HttpClient(OkHttp).use { client ->
                val url = "http://127.0.0.1:${server.address.port}/art.gif"
                val cache = OriginalCache { disk }
                val downloader = OriginalImageDownloader(client, cache)
                coroutineScope {
                    List(6) { async { assertContentEquals(gif, downloader.download(url).bytes) } }.awaitAll()
                }
                assertEquals(1, requests.get())
                cache.setLimit(0)
                assertEquals(gif.size.toLong(), cache.cachedBytes(sequenceOf(url)))
                assertEquals(0L, cache.usage.value.memoryBytes)
                assertContentEquals(gif, OriginalImageDownloader(client, OriginalCache { disk }).download(url).bytes)
                assertEquals(1, requests.get())
                cache.refresh(clear = true)
                assertNull(disk.openSnapshot(url))
                assertNull(cache.cachedBytes(sequenceOf(url)))
                assertContentEquals(gif, downloader.download(url).bytes)
                assertEquals(2, requests.get())
            }
        } finally {
            server.stop(0)
            disk.shutdown()
            root.toFile().deleteRecursively()
        }
    }

    @Test
    fun interruptedResponseIsDiscardedAndConcurrentRetriesShareTheRecoveredOriginal() = runBlocking<Unit> {
        val root = Files.createTempDirectory("wp-handover")
        val disk = DiskCache.Builder().directory(root.toOkioPath()).maxSizeBytes(1024 * 1024).build()
        val count = AtomicInteger()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val data = gif + ByteArray(96 * 1024)
        server.createContext("/delayed.gif") { exchange ->
            val interrupted = count.incrementAndGet() == 1
            exchange.sendResponseHeaders(200, data.size.toLong())
            try {
                exchange.responseBody.write(data, 0, 4096)
                exchange.responseBody.flush()
                if (!interrupted) {
                    Thread.sleep(100)
                    exchange.responseBody.write(data, 4096, data.size - 4096)
                }
            } finally {
                exchange.close()
            }
        }
        server.start()
        try {
            HttpClient(OkHttp).use { client ->
                val url = "http://127.0.0.1:${server.address.port}/delayed.gif"
                val cache = OriginalCache { disk }
                val downloader = OriginalImageDownloader(client, cache)
                withTimeout(15_000) {
                    val failed = runCatching { downloader.download(url) }.exceptionOrNull()
                    assertTrue(failed != null && failed !is CancellationException)
                    assertNull(cache.get(url))
                    assertNull(disk.openSnapshot(url))
                    val originals = List(8) { async { downloader.download(url) } }.awaitAll()
                    originals.forEach { assertContentEquals(data, it.bytes) }
                    assertEquals(2, count.get())
                }
            }
        } finally {
            server.stop(0)
            disk.shutdown()
            root.toFile().deleteRecursively()
        }
    }

    @Test
    fun streamedOriginalIsCachedOnlyAfterACompleteResponse() = runBlocking<Unit> {
        val root = Files.createTempDirectory("wp-stream")
        val disk = DiskCache.Builder().directory(root.toOkioPath()).maxSizeBytes(1024 * 1024).build()
        val requests = AtomicInteger()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val data = gif + ByteArray(150000) { (it % 250).toByte() }
        server.createContext("/art.gif") { exchange ->
            val first = requests.incrementAndGet() == 1
            exchange.sendResponseHeaders(if (first) 206 else 200, data.size.toLong())
            exchange.responseBody.use { it.write(data) }
        }
        server.start()
        try {
            HttpClient(OkHttp).use { client ->
                val url = "http://127.0.0.1:${server.address.port}/art.gif"
                val downloader = OriginalImageDownloader(client, OriginalCache { disk })
                assertFailsWith<IllegalStateException> { downloader.copyOriginal(url, okio.Buffer()) }
                assertNull(disk.openSnapshot(url))
                repeat(2) {
                    val destination = okio.Buffer()
                    val batch = ImageBatch(1, saving = false)
                    val info = withContext(batch) { downloader.copyOriginal(url, destination) }
                    assertEquals("image/gif", info.mimeType)
                    assertEquals(data.size.toLong(), batch.progress.value.bytes)
                    assertContentEquals(data, destination.readByteArray())
                }
                assertEquals(2, requests.get())
            }
        } finally {
            server.stop(0)
            disk.shutdown()
            root.toFile().deleteRecursively()
        }
    }

    @Test
    fun retriesOnlyFailuresAndPreservesOrderWithAtMostThreeActiveItems() = runBlocking<Unit> {
        val batch = ImageBatch(7, saving = false)
        val attempts = IntArray(7)
        var active = 0
        var peak = 0
        val work = async(batch) {
            (0..6).toList().prepareImages { index, value ->
                active++
                peak = maxOf(peak, active)
                delay((7 - index).toLong())
                active--
                if (++attempts[index] == 1 && index == 1) error("network")
                batch.transferred(3)
                value
            }
        }
        val paused = withTimeout(3000) { batch.progress.first { it.failed > 0 } }
        assertEquals(6, paused.completed)
        assertEquals(1, paused.failed)
        batch.retryFailed()
        assertEquals((0..6).toList(), work.await())
        assertEquals(listOf(1, 2, 1, 1, 1, 1, 1), attempts.toList())
        assertEquals(3, peak)
        assertEquals(BatchProgress(7, false, 7, 21), batch.progress.value)
    }

    @Test
    fun cancellationWhileWaitingForRetryEndsTheBatch() = runBlocking<Unit> {
        val batch = ImageBatch(1, saving = true)
        val work = launch(batch) { listOf(1).prepareImages<Int, Unit> { _, _ -> error("offline") } }
        withTimeout(3000) { batch.progress.first { it.failed > 0 } }
        work.cancelAndJoin()
        batch.retryFailed()
        assertTrue(work.isCancelled)
        assertEquals(0, batch.progress.value.completed)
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
