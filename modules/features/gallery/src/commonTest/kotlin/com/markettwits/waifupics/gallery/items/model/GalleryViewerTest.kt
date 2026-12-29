package com.markettwits.waifupics.gallery.items.model

import com.markettwits.cache.image.ImageFavoriteCache
import com.markettwits.waifupics.gallery.common.prefetchAtOriginalSize
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.test.assertFalse
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GalleryViewerTest {
    private val photos = (1..5).map { id ->
        ImageFavoriteUi.Base(id, "image-$id", 400, 600, "10.10.2026", false, savedAt = id.toLong())
    }

    @Test fun staleTapCannotOpenFirstPhotoOfNewAlbum() {
        val album = photos.filter { it.id % 2 == 1 }
        assertNull(album.viewerIndex(photos[3]))
        assertNull(album.viewerIndex(null))
        assertEquals(2, album.viewerIndex(photos[4]))
    }

    @Test fun keepsPhotoAfterReorderAndMetadataUpdate() {
        val changed = photos[3].copy(width = 800)
        val album = listOf(changed, photos[0])
        assertEquals(0, album.viewerIndex(photos[3], previousIndex = 3))
    }

    @Test fun reusedIdOrVisibilityChangeCannotRedirectViewer() {
        val photo = photos.first()
        for (replacement in listOf(
            photo.copy(savedAt = 123L), photo.copy(imageUrl = "other"), photo.copy(protected = true)
        )) {
            assertNull(listOf(replacement).viewerIndex(photo, previousIndex = 0))
        }
    }

    @Test fun removalMovesToNeighbourOnlyAfterOpeningAndClosesEmptyAlbum() {
        val middle = photos[2]
        assertEquals(2, (photos - middle).viewerIndex(middle, previousIndex = 2))
        assertEquals(3, photos.dropLast(1).viewerIndex(photos.last(), previousIndex = 4))
        assertNull(emptyList<ImageFavoriteUi.Base>().viewerIndex(middle, previousIndex = 0))
    }

    @Test fun undoFollowsRestoredImageWhenItReappears() {
        val restored = photos[2]
        val entry = ImageFavoriteCache(restored.id, restored.imageUrl, 400, 600, restored.savedAt!!, false)
        val next = photos[3]
        assertEquals(2, (photos - restored).viewerIndex(next, 2, entry))
        assertEquals(2, photos.viewerIndex(next, 2, entry))
        assertEquals(3, photos.viewerIndex(next, 2))
        for (replacement in listOf(restored.copy(savedAt = 888L), restored.copy(imageUrl = "other"),
            restored.copy(protected = true))) {
            val changed = photos.map { if (it.id == restored.id) replacement else it }
            assertEquals(3, changed.viewerIndex(next, 2, entry))
        }
    }

    @Test fun bookmarkOnlyRestoresSamePublicFavorite() {
        val photo = photos[3]
        val mark = GalleryBookmark.from(photo, "sky", GalleryQuery("blue"))!!
        assertTrue(mark.matches(photo.copy(width = 325)))
        assertFalse(mark.matches(photo.copy(savedAt = 9999)))
        assertFalse(mark.matches(photo.copy(imageUrl = "other")))
        assertFalse(mark.matches(photo.copy(protected = true)))
        assertNull(GalleryBookmark.from(photo.copy(protected = true), "secret", null))
    }

    @Test fun smallNeighboursShareOriginalAndLargeOnesStayBounded() {
        assertTrue(prefetchAtOriginalSize(1024, 1024))
        assertTrue(prefetchAtOriginalSize(1500, 1000))
        assertFalse(prefetchAtOriginalSize(0, 0))
        assertFalse(prefetchAtOriginalSize(1500, 1500))
        assertFalse(prefetchAtOriginalSize(20000, 50))
        assertFalse(prefetchAtOriginalSize(Int.MAX_VALUE, Int.MAX_VALUE))
    }
}
