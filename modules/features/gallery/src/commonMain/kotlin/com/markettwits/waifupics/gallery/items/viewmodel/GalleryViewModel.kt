package com.markettwits.waifupics.gallery.items.viewmodel

import com.markettwits.image_action.api.ImageBatch
import com.markettwits.image_action.api.ImageTooLarge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.yield
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.markettwits.cache.image.FavoriteAlbum
import com.markettwits.cache.image.AlbumRemoval
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.markettwits.cache.image.FavoriteAlbums
import com.markettwits.waifupics.gallery.items.model.AlbumSort
import com.markettwits.waifupics.gallery.items.model.GalleryCollections
import com.markettwits.waifupics.gallery.items.model.galleryCollections
import com.markettwits.waifupics.gallery.items.model.member
import com.markettwits.waifupics.gallery.items.model.GalleryQuery
import com.markettwits.waifupics.gallery.items.model.GallerySearch
import com.markettwits.waifupics.settings.WaifuPicsAppSettings
import com.markettwits.waifupics.gallery.items.model.GalleryLayout
import com.markettwits.waifupics.gallery.items.model.toggleGalleryGroup
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import com.markettwits.waifupics.gallery.galleryIoDispatcher
import com.markettwits.waifupics.gallery.items.model.identity
import kotlinx.coroutines.withContext
import kotlinx.coroutines.async
import kotlinx.coroutines.Deferred
import com.markettwits.image_action.api.ImageIntentAction
import com.markettwits.waifupics.communication.StateCommunication
import com.markettwits.waifupics.gallery.common.GalleryRepository
import com.markettwits.waifupics.gallery.common.GalleryDeletion
import com.markettwits.waifupics.gallery.items.components.communication.DetailCommunication
import com.markettwits.waifupics.gallery.items.components.communication.GalleryCommunication
import com.markettwits.waifupics.gallery.items.components.communication.SelectedImageCommunication
import com.markettwits.waifupics.gallery.items.components.communication.SelectedModeCommunication
import com.markettwits.waifupics.gallery.items.model.ImageFavoriteUi
import com.markettwits.waifupics.gallery.items.model.ImageFavoriteUiState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import com.markettwits.waifupics.gallery.items.model.GalleryBookmark
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow

interface GalleryViewModel : StateCommunication.State<ImageFavoriteUiState> {

    fun toDetail(image: ImageFavoriteUi.Base, source: ImageFavoriteUiState): Boolean

    suspend fun restoreDetail(bookmark: GalleryBookmark): Boolean

    fun favoriteImages()


    fun selectedPhotoState(): List<ImageFavoriteUi>

    fun selectedState(): StateFlow<Boolean>

    fun selection(id: Int)

    fun selectGroup(ids: Set<Int>)

    fun replaceSelection(ids: Set<Int>, keepMode: Boolean = false)

    fun finishSelectionGesture()

    /** The first visible photo survives re-creation even when a row contains different items. */
    var viewportPhotoId: Int?
    fun layout(): StateFlow<GalleryLayout?>

    fun setLayout(layout: GalleryLayout)

    enum class Notice { SaveFailed, ShareFailed, TooLarge, Saved, Cancelled, SettingsFailed, AlbumFailed }
    val notices: Flow<Notice>
    val hiddenCount: StateFlow<Int>
    val hiddenMode: StateFlow<Boolean>
    fun setHiddenMode(enabled: Boolean)
    val collections: StateFlow<GalleryCollections>
    fun openCollection(key: String?)
    fun sortAlbums(sort: AlbumSort)
    fun removeFromAlbum(images: List<ImageFavoriteUi>)
    data class AlbumUndo(val removal: AlbumRemoval, val token: Long, val failed: Boolean = false)
    val albumUndo: StateFlow<AlbumUndo?>
    fun finishAlbumUndo(notice: AlbumUndo, restore: Boolean)
    fun clearAlbumUndo()
    val query: StateFlow<GalleryQuery?>
    fun search(query: GalleryQuery?)

    val imageLinksCopied: Flow<Unit>

    val preparation: StateFlow<ImageBatch?>
    fun saveImages()

    fun shareImages()

    fun cancelSharePreparation()

    fun shareImageLink()

    fun delete()

    fun clearSelection()

