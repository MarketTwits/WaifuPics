package com.markettwits.waifupics.gallery.item.viewmodel

import com.markettwits.image_action.api.ImageTooLarge
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.markettwits.waifupics.gallery.galleryIoDispatcher
import com.markettwits.waifupics.gallery.items.model.identity
import kotlinx.coroutines.withContext
import com.markettwits.image_action.api.ImageIntentAction
import com.markettwits.waifupics.gallery.common.GalleryRepository
import com.markettwits.waifupics.gallery.common.GalleryDeletion
import com.markettwits.waifupics.gallery.items.components.communication.DetailCommunication
import com.markettwits.waifupics.gallery.items.components.communication.GalleryCommunication
import com.markettwits.waifupics.gallery.items.model.ImageFavoriteUi
import com.markettwits.waifupics.gallery.items.model.ImageFavoriteUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

interface GalleryScreenViewModel {

    fun onClickDelete()

    fun onClickSetImageAs()

    data class Failure(val imageId: Int, val action: ImageAction, val tooLarge: Boolean = false)
    val actionFailures: Flow<Failure>

    val imageLinksCopied: Flow<Unit>

    val actionInProgress: StateFlow<ImageAction?>

    fun onClickSaveToGallery()

    fun onClickCopyImage()
    val imagesCopied: Flow<Unit>

    fun onClickShareImage()

    fun cancelImagePreparation()

    fun onClickShareLink()

    fun currentImage(): StateFlow<ImageFavoriteUi>

    fun setCurrentItem(image: ImageFavoriteUi.Base, source: ImageFavoriteUiState): Boolean

    fun state(): StateFlow<ImageFavoriteUiState>

    enum class ImageAction { Save, Share, ShareLink, UseAs, Copy }

    class Base(
        private val itemCommunication: DetailCommunication,
        private val listCommunication: GalleryCommunication,
        private val repository: GalleryRepository,
        private val deletion: GalleryDeletion,
        private val imageIntentAction: ImageIntentAction.Mutable,
    ) : ViewModel(), GalleryScreenViewModel {

        private val failures = Channel<Failure>(Channel.CONFLATED)
        override val actionFailures: Flow<Failure> = failures.receiveAsFlow()
        private val copiedLinks = Channel<Unit>(Channel.CONFLATED)
        override val imageLinksCopied = copiedLinks.receiveAsFlow()
        private val pendingAction = MutableStateFlow<ImageAction?>(null)
        override val actionInProgress = pendingAction.asStateFlow()
        private var actionJob: Job? = null

        override fun state(): StateFlow<ImageFavoriteUiState> = listCommunication.state()

        override fun currentImage(): StateFlow<ImageFavoriteUi> = itemCommunication.state()

        override fun onClickDelete() {
            val expected = currentImage().value.identity() ?: return
            viewModelScope.launch(galleryIoDispatcher) {
                deletion.delete(setOf(expected), viewerFocus = expected.id)
            }
        }

        override fun onClickSetImageAs() {
            val image = currentImage().value as? ImageFavoriteUi.Base ?: return
            runImageAction(ImageAction.UseAs) { imageIntentAction.launchUseAs(image.imageUrl) }
        }

        override fun onClickSaveToGallery() {
            val image = currentImage().value as? ImageFavoriteUi.Base ?: return
            runImageAction(ImageAction.Save) { repository.saveToGallery(image) }
        }

        private val copies = Channel<Unit>(Channel.CONFLATED)
        override val imagesCopied = copies.receiveAsFlow()

        override fun onClickCopyImage() {
            val image = currentImage().value as? ImageFavoriteUi.Base ?: return
            runImageAction(ImageAction.Copy) {
                imageIntentAction.copyImage(image.imageUrl)
                copies.trySend(Unit)
            }
        }

        override fun onClickShareImage() {
            val image = currentImage().value as? ImageFavoriteUi.Base ?: return
            runImageAction(ImageAction.Share) { imageIntentAction.shareImage(image.imageUrl) }
        }

        override fun onClickShareLink() {
            val image = currentImage().value as? ImageFavoriteUi.Base ?: return
            viewModelScope.launch {
                try {
                    if (imageIntentAction.shareImageLink(image.imageUrl) == ImageIntentAction.LinkShareResult.Copied) {
                        copiedLinks.trySend(Unit)
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    failures.trySend(Failure(image.id, ImageAction.ShareLink))
                }
            }
        }

        private fun runImageAction(kind: ImageAction, action: suspend () -> Unit) {
            val id = currentImage().value.id
            if (!pendingAction.compareAndSet(expect = null, update = kind)) return
            actionJob = viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
                try {
                    withContext(galleryIoDispatcher) { action() }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    failures.trySend(Failure(id, kind, failure is ImageTooLarge))
                } finally {
                    pendingAction.value = null
                }
            }
        }

        override fun cancelImagePreparation() {
            actionJob?.cancel()
        }

        override fun setCurrentItem(image: ImageFavoriteUi.Base, source: ImageFavoriteUiState): Boolean {
            // Never interpret a page index against a newer album snapshot.
            if (state().value != source) return false
            itemCommunication.map(image)
            return true
        }

    }
}
