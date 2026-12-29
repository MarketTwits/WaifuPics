package com.markettwits.waifupics.cache.kstore

import kotlinx.io.IOException
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem

/** Native file stores only. Browser stores keep their original local storage keys. */
@PublishedApi
internal fun persistentFile(path: String, name: String, legacyPath: String?): Path {
    val target = Path(path, name)
    if (legacyPath == null || legacyPath == path) return target
    val old = Path(legacyPath, name)
    val fs = SystemFileSystem
    // A recovery copy already belongs to the migrated store and supersedes the old cache.
    if (fs.exists(target) || fs.exists(Path("$target.recovery"))) return target
    try {
        fs.createDirectories(Path(path))
        if (!fs.exists(old)) return target
        // Cache and app data may reside on different volumes. Publish only a complete copy.
        val temp = Path(path, "$name.upgrade")
        fs.source(old).buffered().use { input ->
            fs.sink(temp).buffered().use { output -> output.transferFrom(input) }
        }
        fs.atomicMove(temp, target)
    } catch (_: IOException) {
        // Keep using the existing store if migration is temporarily impossible.
        if (fs.exists(old) && !fs.exists(target)) return old
    }
    return target
}

/** Check an upgraded library in bounded chunks without parsing a second object graph. */
@PublishedApi
internal fun mirrorMatches(file: Path, mirror: Path): Boolean {
    val fs = SystemFileSystem
    return try {
        if (!fs.exists(mirror)) return false
        fs.source(file).buffered().use { original ->
            fs.source(mirror).buffered().use { copy ->
                val left = ByteArray(8192)
                val right = ByteArray(left.size)
                while (!original.exhausted()) {
                    val count = original.readAtMostTo(left)
                    if (!copy.request(count.toLong())) return false
                    var offset = 0
                    while (offset < count) {
                        val read = copy.readAtMostTo(right, offset, count)
                        if (read <= 0) return false
                        offset += read
                    }
                    if (!left.contentEquals(right)) return false
                }
                copy.exhausted()
            }
        }
    } catch (_: IOException) {
        false
    }
}

/** Preserve unknown fields from newer versions. Never decode/encode a second copy on writes. */
@PublishedApi
internal fun mirrorFile(file: Path, mirror: Path) {
    val fs = SystemFileSystem
    val temp = Path("$mirror.temp")
    try {
        fs.source(file).buffered().use { input ->
            fs.sink(temp).buffered().use { output -> output.transferFrom(input) }
        }
        try {
            fs.atomicMove(temp, mirror)
        } catch (_: UnsupportedOperationException) {
            // Some older Android filesystems cannot rename atomically. The primary is intact.
            fs.source(temp).buffered().use { input ->
                fs.sink(mirror).buffered().use { output -> output.transferFrom(input) }
            }
        }
    } finally {
        fs.delete(temp, mustExist = false)
    }
}
