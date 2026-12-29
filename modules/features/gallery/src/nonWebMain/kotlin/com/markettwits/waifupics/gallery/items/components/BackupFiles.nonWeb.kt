package com.markettwits.waifupics.gallery.items.components

import com.markettwits.cache.image.FavoritesBackup
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.dialogs.openFileSaver
import io.github.vinceglb.filekit.source
import io.github.vinceglb.filekit.startAccessingSecurityScopedResource
import io.github.vinceglb.filekit.stopAccessingSecurityScopedResource
import io.github.vinceglb.filekit.write
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.io.buffered
import kotlinx.io.readByteArray

private suspend fun <T> PlatformFile.withScopedAccess(block: suspend (PlatformFile) -> T): T {
    val granted = startAccessingSecurityScopedResource()
    try {
        return block(this)
    } finally {
        if (granted) stopAccessingSecurityScopedResource()
    }
}

internal actual suspend fun saveBackup(bytes: ByteArray): Boolean {
    val file = FileKit.openFileSaver("WaifuPics-favorites", defaultExtension = "json") ?: return false
    file.withScopedAccess { it.write(bytes) }
    return true
}

internal actual suspend fun readBackup(file: PlatformFile): ByteArray = withContext(Dispatchers.Default) {
    file.withScopedAccess {
        it.source().buffered().use { input ->
            require(!input.request(FavoritesBackup.MAX_BYTES + 1L))
            input.readByteArray()
        }
    }
}
