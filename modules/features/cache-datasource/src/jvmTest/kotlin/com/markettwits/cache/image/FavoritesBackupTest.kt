package com.markettwits.cache.image

import com.markettwits.waifupics.cache.kstore.listStoreOfWrapper
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import kotlin.test.*

class FavoritesBackupTest {
    private val first = ImageFavoriteCache(123, "https://example.com/image.jpg", 640, 480, 1700000000000, false,
        FavoriteImageMetadata("Artist", "safe", "https://example.org/art", listOf("猫", "sky"), listOf(listOf(0, 3, 5))))
    private val hidden = first.copy(id = 124, netUrl = "https://example.com/private.png", protected = true)

    private fun withStore(block: suspend (ImagesCacheDataSource, FavoritesBackup) -> Unit) = runBlocking {
        val folder = Files.createTempDirectory("wp-backup").toFile()
        try {
            val store = ImagesCacheDataSource(listStoreOfWrapper<ImageFavoriteCache>(folder.path, "favorites"))
            store.write(first)
            store.write(hidden)
            block(store, FavoritesBackup(store))
        } finally {
            folder.deleteRecursively()
        }
    }

    @Test fun defaultBackupExcludesPrivateDataAndFullBackupRestoresAllFields() = withStore { store, backup ->
        val public = backup.export()
        assertFalse("private.png" in public.decodeToString())
        assertEquals(listOf(first), backup.preview(public).favorites)
        val full = backup.export(includeHidden = true)
        val preview = backup.preview(full)
        assertEquals(2, preview.total)
        assertEquals(1, preview.hidden)
        store.delete(listOf(first.id, hidden.id))
        assertEquals(2, backup.restore(preview))
        assertEquals(listOf(first, hidden), store.getAll())
        assertEquals(0, backup.restore(preview))
    }

    @Test fun mergeKeepsConcurrentEditsAndSkipsIdAndUrlConflicts() = withStore { store, backup ->
        val preview = backup.preview(backup.export(true))
        store.delete(listOf(first.id, hidden.id))
        val current = first.copy(created = 100, netUrl = "https://example.com/new", protected = true)
        val other = hidden.copy(id = 999)
        store.write(current)
        store.write(other)
        assertEquals(0, backup.restore(preview))
        assertEquals(listOf(current, other), store.getAll())
        store.delete(other.id)
        assertEquals(1, backup.restore(preview))
        assertEquals(listOf(current, hidden), store.getAll())
    }

    @Test fun invalidDocumentsNeverPartiallyRestore() = withStore { store, backup ->
        val json = backup.export(true).decodeToString()
        store.delete(hidden.id)
        for (invalid in listOf(json.dropLast(1), "{}", json.replace("WaifuPics.favorites", "Other"),
            json.replace("\"version\":1", "\"version\":3"), json.replace(hidden.netUrl, "file:///local"),
            json.replace(hidden.netUrl, "https://example.com@localhost/test"),
            json.replace("\"width\":640", "\"width\":-640"))) {
            assertFailsWith<IllegalArgumentException> { backup.preview(invalid.encodeToByteArray()) }
        }
        assertFailsWith<IllegalArgumentException> { backup.preview(ByteArray(FavoritesBackup.MAX_BYTES + 1)) }
        assertEquals(listOf(first), store.getAll())
    }

    @Test fun ambiguousBackupsAreRejectedAndPreviewCountsOnlyNewFavorites() = withStore { store, backup ->
        val bytes = backup.export(true)
        val doc = bytes.decodeToString()
        assertEquals(0, backup.preview(bytes).newFavorites)
        store.delete(hidden.id)
        assertEquals(1, backup.preview(bytes).newFavorites)
        for (invalid in listOf(doc.replace(hidden.netUrl, first.netUrl), doc.replace("\"id\":124", "\"id\":123"))) {
            assertFailsWith<IllegalArgumentException> { backup.preview(invalid.encodeToByteArray()) }
        }
        assertEquals(listOf(first), store.getAll())
    }
}
