package com.markettwits.image_action.api

import coil3.Uri
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import com.markettwits.image_action.impl.OriginalImageDownloader
import com.markettwits.image_action.impl.OriginalInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okio.BufferedSource
import okio.ByteString.Companion.encodeUtf8
import okio.FileSystem
import okio.Path
import okio.buffer

internal interface OfflineStorage {
    suspend fun entries(): Map<String, Long>
    suspend fun open(key: String): BufferedSource?
    suspend fun save(key: String, bytes: ByteArray)
    suspend fun clear()
}

internal expect fun platformOfflineStorage(): OfflineStorage
internal val offlineStorage by lazy { platformOfflineStorage() }
internal fun String.offlineKey() = encodeUtf8().sha256().hex()

internal class OfflineDirectory(private val fs: FileSystem, private val directory: Path) : OfflineStorage {
    override suspend fun entries(): Map<String, Long> =
        fs.listOrNull(directory).orEmpty().filter { it.name.length == 64 }
            .associate { it.name to (fs.metadataOrNull(it)?.size ?: 0L) }.filterValues { it > 0 }

    override suspend fun open(key: String): BufferedSource? {
        val path = directory / key
        return if (fs.exists(path)) fs.source(path).buffer() else null
    }

    override suspend fun save(key: String, bytes: ByteArray) {
        fs.createDirectories(directory)
        val staging = directory / "$key.part"
        try {
            fs.write(staging) { write(bytes) }
            fs.atomicMove(staging, directory / key)
        } finally {
            fs.delete(staging)
        }
    }

    override suspend fun clear() = fs.deleteRecursively(directory)
}

// A browser may disable persistent storage. Never block normal network loading in that case.
internal suspend fun OfflineStorage.tryOpen(url: String): BufferedSource? = try {
    open(url.offlineKey())
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    null
}

/** Installed before the network fetcher, after Coil's decoded memory cache. */
object OfflineImageFetcher : Fetcher.Factory<Uri> {
    override fun create(data: Uri, options: Options, imageLoader: coil3.ImageLoader): Fetcher? {
        if (data.scheme != "https" && data.scheme != "http") return null
        return Fetcher {
            val input = offlineStorage.tryOpen(data.toString()) ?: return@Fetcher null
            SourceFetchResult(ImageSource(input, options.fileSystem), null, DataSource.DISK)
        }
    }
}

data class OfflineUsage(val available: Int, val total: Int, val bytes: Long)

class OfflineOriginals internal constructor(
    private val downloader: OriginalImageDownloader,
    private val storage: OfflineStorage = offlineStorage
) {
    private val lock = Mutex()

    suspend fun usage(urls: List<String>): OfflineUsage = withContext(Dispatchers.Default) {
        val entries = storage.entries()
        val keys = urls.map { it.offlineKey() }.toSet()
        OfflineUsage(keys.count { it in entries }, keys.size, entries.values.sum())
    }

    /** Serialize writes to bound heap usage and keep successful items on cancellation or retry. */
    suspend fun prepare(urls: List<String>, progress: (Int, Int) -> Unit): Int = lock.withLock {
        withContext(Dispatchers.Default) {
            val existing = storage.entries()
            val missing = urls.distinct().filterNot { it.offlineKey() in existing }
            var failures = 0
            progress(0, missing.size)
            missing.forEachIndexed { index, url ->
                ensureActive()
                try {
                    val original = downloader.download(url)
                    // An offline file must still be identifiable without HTTP headers after a restart.
                    checkNotNull(OriginalInfo.detect(original.bytes, null, url.substringAfterLast('/')))
                    ensureActive()
                    storage.save(url.offlineKey(), original.bytes)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    failures++
                }
                progress(index + 1, missing.size)
            }
            failures
        }
    }

    suspend fun clear() = lock.withLock { withContext(Dispatchers.Default) { storage.clear() } }
}
