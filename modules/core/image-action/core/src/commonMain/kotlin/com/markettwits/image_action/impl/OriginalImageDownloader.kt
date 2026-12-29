package com.markettwits.image_action.impl

import okio.BufferedSink
import okio.BufferedSource
import com.markettwits.image_action.api.OfflineStorage
import com.markettwits.image_action.api.offlineStorage
import com.markettwits.image_action.api.tryOpen
import kotlinx.coroutines.withTimeoutOrNull
import okio.use
import com.markettwits.image_action.api.ImageExportMetadata
import com.markettwits.image_action.metadata.ExportImageFormat
import com.markettwits.image_action.metadata.withMetadata
import io.ktor.client.HttpClient
import com.markettwits.image_action.api.ImageBatch
import com.markettwits.image_action.api.ImageTooLarge
import com.markettwits.image_action.api.OriginalCache
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.request
import io.ktor.http.contentLength
import io.ktor.http.contentType
import io.ktor.http.encodedPath
import io.ktor.http.isSuccess
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import com.markettwits.image_action.api.OriginalRequests
import kotlin.time.TimeSource
import kotlinx.coroutines.withContext
import okio.Buffer
import okio.buffer

private const val MAX_IMAGE_BYTES = 32L * 1024 * 1024

internal class OriginalImageDownloader(
    private val client: HttpClient,
    private val cache: OriginalCache = OriginalCache(),
    private val offline: OfflineStorage = offlineStorage
) {

    suspend fun download(url: String): OriginalImage = withContext(Dispatchers.Default) {
        OriginalRequests.forUrl(url) {
            val batch = currentCoroutineContext()[ImageBatch]
            cache.get(url)?.let {
                batch?.transferred(it.bytes.size.toLong())
                return@forUrl it
            }
            // Metadata writers and browser File objects require a bounded in-memory source.
            val buffer = Buffer()
            val info = transfer(url, buffer, MAX_IMAGE_BYTES, batch)
            val image = OriginalImage(buffer.readByteArray(), info)
            cache.put(url, image)
            image
        }
    }

    /** Caller owns the private staging file. Never hold a whole album in the app heap. */
    suspend fun copyOriginal(url: String, destination: BufferedSink): OriginalInfo =
        OriginalRequests.forUrl(url) {
            val batch = currentCoroutineContext()[ImageBatch]
            cache.get(url)?.let {
                destination.write(it.bytes)
                batch?.transferred(it.bytes.size.toLong())
                return@forUrl it.info
            }
            transfer(url, destination, Long.MAX_VALUE, batch)
        }

    private suspend fun copyStored(
        url: String, input: BufferedSource, destination: BufferedSink, limit: Long, batch: ImageBatch?
    ): OriginalInfo? {
        val peek = input.peek()
        peek.request(32)
        val prefix = peek.readByteArray(minOf(32L, peek.buffer.size))
        val info = OriginalInfo.detect(prefix, null, url.substringBefore('?').substringAfterLast('/')) ?: return null
        val chunk = Buffer()
        var total = 0L
        while (true) {
            currentCoroutineContext().ensureActive()
            val size = input.read(chunk, 64L * 1024)
            if (size == -1L) break
            total += size
            if (total > limit) throw ImageTooLarge()
            destination.write(chunk, size)
            batch?.transferred(size)
        }
        return info
    }

    private suspend fun transfer(url: String, destination: BufferedSink, limit: Long, batch: ImageBatch?): OriginalInfo {
        offline.tryOpen(url)?.use { input ->
            copyStored(url, input, destination, limit, batch)?.let { return it }
        }
        val disk = cache.disk
        // Never reuse a transformed thumbnail or a proxy response for a different URL.
        disk?.openSnapshot(url)?.use { entry ->
            val length = disk.fileSystem.metadata(entry.data).size ?: 0L
            if (length > limit) throw ImageTooLarge()
            disk.fileSystem.source(entry.data).buffer().use { input ->
                copyStored(url, input, destination, limit, batch)?.let { return it }
            }
        }

        val start = TimeSource.Monotonic.markNow()
        return withTimeoutOrNull(90_000) {
            client.prepareGet(url).execute { response ->
                check(response.status.isSuccess() && response.status.value != 206) { "Image unavailable" }
                val expected = response.contentLength()
                if (expected != null && expected > limit) throw ImageTooLarge()
                val channel = response.bodyAsChannel()
                val editor = disk?.openEditor(url)
                var committed = false
                try {
                    val prefix = Buffer()
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    val cacheSink = if (editor == null) null else disk.fileSystem.sink(editor.data).buffer()
                    try {
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val count = channel.readAvailable(buffer, 0, buffer.size)
                            if (count < 0) break
                            total += count
                            if (total > limit) throw ImageTooLarge()
                            if (prefix.size < 32) prefix.write(buffer, 0, minOf(count, 32 - prefix.size.toInt()))
                            destination.write(buffer, 0, count)
                            cacheSink?.write(buffer, 0, count)
                            batch?.transferred(count.toLong())
                        }
                    } finally {
                        cacheSink?.close()
                    }
                    check(expected == null || response.headers["Content-Encoding"] != null || expected == total)
                    val info = checkNotNull(OriginalInfo.detect(prefix.readByteArray(),
                        response.contentType()?.withoutParameters()?.toString(),
                        response.request.url.encodedPath.substringAfterLast('/'))) { "Invalid image" }
                    currentCoroutineContext().ensureActive()
                    if (editor != null) {
                        // Empty metadata marks a manually populated Coil entry.
                        disk.fileSystem.write(editor.metadata) {}
                        editor.commit()
                        committed = true
                    }
                    OriginalRequests.recordNetworkLoad(start.elapsedNow().inWholeMilliseconds)
                    info
                } finally {
                    if (!committed) editor?.abort()
                }
            }
        } ?: error("Image request timed out")
    }
}

