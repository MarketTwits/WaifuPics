package com.markettwits.waifupics.gallery.items.components

import com.markettwits.cache.image.FavoritesBackup
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.download
import io.github.vinceglb.filekit.readBytes
import io.github.vinceglb.filekit.size

internal actual suspend fun saveBackup(bytes: ByteArray): Boolean {
    FileKit.download(bytes, "WaifuPics-favorites.json")
    return true
}

internal actual suspend fun readBackup(file: PlatformFile): ByteArray {
    require(file.size() in 1L..FavoritesBackup.MAX_BYTES.toLong())
    return file.readBytes()
}
