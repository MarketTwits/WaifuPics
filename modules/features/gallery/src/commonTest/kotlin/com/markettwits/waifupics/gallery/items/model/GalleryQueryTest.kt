package com.markettwits.waifupics.gallery.items.model

import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.launch
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.yield
import kotlin.time.measureTime
import com.markettwits.cache.image.FavoriteImageMetadata
import com.markettwits.waifupics.gallery.items.components.pinchColumns
import com.markettwits.waifupics.gallery.items.viewmodel.forSection
import kotlin.test.*

class GalleryQueryTest {
    private val first = ImageFavoriteUi.Base(20, "image1", 900, 1440, "20.10.2026", false,
        metadata = FavoriteImageMetadata("Мира", sourceUrl = "https://example.com/art/20",
            tags = listOf("night sky", "Moon"), colorPalette = listOf(listOf(51, 53, 54), listOf(30, 75, 190))))
    private val second = first.copy(id = 33, imageUrl = "image2", width = 2160, height = 1080,
        created = "12.08.2026", metadata = FavoriteImageMetadata("Ada", tags = listOf("moon"),
            colorPalette = listOf(listOf(224, 18, 30))))
    private val legacy = first.copy(id = 19, width = 0, height = 0, metadata = null)
    private val square = legacy.copy(id = 48, width = 512, height = 512)
    private val section = ImageFavoriteUiState.Base(listOf(first, second, legacy, square))
    private val index = GallerySearch(section)
    private suspend fun ids(query: GalleryQuery) = index.results(query).items.map { it.id }

    @Test fun largeLibraryCancelsThenReusesTheIndex() = runTest {
        for (size in listOf(50_000, 100_000)) {
            val photos = List(size) { first.copy(id = it) }
            val large = GallerySearch(ImageFavoriteUiState.Base(photos))
            val obsolete = launch { large.results(GalleryQuery("moon")) }
            yield()
            obsolete.cancelAndJoin()
            assertTrue(obsolete.isCancelled)
            val query = GalleryQuery("Мира ${size - 1}")
            val cold = measureTime { assertEquals(photos.last(), large.results(query).items.single()) }
            val warm = measureTime { assertEquals(size, large.results(GalleryQuery("moon")).items.size) }
            println("Gallery $size cold=$cold warm=$warm")
        }
    }

    @Test fun combinesTextFieldsIgnoringCaseAndWhitespace() = runTest {
        assertEquals(listOf(20), ids(GalleryQuery("  МИра  sky  EXAMPLE.COM  ")))
        assertEquals(listOf(20, 33), ids(GalleryQuery("MOON")))
        assertEquals(listOf(33), ids(GalleryQuery("12.08.2026 2160×1080")))
        assertEquals(listOf(48), ids(GalleryQuery("512x512")))
        assertSame(section, index.results(null))
        assertSame(section, index.results(GalleryQuery("   ")))
    }

    @Test fun allFiltersMustMatchAndMissingMetadataDoesNotMatch() = runTest {
        assertEquals(listOf(20), ids(GalleryQuery("moon", GalleryOrientation.Portrait, 1440, GalleryColor.Blue)))
        assertEquals(listOf(33), ids(GalleryQuery(minLongEdge = 2160)))
        assertEquals(listOf(48), ids(GalleryQuery(orientation = GalleryOrientation.Square)))
        assertEquals(listOf(20), ids(GalleryQuery(color = GalleryColor.Neutral)))
        assertTrue(ids(GalleryQuery("moon", GalleryOrientation.Landscape, color = GalleryColor.Blue)).isEmpty())
    }

    @Test fun hiddenSectionNeverCrossesTheSearchBoundary() = runTest {
        val secret = ImageFavoriteUi.Protected(37, "hidden", 30, 40, "", true,
            metadata = FavoriteImageMetadata("Private artist"))
        val source = ImageFavoriteUiState.Base(section.items + secret)
        val public = GallerySearch(source.forSection(false))
        val privateIndex = GallerySearch(source.forSection(true))
        assertTrue(public.results(GalleryQuery("private")).items.isEmpty())
        assertEquals(listOf(37), privateIndex.results(GalleryQuery("private")).items.map { it.id })
        assertTrue(privateIndex.results(GalleryQuery("moon")).items.isEmpty())
        assertEquals(section.items, public.results(null).items)
    }

    @Test fun filtersDoNotHideReadFailures() = runTest {
        val cached = GallerySearch(ImageFavoriteUiState.Error(listOf(first)))
        assertIs<ImageFavoriteUiState.Error>(cached.results(GalleryQuery("unknown")))
        assertEquals(listOf(first), cached.results(GalleryQuery("moon")).items)
    }

    @Test fun hueBucketsHandleGrayAndMalformedEntries() {
        assertNull(paletteColor(listOf(255)))
        assertEquals(GalleryColor.Neutral, paletteColor(listOf(0, 0, 0)))
        assertEquals(GalleryColor.Red, paletteColor(listOf(255, 0, 15)))
        assertEquals(GalleryColor.Purple, paletteColor(listOf(120, 0, 255)))
        assertEquals(GalleryColor.Cyan, paletteColor(listOf(0, 220, 220)))
    }

    @Test fun pinchChangesDensityOnlyOutsideDeadZoneAndWithinLimits() {
        assertNull(pinchColumns(4, 8, 1.1f))
        assertNull(pinchColumns(2, 8, 1.5f))
        assertNull(pinchColumns(6, 8, 0.6f))
        assertNull(pinchColumns(3, 3, 0.7f))
        assertEquals(4, pinchColumns(3, 6, 0.7f))
        assertEquals(2, pinchColumns(3, 6, 1.4f))
    }

    @Test fun recentFiltersHaveInclusiveBoundsAndResetKeepsTypedText() = runTest {
        val now = 1_700_000_000_000L
        val week = 7L * 86_400_000
        val photos = listOf(first.copy(savedAt = now - week), second.copy(savedAt = now - week - 1),
            square.copy(savedAt = now + 1), legacy.copy(savedAt = null))
        val query = GalleryQuery(recentDays = 7)
        val found = GallerySearch(ImageFavoriteUiState.Base(photos)).results(query, now)
        assertEquals(listOf(first.id), found.items.map { it.id })
        val filters = query.copy(text = "moon", minLongEdge = 720, color = GalleryColor.Blue)
        assertEquals(3, filters.filterCount)
        assertEquals(GalleryQuery("moon"), filters.withoutFilters())
    }
}