internal class OriginalImage(val bytes: ByteArray, val info: OriginalInfo) {
    val mimeType get() = info.mimeType
    val extension get() = info.extension
    val fileName get() = info.fileName

    fun exportName(metadata: ImageExportMetadata?): String =
        if (metadata == null) fileName else "${metadata.fileName}.$extension"

    fun exportBytes(metadata: ImageExportMetadata?): ByteArray =
        info.metadataFormat?.withMetadata(bytes, metadata) ?: bytes

    companion object {
        fun fromResponse(bytes: ByteArray, contentType: String?, urlName: String): OriginalImage =
            OriginalImage(bytes, checkNotNull(OriginalInfo.detect(bytes, contentType, urlName)))
    }
}

internal class OriginalInfo private constructor(
    val mimeType: String,
    val extension: String,
    val fileName: String,
    val metadataFormat: ExportImageFormat?
) {
    companion object {
        private val otherFormats = mapOf(
            "image/gif" to "gif",
            "image/avif" to "avif",
            "image/heic" to "heic",
            "image/heif" to "heif",
            "image/bmp" to "bmp",
            "image/tiff" to "tiff",
            "image/x-icon" to "ico",
            "image/vnd.microsoft.icon" to "ico",
            "image/jxl" to "jxl",
            "image/svg+xml" to "svg"
        )

        fun detect(bytes: ByteArray, contentType: String?, urlName: String): OriginalInfo? {
            if (bytes.isEmpty()) return null
            val format = ExportImageFormat.detect(bytes)
            val mime = when {
                format != null -> format.mimeType
                bytes.size >= 6 && bytes.decodeToString(0, 6) in listOf("GIF87a", "GIF89a") -> "image/gif"
                contentType != null && contentType.startsWith("image/") -> contentType
                else -> return null
            }
            val urlExtension = urlName.substringAfterLast('.', "").lowercase()
            val extension = format?.extension ?: otherFormats[mime]
                ?: mime.substringAfter('/').takeIf { it.length in 1..10 && it.all(Char::isLetterOrDigit) }
                ?: "img"
            val hasExtension = urlExtension == extension || (extension == "jpg" && urlExtension == "jpeg") ||
                (extension == "tiff" && urlExtension == "tif")
            val stem = if (hasExtension) urlName.substringBeforeLast('.') else urlName
            val safeStem = stem.map { if (it.isLetterOrDigit() || it == '-' || it == '_') it else '_' }
                .joinToString("").trim('_', '-', ' ').take(80).ifEmpty { "WaifuPics" }
            return OriginalInfo(mime, extension, "$safeStem.$extension", format)
        }
    }
}
