package com.markettwits.waifupics.random.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.markettwits.cache.image.ImageCacheRepository
import com.markettwits.cache.image.FavoriteImageMetadata
import com.markettwits.image_action.api.ImageIntentAction
import com.markettwits.waifupics.communication.StateCommunication
import com.markettwits.waifupics.filter.viewmodel.FilterCommunication
import com.markettwits.waifupics.random.components.image_state.ImageState
import com.markettwits.waifupics.random.data.RandomImageRepository
import com.markettwits.waifupics.random.model.RandomImageState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.delay
import com.markettwits.waifupics.random.model.ImageSourceUi
import com.markettwits.waifupics.settings.LastSafePhoto
import com.markettwits.waifupics.settings.WaifuPicsAppSettings

private const val FEED_TIMEOUT_MS = 20_000L

interface ImageViewModel : StateCommunication.State<RandomImageState> {
    fun images(): StateFlow<List<RandomImageState>>
    fun currentIndex(): StateFlow<Int>
    fun loadedImageState(): StateFlow<ImageState>
    fun favorites(): StateFlow<Set<Int>>
    fun requestedPage(): StateFlow<PagerNavigation?>
    fun isFetching(): StateFlow<Boolean>
    fun loadingError(): StateFlow<String?>
    fun retryLoading()
    fun onNavigationCompleted(request: PagerNavigation, settledPage: Int = request.page)
    fun onPageChanged(index: Int)
    val isPreparingShare: StateFlow<Boolean>
    val imageLinksCopied: Flow<Unit>
    fun onClickShareImage()
    fun cancelSharePreparation()
    fun onClickShareLink()
    fun onClickAddToFavorite()
    fun onDoubleTapFavorite(imageId: Int): Boolean
    fun fetchRandomImage()
    fun obtainImageState(id: Int, imageUrl: String, state: ImageState)

    class Base(
        private val filterResult: FilterCommunication,
        private val randomImageCommunication: RandomImageCommunication,
        private val loadedImageCommunication: LoadedImageCommunication,
        private val repository: RandomImageRepository,
        private val shareImageAction: ImageIntentAction.ShareImage,
        private val cache: ImageCacheRepository,
        private val libraryDispatcher: CoroutineDispatcher = Dispatchers.Default,
        private val settings: WaifuPicsAppSettings? = null
    ) : ViewModel(), ImageViewModel {
        private val images = MutableStateFlow<List<RandomImageState>>(emptyList())
        private val currentIndex = MutableStateFlow(0)
        private val loadedById = mutableMapOf<Int, ImageState>()
        private val favorites = MutableStateFlow<Set<Int>>(emptySet())
        private val requestedPage = MutableStateFlow<PagerNavigation?>(null)
        private val isFetching = MutableStateFlow(false)
        private val loadingError = MutableStateFlow<String?>(null)
        private val preparingShare = MutableStateFlow(false)
        override val isPreparingShare = preparingShare.asStateFlow()
        private var shareJob: Job? = null
        private val copiedLinks = Channel<Unit>(Channel.CONFLATED)
        override val imageLinksCopied = copiedLinks.receiveAsFlow()
        private var navigationSequence = 0L
        private var bookmarkJob: Job? = null
        private var batchJob: Job? = null
        private var generation = 0
        private var filters: List<String> = emptyList()
        private val pendingFavorites = mutableSetOf<Int>()

        init {
            viewModelScope.launch {
                try {
                    cache.observe()
                        .map { images -> images.mapTo(HashSet(images.size)) { it.id } }
                        .flowOn(libraryDispatcher)
                        .collect { favorites.value = it }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    showError(e)
                }
            }
            viewModelScope.launch {
                filterResult.state().collect { selected ->
                    filters = selected.toList()
                    generation++
                    batchJob?.cancel()
                    bookmarkJob?.cancel()
                    navigateTo(0)
                    images.value = emptyList()
                    loadedById.clear()
                    currentIndex.value = 0
                    loadedImageCommunication.map(ImageState.Loading)
                    randomImageCommunication.map(RandomImageState.Progress)
                    if (generation == 1 && "safe" in filters) restorePhoto()
                    requestBatch(advance = false)
                }
            }
        }

        private suspend fun restorePhoto() {
            val photo = try {
                // First access may wait for the settings store and the initial composition.
                // A short deadline here drops a valid bookmark on slower cold starts.
                settings?.settings()?.lastSafePhoto
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null // Settings are optional on a cold start.
            } ?: return
            if (!photo.url.startsWith("https://") || filters != filterResult.state().value) return
            val item = RandomImageState.Success(photo.id, photo.url, photo.palette,
                ImageSourceUi(photo.source, "safe", photo.artist, photo.tags))
            images.value = listOf(item)
            publishCurrentImage()
        }

        // Do not remember speculative pager neighbours or images from restricted categories.
        private fun rememberPhoto() {
            val store = settings ?: return
            bookmarkJob?.cancel()
            val photo = currentImage() ?: return
            if (currentLoadedImage() == null || photo.imageData.ageRating != "safe" ||
                !photo.imageUrl.startsWith("https://")) return
            bookmarkJob = viewModelScope.launch {
                delay(350)
                if (currentImage() != photo || currentLoadedImage() == null) return@launch
                val data = photo.imageData
                val saved = LastSafePhoto(photo.id, photo.imageUrl, photo.colorPalette,
                    data.sourceUrl, data.artistName, data.tags)
                try {
                    if (store.settings().lastSafePhoto != saved) store.updateSettings { it.copy(lastSafePhoto = saved) }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // A storage error must not interrupt the feed.
                }
            }
        }

        override fun images() = images.asStateFlow()
        override fun currentIndex() = currentIndex.asStateFlow()
        override fun loadedImageState() = loadedImageCommunication.state()
        override fun favorites() = favorites.asStateFlow()
        override fun requestedPage() = requestedPage.asStateFlow()
        override fun isFetching() = isFetching.asStateFlow()
        override fun loadingError() = loadingError.asStateFlow()

        override fun retryLoading() {
            if (batchJob?.isActive == true || requestedPage.value != null) return
            if (images.value.isEmpty()) randomImageCommunication.map(RandomImageState.Progress)
            requestBatch(advance = false)
        }
        override fun state() = randomImageCommunication.state()

        private fun currentImage() =
            images.value.getOrNull(currentIndex.value) as? RandomImageState.Success

        private fun currentLoadedImage(): ImageState.Success? =
            if (requestedPage.value != null) null
            else currentImage()?.let { loadedById[it.id] as? ImageState.Success }

        private fun navigateTo(page: Int) {
            requestedPage.value = PagerNavigation(++navigationSequence, page)
        }

        override fun onNavigationCompleted(request: PagerNavigation, settledPage: Int) {
            if (requestedPage.value != request || settledPage !in images.value.indices) return
            currentIndex.value = settledPage
            requestedPage.value = null
            publishCurrentImage()
        }

        override fun onClickShareImage() {
            val image = currentLoadedImage() ?: return
            if (!preparingShare.compareAndSet(expect = false, update = true)) return
            shareJob = viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
                try {
                    shareImageAction.shareImage(image.networkUrl)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    showError(e)
                } finally {
                    preparingShare.value = false
                }
            }
        }

