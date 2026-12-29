package com.markettwits.waifupics.random

import androidx.lifecycle.ViewModelStore
import com.markettwits.cache.image.ImageCacheRepository
import com.markettwits.cache.image.ImageFavoriteCache
import com.markettwits.image_action.api.ImageIntentAction
import com.markettwits.waifupics.filter.viewmodel.FilterCommunication
import com.markettwits.waifupics.random.components.image_state.ImageState
import com.markettwits.waifupics.random.data.RandomImageRepository
import com.markettwits.waifupics.random.model.ImageSourceUi
import com.markettwits.waifupics.random.model.RandomImageState
import com.markettwits.waifupics.random.viewmodel.ImageViewModel
import com.markettwits.waifupics.random.viewmodel.LoadedImageCommunication
import com.markettwits.waifupics.random.viewmodel.RandomImageCommunication
import com.markettwits.waifupics.settings.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.test.assertNull
import kotlin.test.assertFalse

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class ImageViewModelTest {
    private val settings = object : WaifuPicsAppSettings {
        val value = MutableStateFlow(ApplicationSettings.defaultApplicationSettings)
        var readDelay = 0L
        override suspend fun settings(): ApplicationSettings {
            kotlinx.coroutines.delay(readDelay)
            return value.value
        }
        override suspend fun observeSettings() = value
        override suspend fun updateSettings(transform: (ApplicationSettings) -> ApplicationSettings) {
            value.value = transform(value.value)
        }
    }

    @Test fun restoresOnlySafeVisibleImagesBeforeTheFeedArrives() = runTest {
        settings.updateSettings { it.copy(lastSafePhoto = LastSafePhoto(42, image(42).imageUrl,
            emptyList(), "", null, emptyList())) }
        settings.readDelay = 450
        val gate = CompletableDeferred<Unit>()
        repository.fetch = { gate.await(); listOf(image(1, "explicit"), image(2)) }
        model = ImageViewModel.Base(filters, RandomImageCommunication.Base(), LoadedImageCommunication.Base(),
            repository, share, cache, libraryDispatcher = Dispatchers.Main, settings = settings)
        store.put("feed", model)
        advanceTimeBy(451)
        assertEquals(image(42), model.images().value.first())
        gate.complete(Unit)
        settle()
        model.obtainImageState(2, image(2).imageUrl, loaded(2))
        model.onPageChanged(1)
        model.obtainImageState(1, image(1).imageUrl, loaded(1))
        advanceUntilIdle()
        assertEquals(42, settings.settings().lastSafePhoto?.id)
        model.onPageChanged(2)
        advanceUntilIdle()
        assertEquals(2, settings.settings().lastSafePhoto?.id)
    }

    private val store = ViewModelStore()
    private lateinit var filters: FilterCommunication
    private lateinit var repository: FakeRepository
    private lateinit var share: FakeShare
    private lateinit var cache: FakeCache
    private lateinit var model: ImageViewModel.Base

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
        filters = FilterCommunication.Base()
        repository = FakeRepository()
        share = FakeShare()
        cache = FakeCache()
        model = ImageViewModel.Base(
            filters, RandomImageCommunication.Base(), LoadedImageCommunication.Base(),
            repository, share, cache, libraryDispatcher = Dispatchers.Main, settings = settings
        )
        store.put("feed", model)
    }

    @AfterTest
    fun tearDown() {
        store.clear()
        Dispatchers.resetMain()
    }

    @Test
    fun doubleTapAddsOnceAndNeverTogglesAnExistingFavorite() = runTest {
        settle()
        model.obtainImageState(1, image(1).imageUrl, loaded(1))
        repeat(4) { assertTrue(model.onDoubleTapFavorite(1)) }
        settle()
        assertEquals(listOf(1), cache.additions.map { it.id })
        assertTrue(1 in model.favorites().value)
        assertTrue(model.onDoubleTapFavorite(1))
        settle()
        assertEquals(1, cache.additions.size)
        assertTrue(repository.favorites.isEmpty())
    }

    @Test
    fun doubleTapRejectsUnloadedNeighborsAndPendingPagerNavigation() = runTest {
        settle()
        model.obtainImageState(2, image(2).imageUrl, loaded(2))
        assertFalse(model.onDoubleTapFavorite(1))
        assertFalse(model.onDoubleTapFavorite(2))
        model.obtainImageState(1, image(1).imageUrl, loaded(1))
        model.fetchRandomImage()
        assertFalse(model.onDoubleTapFavorite(1))
        settle()
        assertTrue(cache.additions.isEmpty())
    }

    @Test
    fun doubleTapCapturesMetadataAndRatingEvenWhenUserImmediatelySwipes() = runTest {
        val metadata = com.markettwits.cache.image.FavoriteImageMetadata("Artist", "explicit",
            "https://example.com/art/1", listOf("art"), listOf(listOf(1, 2, 3)))
        repository.fetch = { listOf(image(1, "explicit").copy(
            imageData = ImageSourceUi(requireNotNull(metadata.sourceUrl), requireNotNull(metadata.ageRating), metadata.artistName, metadata.tags),
            colorPalette = metadata.colorPalette), image(2)) }
        settle()
        model.obtainImageState(1, image(1).imageUrl, loaded(1))
        assertTrue(model.onDoubleTapFavorite(1))
        model.onPageChanged(1)
        settle()
        val saved = cache.additions.single()
        assertEquals(1, saved.id)
        assertEquals(metadata, saved.metadata)
        assertTrue(saved.protected)
    }

    @Test
    fun pendingDoubleTapCannotBeUndoneBySaveButtonAndFailureAllowsRetry() = runTest {
        settle()
        model.obtainImageState(1, image(1).imageUrl, loaded(1))
        val completion = CompletableDeferred<Unit>()
        cache.beforeAdd = { completion.await() }
        assertTrue(model.onDoubleTapFavorite(1))
        runCurrent()
        model.onClickAddToFavorite()
        assertTrue(model.onDoubleTapFavorite(1))
        completion.completeExceptionally(IllegalStateException("storage failed"))
        settle()
        assertTrue(repository.favorites.isEmpty())
        assertTrue(cache.additions.isEmpty())
        assertEquals("storage failed", assertIs<RandomImageState.Error>(model.state().value).message)
        cache.beforeAdd = { }
        assertTrue(model.onDoubleTapFavorite(1))
        settle()
        assertEquals(listOf(1), cache.additions.map { it.id })
    }

    @Test
    fun neighboringPagesCannotOverwriteActiveStateOrActions() = runTest {
        settle()
        model.obtainImageState(1, image(1).imageUrl, loaded(1))
        model.obtainImageState(2, image(2).imageUrl, loaded(2))
        model.obtainImageState(2, image(2).imageUrl, ImageState.Error("neighbor failed"))
        model.onClickShareImage()
        model.onClickAddToFavorite()
        settle()
        assertEquals(1, assertIs<ImageState.Success>(model.loadedImageState().value).id)
        assertEquals(listOf(image(1).imageUrl), share.urls)
        assertEquals(listOf(1), repository.favorites.map { it.first })
        assertIs<RandomImageState.Success>(model.state().value)
    }

    @Test
    fun unloadedActivePageNeverUsesLoadedNeighborAsFallback() = runTest {
        settle()
        model.obtainImageState(1, image(1).imageUrl, loaded(1))
        model.onPageChanged(1)
        model.onClickShareImage()
        model.onClickAddToFavorite()
        settle()
        assertIs<ImageState.Loading>(model.loadedImageState().value)
        assertTrue(share.urls.isEmpty())
        assertTrue(repository.favorites.isEmpty())
        model.obtainImageState(2, image(2).imageUrl, loaded(2))
        model.onClickShareImage()
        settle()
        assertEquals(listOf(image(2).imageUrl), share.urls)
    }

    @Test
    fun actionCapturesImageAtClickEvenIfPageChangesBeforeCoroutineRuns() = runTest {
        settle()
        model.obtainImageState(1, image(1).imageUrl, loaded(1))
        model.obtainImageState(2, image(2).imageUrl, loaded(2))
        model.onClickShareImage()
        model.onClickAddToFavorite()
        model.onPageChanged(1)
        settle()
        assertEquals(listOf(image(1).imageUrl), share.urls)
        assertEquals(listOf(1), repository.favorites.map { it.first })
    }

    @Test
    fun imageShareReportsPreparationAndAllowsRetryAfterFailure() = runTest {
        settle()
        model.obtainImageState(1, image(1).imageUrl, loaded(1))
        val preparation = CompletableDeferred<Unit>()
        share.beforeImageShare = { preparation.await() }

        model.onClickShareImage()
        model.onClickShareImage()
        runCurrent()
        assertTrue(model.isPreparingShare.value)
        assertEquals(listOf(image(1).imageUrl), share.urls)

        preparation.completeExceptionally(IllegalStateException("download failed"))
        runCurrent()
        assertFalse(model.isPreparingShare.value)
        assertEquals("download failed", assertIs<RandomImageState.Error>(model.state().value).message)

        share.beforeImageShare = {}
        model.onClickShareImage()
        runCurrent()
        assertEquals(listOf(image(1).imageUrl, image(1).imageUrl), share.urls)
        assertFalse(model.isPreparingShare.value)
    }

    @Test
    fun cancelShareStopsPreparationAndAllowsAnotherAttempt() = runTest {
        settle()
        model.obtainImageState(1, image(1).imageUrl, loaded(1))
        val download = CompletableDeferred<Unit>()
        var stopped = false
        share.beforeImageShare = {
            try {
                download.await()
            } finally {
                stopped = true
            }
        }

        model.onClickShareImage()
        assertTrue(model.isPreparingShare.value)
        model.cancelSharePreparation()
        runCurrent()

        assertTrue(stopped)
        assertFalse(model.isPreparingShare.value)
        assertIs<RandomImageState.Success>(model.state().value)

        share.beforeImageShare = {}
        model.onClickShareImage()
        assertEquals(listOf(image(1).imageUrl, image(1).imageUrl), share.urls)
        assertFalse(model.isPreparingShare.value)
    }

    @Test
    fun linkShareUsesTheOriginalUrlWithoutPreparingAnAttachment() = runTest {
        repository.fetch = { listOf(
            image(1).copy(imageData = ImageSourceUi("https://example.com/art/1", "safe")),
            image(2)
        ) }
        settle()
        model.obtainImageState(1, image(1).imageUrl, loaded(1))

        model.onClickShareLink()
        model.onPageChanged(1)
        runCurrent()

        assertEquals(listOf(image(1).imageUrl), share.links)
        assertTrue(share.urls.isEmpty())
        assertFalse(model.isPreparingShare.value)
        model.imageLinksCopied.first()
    }

    @Test
    fun savingFavoriteCapturesMetadataForClickedImageBeforePageChanges() = runTest {
        repository.fetch = { listOf(
            image(1).copy(colorPalette = listOf(listOf(1, 2, 3)),
                imageData = ImageSourceUi("https://example.com/art/1", "safe", "Artist 1", listOf("tag-1"))),
            image(2).copy(colorPalette = listOf(listOf(4, 5, 6)),
                imageData = ImageSourceUi("https://example.com/art/2", "suggestive", "Artist 2", listOf("tag-2")))
        ) }
        settle()
        model.obtainImageState(1, image(1).imageUrl, loaded(1))
        model.obtainImageState(2, image(2).imageUrl, loaded(2))
        model.onClickAddToFavorite()
        model.onPageChanged(1)
        settle()
        assertEquals(com.markettwits.cache.image.FavoriteImageMetadata("Artist 1", "safe", "https://example.com/art/1",
            listOf("tag-1"), listOf(listOf(1, 2, 3))), repository.favoriteMetadata.single())
    }

    @Test
    fun filterChangeRejectsLateResponseAndClearsLoadedState() = runTest {
        val oldResponse = CompletableDeferred<List<RandomImageState.Success>>()
        repository.fetch = { selected ->
            if (selected == listOf("safe")) withContext(NonCancellable) { oldResponse.await() }
            else listOf(image(99))
        }
        runCurrent()
        filters.map(listOf("suggestive"))
        runCurrent()
        assertEquals(listOf(99), model.images().value.map { (it as RandomImageState.Success).id })
        oldResponse.complete(listOf(image(1)))
        settle()
        model.obtainImageState(1, image(1).imageUrl, loaded(1))
        assertEquals(listOf(99), model.images().value.map { (it as RandomImageState.Success).id })
        assertIs<ImageState.Loading>(model.loadedImageState().value)
        assertEquals(listOf(listOf("safe"), listOf("suggestive")), repository.requests)
    }

    @Test
    fun changingFiltersResetsPageAndFavoriteUsesActualImageRating() = runTest {
        settle()
        model.onPageChanged(1)
        repository.fetch = { listOf(image(99, "explicit")) }
        filters.map(listOf("safe", "explicit"))
        settle()
        assertEquals(0, model.currentIndex().value)
        assertIs<ImageState.Loading>(model.loadedImageState().value)
        model.obtainImageState(99, image(99).imageUrl, loaded(99))
        model.onClickAddToFavorite()
        settle()
        assertEquals(listOf(99 to true), repository.favorites)
    }

    @Test
    fun initialNetworkFailureCanBeRetried() = runTest {
        repository.fetch = { throw IllegalStateException("network unavailable") }
        settle()
        assertEquals("network unavailable", assertIs<RandomImageState.Error>(model.state().value).message)
        repository.fetch = { listOf(image(1)) }
        model.fetchRandomImage()
        settle()
        assertEquals(1, assertIs<RandomImageState.Success>(model.state().value).id)
    }

    @Test
    fun failedPaginationKeepsFeedAndDeduplicatesRetryWithoutMovingPage() = runTest {
        settle()
        repository.fetch = { throw IllegalStateException("timeout") }
        model.onPageChanged(2)
        settle()
        assertEquals(5, model.images().value.size)
        assertEquals("timeout", assertIs<RandomImageState.Error>(model.state().value).message)
        repository.fetch = { listOf(image(5), image(6), image(6)) }
        model.onPageChanged(2)
        settle()
        assertEquals((1..6).toList(), model.images().value.map { (it as RandomImageState.Success).id })
        assertEquals(2, model.currentIndex().value)
    }

    @Test
    fun repeatedNextClicksAtEndDoNotLaunchConcurrentBatches() = runTest {
        settle()
        val response = CompletableDeferred<List<RandomImageState.Success>>()
        repository.fetch = { response.await() }
        model.onPageChanged(4)
        runCurrent()
        repeat(5) { model.fetchRandomImage() }
        runCurrent()
        assertEquals(2, repository.requests.size)
        response.complete(listOf(image(6)))
        settle()
        assertEquals(6, model.images().value.size)
        assertEquals(4, model.currentIndex().value)
    }

    @Test
    fun manualSwipeSelectionNeverIssuesAnAnimationCommand() = runTest {
        settle()
        model.onPageChanged(1)
        assertEquals(1, model.currentIndex().value)
        assertNull(model.requestedPage().value)
        model.onPageChanged(0)
        assertEquals(0, model.currentIndex().value)
        assertNull(model.requestedPage().value)
    }

    @Test
    fun nextWaitsForPagerAndIgnoresIntermediatePageReports() = runTest {
        settle()
        model.obtainImageState(1, image(1).imageUrl, loaded(1))
        model.fetchRandomImage()
        val request = model.requestedPage().value!!
        assertEquals(1, request.page)
        assertEquals(0, model.currentIndex().value)
        model.onPageChanged(0)
        model.onClickShareImage()
        runCurrent()
        assertTrue(share.urls.isEmpty())
        assertEquals(request, model.requestedPage().value)
        model.onNavigationCompleted(request)
        assertEquals(1, model.currentIndex().value)
        assertNull(model.requestedPage().value)
    }

    @Test
    fun staleNavigationCompletionCannotOverrideFilterReset() = runTest {
        settle()
        model.fetchRandomImage()
        val oldRequest = model.requestedPage().value!!
        repository.fetch = { listOf(image(99), image(100)) }
        filters.map(listOf("suggestive"))
        runCurrent()
        val reset = model.requestedPage().value!!
        model.onNavigationCompleted(oldRequest)
        assertEquals(reset, model.requestedPage().value)
        assertEquals(0, model.currentIndex().value)
        model.onNavigationCompleted(reset)
        assertEquals(99, assertIs<RandomImageState.Success>(model.state().value).id)
    }

    @Test
    fun interruptedNextCanSettleOnTheOriginalPageWithoutLeavingActionsLocked() = runTest {
        settle()
        model.obtainImageState(1, image(1).imageUrl, loaded(1))
        model.fetchRandomImage()
        val request = model.requestedPage().value!!
        model.onNavigationCompleted(request, settledPage = 0)
        assertEquals(0, model.currentIndex().value)
        assertNull(model.requestedPage().value)
        model.onClickShareImage()
        runCurrent()
        assertEquals(listOf(image(1).imageUrl), share.urls)
    }

    @Test
    fun loadingIndicatorCoversTheRequestAndClearsAfterFailureAndRetry() = runTest {
        val response = CompletableDeferred<List<RandomImageState.Success>>()
        repository.fetch = { response.await() }
        runCurrent()
        assertTrue(model.isFetching().value)
        response.completeExceptionally(IllegalStateException("offline"))
        settle()
        assertFalse(model.isFetching().value)
        repository.fetch = { listOf(image(1)) }
        model.retryLoading()
        assertTrue(model.isFetching().value)
        settle()
        assertFalse(model.isFetching().value)
        assertEquals(1, assertIs<RandomImageState.Success>(model.state().value).id)
    }

    @Test
    fun oldCancelledRequestCannotHideNewFilterLoadingIndicator() = runTest {
        val oldResponse = CompletableDeferred<List<RandomImageState.Success>>()
        val newResponse = CompletableDeferred<List<RandomImageState.Success>>()
        repository.fetch = { selected ->
            if (selected == listOf("safe")) withContext(NonCancellable) { oldResponse.await() }
            else newResponse.await()
        }
        runCurrent()
        filters.map(listOf("suggestive"))
        runCurrent()
        oldResponse.complete(listOf(image(1)))
        runCurrent()
        assertTrue(model.isFetching().value)
        newResponse.complete(listOf(image(99)))
        settle()
        assertFalse(model.isFetching().value)
        assertEquals(99, assertIs<RandomImageState.Success>(model.state().value).id)
    }

    @Test
    fun stalledNetworkReleasesInitialNavigationAndRetryRecovers() = runTest {
        repository.fetch = { kotlinx.coroutines.awaitCancellation() }
        runCurrent()
        assertTrue(model.isFetching().value)
        advanceUntilIdle()
        assertFalse(model.isFetching().value)
        assertNull(model.requestedPage().value)
        assertIs<RandomImageState.Error>(model.state().value)
        repository.fetch = { listOf(image(100)) }
        model.retryLoading()
        model.retryLoading()
        settle()
        assertEquals(2, repository.requests.size)
        assertEquals(100, assertIs<RandomImageState.Success>(model.state().value).id)
    }

    @Test
    fun networkHandoverKeepsCurrentPhotoUntilTheNewPageArrives() = runTest {
        settle()
        val previous = model.images().value
        repository.fetch = { kotlinx.coroutines.awaitCancellation() }
        val index = previous.lastIndex
        model.onPageChanged(index)
        advanceUntilIdle()
        assertEquals(previous, model.images().value)
        assertEquals(index, model.currentIndex().value)
        assertFalse(model.isFetching().value)
        repository.fetch = { listOf(image(500)) }
        model.retryLoading()
        settle()
        assertEquals(previous + image(500), model.images().value)
        assertEquals(index, model.currentIndex().value)
    }

    @Test
    fun explicitPaginationRetryDoesNotAdvanceOrLaunchDuplicateRequests() = runTest {
        settle()
        repository.fetch = { throw IllegalStateException("offline") }
        model.onPageChanged(4)
        settle()
        val response = CompletableDeferred<List<RandomImageState.Success>>()
        repository.fetch = { response.await() }
        repeat(3) { model.retryLoading() }
        runCurrent()
        assertEquals(3, repository.requests.size)
        assertTrue(model.isFetching().value)
        response.complete(listOf(image(6)))
        settle()
        assertEquals(4, model.currentIndex().value)
        assertNull(model.requestedPage().value)
        assertFalse(model.isFetching().value)
    }

    @Test
    fun longSessionRetainsActiveImageAndBoundsHistory() = runTest {
        var next = 1
        repository.fetch = { List(10) { image(next++) } }
        settle()
        repeat(30) {
            val index = model.images().value.lastIndex
            val current = model.images().value[index] as RandomImageState.Success
            model.obtainImageState(current.id, current.imageUrl, loaded(current.id))
            model.onPageChanged(index)
            settle()
            assertTrue(model.images().value.size <= 100)
            assertEquals(current, model.images().value[model.currentIndex().value])
            assertEquals(current.id, assertIs<ImageState.Success>(model.loadedImageState().value).id)
        }
        model.onClickShareImage()
        settle()
        assertEquals(listOf(image(300).imageUrl), share.urls)
    }

    private fun TestScope.settle() {
        advanceUntilIdle()
        model.requestedPage().value?.let { model.onNavigationCompleted(it) }
        advanceUntilIdle()
    }

    private fun image(id: Int, rating: String = "safe") = RandomImageState.Success(
        id, "https://images.example/$id.jpg", emptyList(), ImageSourceUi("", rating)
    )
    private fun loaded(id: Int) = ImageState.Success(id, image(id).imageUrl, 400, 600, false)

    private inner class FakeRepository : RandomImageRepository {
        var fetch: suspend (List<String>) -> List<RandomImageState.Success> = { (1..5).map { image(it) } }
        val requests = mutableListOf<List<String>>()
        val favorites = mutableListOf<Pair<Int, Boolean>>()
        val favoriteMetadata = mutableListOf<com.markettwits.cache.image.FavoriteImageMetadata?>()
        override suspend fun fetchRandomImages(filters: List<String>, limit: Int): List<RandomImageState.Success> {
            requests.add(filters)
            return fetch(filters)
        }
        override suspend fun toggleFavorite(id: Int, width: Int, height: Int, url: String, isProtected: Boolean, metadata: com.markettwits.cache.image.FavoriteImageMetadata?) {
            favorites.add(id to isProtected)
            favoriteMetadata.add(metadata)
        }
    }
    private class FakeShare : ImageIntentAction.ShareImage {
        val urls = mutableListOf<String>()
        val links = mutableListOf<String>()
        var beforeImageShare: suspend () -> Unit = {}
        override suspend fun shareImage(imagePath: String) {
            urls.add(imagePath)
            beforeImageShare()
        }
        override suspend fun shareImages(imagePaths: List<String>) {
            error("The feed only shares one image at a time")
        }
        override suspend fun shareImageLink(imageUrl: String): ImageIntentAction.LinkShareResult {
            links.add(imageUrl)
            return ImageIntentAction.LinkShareResult.Copied
        }
    }
}

internal class FakeCache : ImageCacheRepository {
    private val images = MutableStateFlow(emptyList<ImageFavoriteCache>())
    val additions = mutableListOf<ImageFavoriteCache>()
    var beforeAdd: suspend () -> Unit = { }
    override suspend fun removeForUndo(expected: Set<com.markettwits.cache.image.FavoriteIdentity>) = com.markettwits.cache.image.FavoriteImageRemoval(emptyList(), emptyList())
    override suspend fun restoreRemoved(removals: List<com.markettwits.cache.image.FavoriteImageRemoval>) = Unit
    override fun observe() = images
    override suspend fun addToFavorite(id: Int, width: Int, height: Int, url: String, isProtected: Boolean, metadata: com.markettwits.cache.image.FavoriteImageMetadata?) {
        beforeAdd()
        val saved = ImageFavoriteCache(id, url, width, height, 0L, isProtected, metadata)
        additions.add(saved)
        images.value += saved
    }
    override suspend fun addOrDelete(id: Int, width: Int, height: Int, url: String, isProtected: Boolean, metadata: com.markettwits.cache.image.FavoriteImageMetadata?) = Unit
}
