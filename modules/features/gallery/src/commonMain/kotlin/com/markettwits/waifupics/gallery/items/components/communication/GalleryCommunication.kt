package com.markettwits.waifupics.gallery.items.components.communication

import androidx.compose.runtime.mutableStateOf
import com.markettwits.waifupics.communication.StateCommunication
import com.markettwits.waifupics.gallery.items.model.ImageFavoriteUi
import com.markettwits.waifupics.gallery.items.model.ImageFavoriteUiState

interface GalleryCommunication : StateCommunication.Mutable<ImageFavoriteUiState> {
    class Base : StateCommunication.Abstract<ImageFavoriteUiState>(ImageFavoriteUiState.Loading),
        GalleryCommunication
}

interface DetailCommunication : StateCommunication.Mutable<ImageFavoriteUi> {
    class Base : StateCommunication.Abstract<ImageFavoriteUi>(ImageFavoriteUi.Initial),
        DetailCommunication
}

interface SelectedModeCommunication : StateCommunication.Mutable<Boolean> {
    class Base : StateCommunication.Abstract<Boolean>(false),
        SelectedModeCommunication
}

interface SelectedImageCommunication {
    fun fetch(): List<ImageFavoriteUi.Base>
    fun replace(images: List<ImageFavoriteUi.Base>)
    fun clear() = replace(emptyList())

    class Base : SelectedImageCommunication {
        private val items = mutableStateOf<List<ImageFavoriteUi.Base>>(emptyList())
        override fun fetch() = items.value
        override fun replace(images: List<ImageFavoriteUi.Base>) {
            items.value = images.toList()
        }
    }
}
