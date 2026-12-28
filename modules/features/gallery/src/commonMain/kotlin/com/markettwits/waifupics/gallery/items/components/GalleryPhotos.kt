package com.markettwits.waifupics.gallery.items.components

import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.markettwits.waifupics.gallery.items.components.animations.GalleryImageTransition
import com.markettwits.waifupics.gallery.items.components.list_item.MediaComponent
import com.markettwits.waifupics.gallery.items.model.GalleryJustifiedRow
import com.markettwits.waifupics.gallery.items.model.GallerySection
import com.markettwits.waifupics.gallery.items.model.ImageFavoriteUi
import com.markettwits.waifupics.gallery.items.viewmodel.GalleryViewModel
import org.jetbrains.compose.resources.stringResource
import waifupics.modules.features.gallery.generated.resources.*

internal fun LazyGridScope.galleryPhotos(
    section: GallerySection,
    rows: List<GalleryJustifiedRow>?,
    photo: @Composable (ImageFavoriteUi.Base, Modifier) -> Unit
) {
    if (rows != null) {
        items(rows, key = { it.key }, contentType = { "proportional-row" }) { row ->
            GalleryJustifiedRowContent(row, photo)
        }
    } else {
        items(section.images, key = { "photo-${it.id}" }, contentType = { "image" }) { image ->
            photo(image, Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null))
        }
    }
}

@Composable
internal fun galleryImageDescription(image: ImageFavoriteUi): String {
    val saved = stringResource(Res.string.gallery_saved_image, image.created)
    val size = if (image.width > 0 && image.height > 0) {
        stringResource(Res.string.gallery_image_dimensions, image.width, image.height)
    } else null
    val artist = image.metadata?.artistName?.takeIf { it.isNotBlank() }
    return listOfNotNull(saved, artist, size).joinToString(", ")
}

@Composable
internal fun GalleryPhoto(viewModel: GalleryViewModel, image: ImageFavoriteUi.Base, selected: Boolean,
    isSelected: Boolean, pointer: GalleryPointer, previewOpen: Boolean, transition: GalleryImageTransition?,
    onClickGoDetail: (ImageFavoriteUi.Base) -> Unit, modifier: Modifier, preserveAspectRatio: Boolean = false) {
    val haptic = LocalHapticFeedback.current
    val description = galleryImageDescription(image)
    MediaComponent(media = image, pointer = pointer, previewOpen = previewOpen, selectionState = selected, selected = isSelected,
        imageTransition = transition, preserveAspectRatio = preserveAspectRatio,
        modifier = modifier.testTag("gallery-image-${image.id}").semantics { contentDescription = description },
        onItemLongClick = {
            viewModel.replaceSelection(viewModel.selectedPhotoState().mapTo(linkedSetOf(it.id)) { photo -> photo.id }, keepMode = true)
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }, onItemClick = {
            if (selected) viewModel.selection(it.id)
            else onClickGoDetail(image)
        })
}
