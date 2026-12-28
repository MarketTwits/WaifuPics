package com.markettwits.image_action.api

import coil3.disk.DiskCache
import com.markettwits.image_action.impl.OriginalImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class CacheUsage(val memoryBytes: Long = 0, val limitMiB: Int = 16, val diskBytes: Long = 0)

/** Short-lived encoded originals. Coil owns the separate disk cache shared with the viewer. */
class OriginalCache internal constructor(private val diskProvider: () -> DiskCache? = { null }) {
    internal val disk by lazy(diskProvider)
    private val entries = linkedMapOf<String, OriginalImage>()
    private val lock = Mutex()
    private val stats = MutableStateFlow(CacheUsage())
    val usage = stats.asStateFlow()
    private var size = 0L
    private var limit = 16

    internal suspend fun get(url: String): OriginalImage? = lock.withLock {
        entries.remove(url)?.also { entries[url] = it }
    }

    internal suspend fun put(url: String, image: OriginalImage) = lock.withLock {
        if (image.bytes.size > limit * 1024 * 1024) return@withLock
        entries.remove(url)?.let { size -= it.bytes.size }
        entries[url] = image
        size += image.bytes.size
        trim()
    }

    /** Size of the selected originals, only when every entry is local. Never fetch data for a label. */
    suspend fun cachedBytes(urls: Sequence<String>): Long? = withContext(Dispatchers.Default) {
        var total = 0L
        try {
            for (url in urls) {
                ensureActive()
                val length = lock.withLock { entries[url]?.bytes?.size?.toLong() } ?: disk?.let { cache ->
                    cache.openSnapshot(url)?.use { cache.fileSystem.metadata(it.data).size }
                }
                if (length == null || length <= 0) return@withContext null
                total += length
            }
            total
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Eviction or an unavailable filesystem should not interrupt selection.
            null
        }
    }

    suspend fun setLimit(mib: Int) = lock.withLock {
        limit = mib.coerceIn(0, 32)
        trim()
    }

    private fun trim() {
        while (size > limit * 1024 * 1024) {
            size -= entries.remove(entries.keys.first())!!.bytes.size
        }
        stats.value = stats.value.copy(memoryBytes = size, limitMiB = limit)
    }

    /** Release encoded buffers without touching disk, offline originals or the selected budget. */
    suspend fun releaseMemory() = lock.withLock {
        entries.clear()
        size = 0L
        stats.value = stats.value.copy(memoryBytes = 0L)
    }

    suspend fun refresh(clear: Boolean = false) = withContext(Dispatchers.Default) {
        if (clear) {
            releaseMemory()
            disk?.clear()
        }
        val diskSize = disk?.size ?: 0L
        lock.withLock {
            stats.value = CacheUsage(size, limit, diskSize)
        }
    }
}
