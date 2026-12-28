package com.markettwits.cache.image

import com.markettwits.waifupics.cache.kstore.listStoreOfWrapper
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import kotlin.test.*

class FavoriteAlbumsTest {
    private val first = ImageFavoriteCache(1, "https://example.com/1.png", 40, 60, 1000, false)
    private val second = first.copy(id = 2, netUrl = "https://example.com/2.png")
    private val hidden = first.copy(id = 3, netUrl = "https://example.com/3.png", protected = true)
    private val a = AlbumMember(first.id, first.created)
    private val b = AlbumMember(second.id, second.created)
    private val secret = AlbumMember(hidden.id, hidden.created)

    private class Library(val folder: String) {
        val db = ImagesCacheDataSource(listStoreOfWrapper<ImageFavoriteCache>(folder, "photos"))
        val albums = FavoriteAlbums(listStoreOfWrapper(folder, "albums"), db)
        val backup = FavoritesBackup(db, albums)
    }

    private fun library(test: suspend Library.() -> Unit) = runBlocking {
        val dir = Files.createTempDirectory("wp-albums").toFile()
        try {
            val library = Library(dir.path)
            listOf(first, second, hidden).forEach { library.db.write(it) }
            library.test()
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun membershipCoverAndRenameSurviveRestartAndRemovingAlbumPreservesFavorites() = library {
        val one = albums.create("  Ocean  ", false, setOf(a, b))
        val two = albums.create("Sky", false)
        albums.edit(false, setOf(a), mapOf(two.id to true))
        albums.setCover(one.id, a)
        albums.rename(one.id, "Sea")
        val reopened = Library(folder)
        val saved = reopened.albums.updates.first()
        assertEquals(listOf("Sea", "Sky"), saved.map { it.name })
        assertEquals(a, saved.first().cover)
        assertEquals(setOf(a, b), saved.first().members)
        assertEquals(setOf(a), saved.last().members)
        reopened.albums.edit(false, setOf(a), mapOf(one.id to false))
        assertNull(reopened.albums.updates.first().first().cover)
        reopened.albums.delete(one.id)
        assertEquals(setOf(a), reopened.albums.updates.first().single().members)
        assertEquals(listOf(first, second, hidden), reopened.db.getAll())
    }

    @Test fun hiddenMembershipAndDuplicateNamesAreRejectedBeforeMutation() = library {
        val public = albums.create("Ocean", false, setOf(a))
        val privateAlbum = albums.create("Ocean", true, setOf(secret))
        assertFailsWith<IllegalArgumentException> { albums.create(" ocean ", false) }
        assertFailsWith<IllegalArgumentException> { albums.create(" ", false) }
        assertFailsWith<IllegalArgumentException> { albums.create("bad", true, setOf(a)) }
        assertFailsWith<IllegalArgumentException> { albums.edit(false, setOf(secret), mapOf(public.id to true)) }
        assertFailsWith<IllegalArgumentException> { albums.edit(false, setOf(b), mapOf(privateAlbum.id to true)) }
        assertFailsWith<IllegalArgumentException> { albums.setCover(public.id, b) }
        assertEquals(listOf(public, privateAlbum), albums.updates.first())
    }

    @Test fun restoreRemapsDatesAndMergesByNameWithoutOverwritingLocalCover() = library {
        val original = albums.create("Ocean", false, setOf(a, b))
        albums.setCover(original.id, b)
        albums.create("Private", true, setOf(secret))
        albums.create("Empty", false)
        val visible = backup.preview(backup.export())
        assertEquals(listOf("Ocean", "Empty"), visible.albums.map { it.name })
        val full = backup.preview(backup.export(true))
        assertEquals(3, full.albumCount)
        albums.updates.first().forEach { albums.delete(it.id) }
        db.delete(listOf(1, 2, 3))
        db.write(first.copy(created = 2000))
        val local = albums.create("ocean", false, setOf(a.copy(created = 2000)))
        albums.setCover(local.id, a.copy(created = 2000))
        assertEquals(2, backup.restore(full))
        assertEquals(0, backup.restore(full))
        val restored = albums.updates.first()
        assertEquals(3, restored.size)
        assertEquals(setOf(a.copy(created = 2000), b), restored.first().members)
        assertEquals(a.copy(created = 2000), restored.first().cover)
        assertEquals(setOf(secret), restored.single { it.hidden }.members)
        assertTrue(restored.last().members.isEmpty())
    }

    @Test fun restoreLinksExistingUrlEvenIfItsIdChangedAndOldIdWasReused() = library {
        val album = albums.create("Coast", false, setOf(a, b))
        albums.setCover(album.id, a)
        val preview = backup.preview(backup.export())
        albums.delete(album.id)
        db.delete(first.id)
        val unrelated = first.copy(netUrl = "https://example.com/unrelated.png")
        val local = first.copy(id = 77, created = 4000)
        db.write(unrelated)
        db.write(local)
        repeat(2) { assertEquals(0, backup.restore(preview)) }
        val reopened = Library(folder)
        val restored = reopened.albums.updates.first().single()
        val remapped = AlbumMember(local.id, local.created)
        assertEquals(setOf(remapped, b), restored.members)
        assertEquals(remapped, restored.cover)
        assertEquals(listOf(second, hidden, unrelated, local), reopened.db.getAll())
    }

    @Test fun matchingUrlsCannotRestoreHiddenImagesIntoVisibleAlbumsOrViceVersa() = library {
        albums.create("Public", false, setOf(a))
        albums.create("Private", true, setOf(secret))
        val preview = backup.preview(backup.export(includeHidden = true))
        albums.updates.first().forEach { albums.delete(it.id) }
        db.delete(listOf(first.id, hidden.id))
        db.write(first.copy(id = 55, protected = true))
        db.write(hidden.copy(id = 66, protected = false))
        assertEquals(0, backup.restore(preview))
        val restored = albums.updates.first()
        assertEquals(2, restored.size)
        assertTrue(restored.all { it.members.isEmpty() && it.cover == null })
    }

    @Test fun staleLocalCoverDoesNotOverrideRestoredCoverAfterResavingPhoto() = library {
        val album = albums.create("Clouds", false, setOf(a, b))
        albums.setCover(album.id, a)
        val preview = backup.preview(backup.export())
        db.delete(a.id)
        db.write(first.copy(created = 4000))
        assertEquals(0, backup.restore(preview))
        val saved = backup.preview(backup.export()).albums.single()
        assertEquals(setOf(a.copy(created = 4000), b), saved.members)
        assertEquals(a.copy(created = 4000), saved.cover)
    }

    @Test fun deletedMembersDoNotLeakIntoBackupsAndUndoRecoversMembership() = library {
        val album = albums.create("Summer", false, setOf(a, b))
        albums.setCover(album.id, a)
        val removal = db.removeForUndo(setOf(db.getAll().single { it.id == a.id }.identity()))
        val exported = backup.preview(backup.export()).albums.single()
        assertEquals(setOf(b), exported.members)
        assertNull(exported.cover)
        db.restoreRemoved(listOf(removal))
        assertEquals(a, backup.preview(backup.export()).albums.single().cover)
    }

    @Test fun invalidMembershipCannotMovePrivateArtIntoPublicAlbums() = library {
        albums.create("Secret", true, setOf(secret))
        val json = backup.export(true).decodeToString()
        assertFailsWith<IllegalArgumentException> {
            backup.preview(json.replace("\"hidden\":true", "\"hidden\":false").encodeToByteArray())
        }
    }

    @Test fun undoBatchRestoresMembershipAndCoverButKeepsLaterChanges() = library {
        val album = albums.create("Sky", false, setOf(a, b))
        albums.setCover(album.id, a)
        val one = assertNotNull(albums.remove(album.id, false, setOf(a)))
        assertNull(albums.remove(album.id, false, setOf(a)))
        val two = assertNotNull(albums.remove(album.id, false, setOf(b)))
        albums.rename(album.id, "Clouds")
        albums.undoRemoval(two.including(one))
        val restored = albums.updates.first().single()
        assertEquals("Clouds", restored.name)
        assertEquals(setOf(a, b), restored.members)
        assertEquals(a, restored.cover)
        albums.remove(album.id, false, setOf(a))
        albums.setCover(album.id, b)
        albums.undoRemoval(one)
        assertEquals(b, albums.updates.first().single().cover)
        assertFails { albums.undoRemoval(one.copy(hidden = true)) }
        assertFails { albums.undoRemoval(one.copy(members = setOf(a.copy(created = 2000)))) }
        assertEquals(3, db.getAll().size)
    }

    @Test fun pinAndMovePersistWithoutChangingOtherAlbums() = library {
        val source = albums.create("Source", false, setOf(a, b))
        val destination = albums.create("Destination", false)
        val other = albums.create("Other", false, setOf(a))
        albums.setPinned(destination.id, true)
        albums.edit(false, setOf(a), mapOf(source.id to false, destination.id to true))
        val saved = Library(folder).albums.updates.first().associateBy { it.id }
        assertEquals(setOf(b), saved.getValue(source.id).members)
        assertEquals(setOf(a), saved.getValue(other.id).members)
        val moved = saved.getValue(destination.id)
        assertTrue(moved.pinned)
        assertEquals(setOf(a), moved.members)
        assertTrue(moved.lastAddition >= moved.createdAt && moved.createdAt > 0)
    }

    @Test fun failedAlbumWriteDoesNotLeavePartiallyImportedFavorites() = library {
        albums.create("Sky", false, setOf(a, b))
        val preview = backup.preview(backup.export())
        db.delete(b.id)
        // Force FileCodec to fail when creating the staging file after the favorites merge.
        assertTrue(java.io.File(folder, "albums.temp").mkdir())
        assertFails { backup.restore(preview) }
        assertEquals(listOf(first, hidden), db.getAll())
        assertEquals(listOf(first, hidden), Library(folder).db.getAll())
    }

    @Test fun largeBackupRestoresDatesMembershipAndCoverAfterReopening() = library {
        val batch = (4..12000).map { first.copy(id = it, created = 1000L + it,
            netUrl = "https://example.com/$it.png") }
        db.mergeFavorites(batch)
        val members = batch.mapTo(mutableSetOf()) { AlbumMember(it.id, it.created) }
        val collection = albums.create("Archive", false, members)
        albums.setCover(collection.id, members.last())
        val bytes = backup.export(includeHidden = true)
        val destination = java.io.File(folder, "restored").apply { mkdir() }
        val copy = Library(destination.path)
        val preview = copy.backup.preview(bytes)
        assertEquals(12000, preview.newFavorites)
        assertEquals(12000, copy.backup.restore(preview))
        val reopened = Library(destination.path)
        assertEquals(db.getAll(), reopened.db.getAll())
        val restored = reopened.albums.updates.first().single()
        assertEquals(members, restored.members)
        assertEquals(members.last(), restored.cover)
        assertEquals(0, reopened.backup.preview(bytes).newFavorites)
    }
}