    class Base(
        private val galleryCommunication: GalleryCommunication,
        private val repository: GalleryRepository,
        private val detailCommunication: DetailCommunication,
        private val selectedModeCommunication: SelectedModeCommunication,
        private val selectedImageCommunication: SelectedImageCommunication,
        private val imageIntentAction: ImageIntentAction.ShareImage,
        private val settings: WaifuPicsAppSettings,
        private val albums: FavoriteAlbums,
        private val deletion: GalleryDeletion
    ) : ViewModel(), StateCommunication.State<ImageFavoriteUiState>, GalleryViewModel {

        private val events = Channel<Notice>(Channel.CONFLATED)
        override val notices = events.receiveAsFlow()
        private val allImages = GalleryCommunication.Base()
        private val hidden = MutableStateFlow(false)
        override val hiddenMode = hidden.asStateFlow()
        private val count = MutableStateFlow(0)
        override val hiddenCount = count.asStateFlow()
        private val searchQuery = MutableStateFlow<GalleryQuery?>(null)
        override val query = searchQuery.asStateFlow()
        private val library = MutableStateFlow(GalleryCollections())
        override val collections = library.asStateFlow()
        private var albumSort = AlbumSort.Name
        override fun sortAlbums(sort: AlbumSort) {
            albumSort = sort
            publish(allImages.state().value)
        }

        override var viewportPhotoId: Int? = null
        private val albumsReady = MutableStateFlow(false)
        private var albumSnapshot = emptyList<FavoriteAlbum>()
        private class SectionIndex(
            val hiddenCount: Int, val collections: GalleryCollections, val search: GallerySearch
        )

        private var requestedCollection: String? = null
        private var index: Deferred<SectionIndex>? = null
        private var searchJob: Job? = null
        private var reader: Job? = null
        private var available = emptyMap<Int, ImageFavoriteUi.Base>()

        override fun setHiddenMode(enabled: Boolean) {
            if (enabled == hidden.value) return
            clearSelection()
            detailCommunication.map(ImageFavoriteUi.Initial)
            searchQuery.value = null
            library.value = GalleryCollections()
            viewportPhotoId = null
            clearAlbumUndo()
            clearVisibleSection()
            hidden.value = enabled
            publish(allImages.state().value, null)
        }

        override fun openCollection(key: String?) {
            viewportPhotoId = null
            clearSelection()
            searchQuery.value = null
            clearVisibleSection()
            publish(allImages.state().value, key)
        }

        private fun clearVisibleSection() {
            searchJob?.cancel()
            available = emptyMap()
            galleryCommunication.map(ImageFavoriteUiState.Loading)
        }

        private val albumWrites = Mutex()
        private val pendingUndo = MutableStateFlow<AlbumUndo?>(null)
        override val albumUndo = pendingUndo.asStateFlow()
        private var undoToken = 0L
        private var session = 0L

        override fun clearAlbumUndo() {
            session++
            pendingUndo.value = null
        }

        override fun finishAlbumUndo(notice: AlbumUndo, restore: Boolean) {
            viewModelScope.launch {
                albumWrites.withLock {
                    if (pendingUndo.value != notice) return@withLock
                    try {
                        if (restore) albums.undoRemoval(notice.removal)
                        pendingUndo.compareAndSet(notice, null)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        pendingUndo.compareAndSet(notice, notice.copy(token = ++undoToken, failed = true))
                    }
                }
            }
        }

        override fun removeFromAlbum(images: List<ImageFavoriteUi>) {
            val album = library.value.active?.album ?: return
            val members = images.mapNotNull { it.member() }.toSet()
            if (members.isEmpty()) return
            val owner = session
            viewModelScope.launch {
                try {
                    albumWrites.withLock {
                        val change = albums.remove(album.id, album.hidden, members) ?: return@withLock
                        if (owner != session) return@withLock
                        val combined = change.including(pendingUndo.value?.removal)
                        pendingUndo.value = AlbumUndo(combined, ++undoToken)
                        if (library.value.active?.key == album.id) {
                            replaceSelection(selectedPhotoState().filterNot { it.member() in members }.mapTo(linkedSetOf()) { it.id })
                        }
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    events.trySend(Notice.AlbumFailed)
                }
            }
        }

        private fun publish(source: ImageFavoriteUiState, key: String? = requestedCollection) {
            requestedCollection = key
            val showHidden = hidden.value
            val albums = albumSnapshot
            val sort = albumSort
            index?.cancel()
            // The expensive projection is shared by all edits of the same search.
            index = viewModelScope.async(Dispatchers.Default) {
                val hiddenCount = source.items.count { it is ImageFavoriteUi.Protected }
                val section = source.forSection(showHidden)
                yield()
                val snapshot = galleryCollections(section, albums, showHidden, key, sort = sort)
                yield()
                SectionIndex(hiddenCount, snapshot, GallerySearch(snapshot.filter(section)))
            }
            showResults()
        }

        override fun search(query: GalleryQuery?) {
            if (query == searchQuery.value) return
            viewportPhotoId = null
            val typing = !query?.text.isNullOrBlank() && query.text != searchQuery.value?.text
            searchQuery.value = query
            showResults(typing)
        }

        private fun showResults(typing: Boolean = false) {
            searchJob?.cancel()
            val source = index ?: return
            val query = searchQuery.value
            searchJob = viewModelScope.launch {
                val section = source.await()
                if (source !== index) return@launch
                count.value = section.hiddenCount
                library.value = section.collections
                requestedCollection = section.collections.active?.key
                if (typing) delay(100)
                val (visible, byId) = withContext(Dispatchers.Default) {
                    val results = section.search.results(query)
                    val map = buildMap {
                        results.items.forEachIndexed { i, photo ->
                            if (i % 1024 == 0) yield()
                            if (photo is ImageFavoriteUi.Base) put(photo.id, photo)
                        }
                    }
                    results to map
                }
                if (source !== index || query != searchQuery.value) return@launch
                applyResults(visible, byId)
            }
        }

        private fun applyResults(visible: ImageFavoriteUiState, byId: Map<Int, ImageFavoriteUi.Base>) {
            available = byId
            galleryCommunication.map(visible)
            val previous = selectedPhotoState()
            if (previous.isNotEmpty()) {
                // A refreshed list can reuse the same numeric ID for a different favorite.
                replaceSelection(previous.mapNotNullTo(linkedSetOf()) { photo ->
                    photo.id.takeIf { available[it]?.identity() == photo.identity() }
                })
            }
        }

        private val copiedLinks = Channel<Unit>(Channel.CONFLATED)
        override val imageLinksCopied = copiedLinks.receiveAsFlow()
        private val active = MutableStateFlow<ImageBatch?>(null)
        override val preparation = active.asStateFlow()
        private var shareJob: Job? = null

        private val layoutState = MutableStateFlow<GalleryLayout?>(null)

        init {
            viewModelScope.launch { allImages.state().collect { publish(it) } }
            viewModelScope.launch {
                try {
                    albums.updates.collect {
                        albumSnapshot = it
                        publish(allImages.state().value)
                        albumsReady.value = true
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    albumsReady.value = true
                    events.trySend(Notice.AlbumFailed)
                }
            }
            favoriteImages()
            withSettings {
                settings.observeSettings().collect {
                    layoutState.value = if (it.galleryKeepAspectRatio == null &&
                        it.galleryColumns == 0 && !it.galleryGroupByMonth) null
                    else GalleryLayout(it.galleryColumns.coerceIn(0, 6), it.galleryGroupByMonth,
                        it.galleryKeepAspectRatio == true)
                }
            }
        }

        override fun layout(): StateFlow<GalleryLayout?> = layoutState

        private fun withSettings(block: suspend () -> Unit) {
            viewModelScope.launch {
                try {
                    block()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    events.trySend(Notice.SettingsFailed)
                }
            }
        }

        override fun setLayout(layout: GalleryLayout) {
            withSettings {
                settings.updateSettings {
                    it.copy(galleryColumns = layout.columns.coerceIn(0, 6),
                        galleryGroupByMonth = layout.byMonth, galleryKeepAspectRatio = layout.keepAspectRatio)
                }
            }
        }

        override fun selectedPhotoState(): List<ImageFavoriteUi> = selectedImageCommunication.fetch()

        override fun selectedState(): StateFlow<Boolean> = selectedModeCommunication.state()

        override suspend fun restoreDetail(bookmark: GalleryBookmark): Boolean {
            // The album store and the favorites store load independently on cold start.
            if (bookmark.collection != null) albumsReady.first { it }
            allImages.state().first { it !is ImageFavoriteUiState.Loading }
            if (hidden.value || detailCommunication.state().value !== ImageFavoriteUi.Initial) return false
            openCollection(bookmark.collection)
            search(bookmark.query)
            // The second store may republish the same section while its index is being built.
            do {
                val restoration = searchJob
                restoration?.join()
                if (hidden.value || requestedCollection != bookmark.collection ||
                    searchQuery.value != bookmark.query || detailCommunication.state().value !== ImageFavoriteUi.Initial
                ) return false
            } while (restoration !== searchJob)
            val photo = available[bookmark.id]?.takeIf(bookmark::matches) ?: return false
            return toDetail(photo, state().value)
        }

        override fun toDetail(image: ImageFavoriteUi.Base, source: ImageFavoriteUiState): Boolean {
            // A tap on the outgoing grid can arrive after the next album was published.
            if (searchJob?.isActive == true || state().value != source || available[image.id] != image) return false
            detailCommunication.map(image)
            return true
        }

        override fun favoriteImages() {
            if (reader?.isActive == true) return
            reader = viewModelScope.launch(Dispatchers.Default) {
                observeGalleryImages(repository, allImages)
            }
        }

        override fun selection(id: Int) {
            val original = selectedImageCommunication.fetch().mapTo(linkedSetOf()) { it.id }
            replaceSelection(if (id in original) original - id else original + id)
        }

        override fun selectGroup(ids: Set<Int>) {
            replaceSelection(toggleGalleryGroup(selectedImageCommunication.fetch().mapTo(linkedSetOf()) { it.id }, ids))
        }

        override fun replaceSelection(ids: Set<Int>, keepMode: Boolean) {
            val valid = ids.mapNotNull(available::get)
            selectedImageCommunication.replace(valid)
            selectedModeCommunication.map(keepMode || valid.isNotEmpty())
        }

        override fun finishSelectionGesture() {
            selectedModeCommunication.map(selectedImageCommunication.fetch().isNotEmpty())
        }

        override fun shareImages() = prepare(saving = false)
        override fun saveImages() = prepare(saving = true)

        private fun prepare(saving: Boolean) {
            val selection = selectedImageCommunication.fetch()
            if (selection.isEmpty()) return
            val batch = ImageBatch(selection.size, saving)
            if (!active.compareAndSet(null, batch)) return
            shareJob = viewModelScope.launch(batch, start = CoroutineStart.UNDISPATCHED) {
                try {
                    if (saving) {
                        withContext(galleryIoDispatcher) { repository.saveImages(selection) }
                        events.trySend(Notice.Saved)
                        if (selectedImageCommunication.fetch() == selection) clearSelection()
                    } else {
                        imageIntentAction.shareImages(selection.map { it.imageUrl })
                    }
                } catch (cancelled: CancellationException) {
                    if (saving && batch.progress.value.completed > 0) events.trySend(Notice.Cancelled)
                    throw cancelled
                } catch (_: ImageTooLarge) {
                    events.trySend(Notice.TooLarge)
                } catch (_: Exception) {
                    events.trySend(if (saving) Notice.SaveFailed else Notice.ShareFailed)
                } finally {
                    active.value = null
                }
            }
        }

        override fun cancelSharePreparation() {
            shareJob?.cancel()
        }

        override fun shareImageLink() {
            val url = selectedImageCommunication.fetch().singleOrNull()?.imageUrl ?: return
            viewModelScope.launch {
                try {
                    if (imageIntentAction.shareImageLink(url) == ImageIntentAction.LinkShareResult.Copied) {
                        copiedLinks.trySend(Unit)
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    events.trySend(Notice.ShareFailed)
                }
            }
        }

        override fun delete() {
            val selection = selectedImageCommunication.fetch()
            val expected = selection.mapNotNullTo(mutableSetOf()) { it.identity() }
            if (expected.isEmpty()) return
            viewModelScope.launch {
                val deleted = withContext(galleryIoDispatcher) { deletion.delete(expected) }
                if (deleted && selectedImageCommunication.fetch() == selection) clearSelection()
            }
        }

        override fun clearSelection() {
            selectedImageCommunication.clear()
            selectedModeCommunication.map(false)
        }

        override fun state() = galleryCommunication.state()
    }
}

/** Loading is distinct from an empty snapshot; read failures never masquerade as empty. */
internal suspend fun observeGalleryImages(repository: GalleryRepository, communication: GalleryCommunication) {
    if (communication.state().value is ImageFavoriteUiState.Error && communication.state().value.items.isEmpty()) {
        communication.map(ImageFavoriteUiState.Loading)
    }
    try {
        repository.observe().collect { communication.map(it) }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        communication.map(ImageFavoriteUiState.Error(communication.state().value.items))
    }
}


/** Project once for the grid, selection and viewer. A hidden photo cannot leak into a normal swipe. */
internal fun ImageFavoriteUiState.forSection(hidden: Boolean): ImageFavoriteUiState {
    val visible = if (hidden) items.filterIsInstance<ImageFavoriteUi.Protected>().map {
        ImageFavoriteUi.Base(it.id, it.imageUrl, it.width, it.height, it.created, true, it.savedAt, it.metadata)
    } else items.filterIsInstance<ImageFavoriteUi.Base>()
    return when (this) {
        is ImageFavoriteUiState.Error -> ImageFavoriteUiState.Error(visible)
        ImageFavoriteUiState.Loading -> this
        else -> if (visible.isEmpty()) ImageFavoriteUiState.Empty else ImageFavoriteUiState.Base(visible)
    }
}
