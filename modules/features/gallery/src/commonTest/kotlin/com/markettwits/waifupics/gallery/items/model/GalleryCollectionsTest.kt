package com.markettwits.waifupics.gallery.items.model

import kotlinx.coroutines.test.runTest
import com.markettwits.cache.image.AlbumMember
import com.markettwits.cache.image.FavoriteAlbum
import kotlin.test.*

class GalleryCollectionsTest {
    private val now = 1_700_000_000_000L
    private val a = ImageFavoriteUi.Base(1, "one", 400, 600, "", false, now)
    private val b = a.copy(id = 2, savedAt = now - 1000)
    private val old = a.copy(id = 3, savedAt = now - 8 * 86400000L)
    private val section = ImageFavoriteUiState.Base(listOf(a, b, old))
    private val ocean = FavoriteAlbum("1", "Ocean", false, setOf(a.member()!!, old.member()!!), old.member())
    private val secret = FavoriteAlbum("2", "Secret", true, setOf(b.member()!!))

    @Test fun largeAlbumInversionOnlyIncludesVisibleMembers() {
        for (size in listOf(1000, 5000, 10000)) {
            val photos = List(size) { a.copy(id = it, savedAt = now - it, protected = it % 10 == 0) }
            val group = ocean.copy(members = photos.mapTo(mutableSetOf()) { AlbumMember(it.id, now - it.id) },
                cover = photos.first().member())
            val source = ImageFavoriteUiState.Base(photos + a.copy(id = size, protected = false))
            val library = galleryCollections(source, listOf(group), false, group.id, now)
            val ids = library.filter(source).items.map { it.id }
            assertEquals(size * 9 / 10, ids.size)
            assertEquals(1, library.active?.cover?.id)
            assertEquals(setOf(size), library.entries.single { it.key == GalleryCollection.UNSORTED }.ids)
            assertEquals(setOf(ids.last()), invertGallerySelection(ids, ids.dropLast(1).toSet()))
        }
    }

    @Test fun smartCollectionsUseOnlyCurrentSectionAndRespectDateBoundary() {
        val library = galleryCollections(section, listOf(ocean, secret), false, GalleryCollection.UNSORTED, now)
        assertEquals(listOf(ocean), library.albums.map { it.album })
        assertEquals(listOf(b), library.filter(section).items)
        assertEquals(setOf(1, 2), library.entries.single { it.key == GalleryCollection.RECENT }.ids)
        assertEquals(old, library.albums.single().cover)
    }

    @Test fun scopedSearchPreservesTimelineAndNeverIncludesOtherAlbums() = runTest {
        val library = galleryCollections(section, listOf(ocean, secret), false, ocean.id, now)
        val results = GallerySearch(library.filter(section)).results(GalleryQuery(orientation = GalleryOrientation.Portrait))
        assertEquals(listOf(a, old), results.items)
        assertNull(galleryCollections(section, emptyList(), false, ocean.id, now).active)
        assertIs<ImageFavoriteUiState.Error>(library.filter(ImageFavoriteUiState.Error(section.items)))
    }

    @Test fun recycledPhotoIdCannotClaimDeletedMembershipOrCover() {
        val changed = ocean.copy(members = setOf(a.member()!!, AlbumMember(3, 10)), cover = AlbumMember(3, 10))
        val library = galleryCollections(section, listOf(changed), false, changed.id, now)
        assertEquals(a, library.active?.cover)
        assertEquals(listOf(a), library.filter(section).items)
    }

    @Test fun pickerExcludesMembersAndHiddenItemsButAcceptsResavedFavorites() {
        val recycled = old.copy(savedAt = now)
        val mixed = ImageFavoriteUiState.Base(listOf(a, b, recycled, b.copy(id = 9, protected = true)))
        val library = galleryCollections(mixed, listOf(ocean, secret), false, ocean.id, now)
        assertEquals(listOf(b, recycled), library.candidates(ocean))
        assertTrue(library.candidates(secret).isEmpty())
    }

    @Test fun sortingKeepsPinnedAlbumsFirstAndDoesNotChangeTheActiveAlbum() {
        val pinned = ocean.copy(id = "pin", name = "Z", pinned = true)
        val albums = listOf(ocean.copy(createdAt = 50, lastAddition = 10),
            ocean.copy(id = "B", name = "Bay", createdAt = 10, lastAddition = 50), pinned)
        fun order(sort: AlbumSort): List<String> {
            val library = galleryCollections(section, albums, false, ocean.id, now, sort)
            assertEquals(ocean.id, library.active?.key)
            return library.albums.map { it.key }
        }
        assertEquals(listOf("pin", "B", ocean.id), order(AlbumSort.Name))
        assertEquals(listOf("pin", ocean.id, "B"), order(AlbumSort.Newest))
        assertEquals(listOf("pin", "B", ocean.id), order(AlbumSort.LastAddition))
    }
}