        override fun cancelSharePreparation() {
            shareJob?.cancel()
        }

        override fun onClickShareLink() {
            val image = currentLoadedImage() ?: return
            viewModelScope.launch {
                try {
                    if (shareImageAction.shareImageLink(image.networkUrl) == ImageIntentAction.LinkShareResult.Copied) {
                        copiedLinks.trySend(Unit)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    showError(e)
                }
            }
        }

        override fun onClickAddToFavorite() {
            val image = currentLoadedImage() ?: return
            saveFavorite(image, addOnly = false)
        }

        override fun onDoubleTapFavorite(imageId: Int): Boolean {
            val image = currentLoadedImage()?.takeIf { it.id == imageId } ?: return false
            return saveFavorite(image, addOnly = true)
        }

        private fun saveFavorite(image: ImageState.Success, addOnly: Boolean): Boolean {
            val info = currentImage()?.takeIf { it.id == image.id && it.imageUrl == image.networkUrl }
                ?: return false
            // Repeated double taps may replay the heart, but must never toggle or duplicate a save.
            if (image.id in pendingFavorites) return addOnly
            if (addOnly && image.id in favorites.value) return true
            pendingFavorites.add(image.id)
            val metadata = FavoriteImageMetadata(info.imageData.artistName, info.imageData.ageRating,
                info.imageData.sourceUrl, info.imageData.tags, info.colorPalette)
            viewModelScope.launch {
                try {
                    if (addOnly) {
                        cache.addToFavorite(
                            image.id, image.width, image.height, image.networkUrl, image.protected, metadata
                        )
                    } else {
                        repository.toggleFavorite(
                            image.id, image.width, image.height, image.networkUrl, image.protected, metadata
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    showError(e)
                } finally {
                    pendingFavorites.remove(image.id)
                }
            }
            return true
        }

        override fun fetchRandomImage() {
            if (requestedPage.value != null) return
            val next = currentIndex.value + 1
            if (next in images.value.indices) {
                navigateTo(next)
            } else if (batchJob?.isActive != true) {
                if (images.value.isEmpty()) randomImageCommunication.map(RandomImageState.Progress)
                requestBatch(advance = true)
            }
        }

        private fun requestBatch(advance: Boolean) {
            val requestGeneration = generation
            val requestFilters = filters
            val requestedIndex = currentIndex.value
            isFetching.value = true
            loadingError.value = null
            batchJob = viewModelScope.launch {
                try {
                    // A lost connection can leave the transport pending after a Wi-Fi handover.
                    // Keep the existing pages usable and offer retry without duplicating requests.
                    val batch = withTimeoutOrNull(FEED_TIMEOUT_MS) {
                        repository.fetchRandomImages(requestFilters, 10)
                    } ?: error("Image request timed out")
                    // A cancelled source may still finish; old filters must not re-enter the feed.
                    if (requestGeneration != generation) return@launch
                    val existingIds = images.value.mapNotNullTo(mutableSetOf()) {
                        (it as? RandomImageState.Success)?.id
                    }
                    val additions = batch.distinctBy { it.id }.filter { it.id !in existingIds }
                    if (additions.isEmpty()) {
                        if (images.value.isEmpty()) requestedPage.value = null
                        val message = "No new images. Try again."
                        loadingError.value = message
                        randomImageCommunication.map(RandomImageState.Error(message))
                        return@launch
                    }
                    val wasEmpty = images.value.isEmpty()
                    val combined = images.value + additions
                    // Rebase both pager and model on the same image when the history window moves.
                    val drop = (combined.size - 100).coerceIn(0, currentIndex.value)
                    if (drop > 0) {
                        val target = requestedPage.value?.page ?: currentIndex.value
                        val step = if (advance && currentIndex.value == requestedIndex) 1 else 0
                        requestedPage.value = PagerNavigation(++navigationSequence, (target - drop + step).coerceAtLeast(0), true)
                        currentIndex.value -= drop
                        combined.take(drop).filterIsInstance<RandomImageState.Success>().forEach { loadedById.remove(it.id) }
                    }
                    images.value = combined.drop(drop)
                    if (wasEmpty) {
                        currentIndex.value = 0
                        if (requestedPage.value == null) navigateTo(0)
                    }
                    else if (drop == 0 && advance && currentIndex.value == requestedIndex) {
                        navigateTo((requestedIndex + 1).coerceAtMost(images.value.lastIndex))
                    }
                    publishCurrentImage()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (requestGeneration == generation) {
                        if (images.value.isEmpty()) requestedPage.value = null
                        loadingError.value = e.message ?: "Could not complete the action"
                        showError(e)
                    }
                } finally {
                    if (requestGeneration == generation) isFetching.value = false
                }
            }
        }

        override fun onPageChanged(index: Int) {
            if (index !in images.value.indices || requestedPage.value != null) return
            currentIndex.value = index
            publishCurrentImage()
            if (batchJob?.isActive != true && images.value.size - index <= 3) {
                requestBatch(advance = false)
            }
        }

        private fun publishCurrentImage() {
            val image = currentImage() ?: return
            randomImageCommunication.map(image)
            loadedImageCommunication.map(loadedById[image.id] ?: ImageState.Loading)
            rememberPhoto()
        }

        override fun obtainImageState(id: Int, imageUrl: String, state: ImageState) {
            val image = images.value.firstOrNull {
                it is RandomImageState.Success && it.id == id && it.imageUrl == imageUrl
            } as? RandomImageState.Success ?: return
            val normalized = if (state is ImageState.Success) {
                if (state.id != id || state.networkUrl != imageUrl) return
                state.copy(protected = image.imageData.ageRating in setOf("borderline", "explicit"))
            } else state
            loadedById[id] = normalized
            if (currentImage()?.id == id) {
                loadedImageCommunication.map(normalized)
                rememberPhoto()
            }
        }

        private fun showError(error: Exception) {
            randomImageCommunication.map(RandomImageState.Error(error.message ?: "Could not complete the action"))
        }
    }
}

data class PagerNavigation(val sequence: Long, val page: Int, val immediate: Boolean = false)

interface RandomImageCommunication : StateCommunication.Mutable<RandomImageState> {
    class Base : StateCommunication.Abstract<RandomImageState>(RandomImageState.Initial),
        RandomImageCommunication
}

interface LoadedImageCommunication : StateCommunication.Mutable<ImageState> {
    class Base : StateCommunication.Abstract<ImageState>(ImageState.Loading),
        LoadedImageCommunication
}
