package com.markettwits.cache.image

import com.markettwits.waifupics.cache.kstore.listStoreOfWrapper
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import kotlin.test.*

class PersistentFavoritesTest {
    @Test
    fun migrationSurvivesCacheCleanupAndNeverOverwritesNewerData() = runBlocking<Unit> {
        val root = Files.createTempDirectory("wp-upgrade").toFile()
        try {
            val cache = root.resolve("cache").apply { mkdirs() }
            val data = root.resolve("data")
            val file = "nekosApiImages"
            val old = cache.resolve(file)
            old.writeText("""[{"id":1,"netUrl":"test","width":6,"height":4,"created":123,"protected":true}]""")
            fun open() = ImagesCacheDataSource(listStoreOfWrapper<ImageFavoriteCache>(
                data.path, file, legacyPath = cache.path))
            val original = open().getAll().single()
            assertEquals(123L, original.created)
            assertTrue(original.protected)
            assertContentEquals(old.readBytes(), data.resolve(file).readBytes())
            open().delete(1)
            assertTrue(open().getAll().isEmpty())
            // The previous cache may still be present after an upgrade. It must not
            // restore a deleted private favorite when only the primary file is lost.
            assertTrue(old.exists())
            assertTrue(data.resolve(file).delete())
            assertTrue(open().getAll().isEmpty())
            open().write(original.copy(created = 456))
            cache.deleteRecursively()
            assertEquals(456L, open().getAll().single().created)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test fun brokenOrMissingLibraryIsRepairedWithoutResurrectingRemovedImages() = runBlocking<Unit> {
        val root = Files.createTempDirectory("wp-repair").toFile()
        try {
            val file = root.resolve("favorites")
            val backup = root.resolve("favorites.recovery")
            fun open() = ImagesCacheDataSource(listStoreOfWrapper<ImageFavoriteCache>(root.path, file.name))
            val image = ImageFavoriteCache(5, "https://example.com/photo", 48, 32, 123, false)
            open().write(image)
            open().write(image.copy(id = 6, netUrl = "https://example.com/hidden", protected = true))
            open().delete(6)
            backup.writeText(file.readText().replace("photo", "other"))
            assertEquals(listOf(image), open().getAll())
            assertContentEquals(file.readBytes(), backup.readBytes())
            for (bad in listOf("[{", "", "invalid")) {
                file.writeText(bad)
                assertEquals(listOf(image), open().getAll())
                assertContentEquals(backup.readBytes(), file.readBytes())
            }
            assertTrue(file.delete())
            assertEquals(listOf(image), open().getAll())
            open().delete(5)
            file.writeText("[")
            assertEquals(emptyList(), open().getAll())
            file.writeText("[broken")
            backup.writeText("[broken")
            assertFails { open().write(image) }
            assertEquals("[broken", file.readText())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test fun existingAlbumsGetRecoveryCopyOnUpgrade() = runBlocking<Unit> {
        val root = Files.createTempDirectory("wp-albums").toFile()
        try {
            val file = root.resolve("favoriteAlbums")
            file.writeText("""[{"id":"sky","name":"Sky","hidden":false,"members":[{"id":1,"created":10}]}]""")
            fun open() = listStoreOfWrapper<FavoriteAlbum>(root.path, file.name)
            val priorVersion = file.readBytes()
            val album = open().get()!!.single()
            file.writeText("[")
            assertEquals(setOf(AlbumMember(1, 10)), album.members)
            assertEquals(listOf(album), open().get())
            assertContentEquals(priorVersion, file.readBytes())
        } finally {
            root.deleteRecursively()
        }
    }
}
