package com.markettwits.waifupics.gallery.items.components.list_item

import androidx.compose.animation.core.animateFloatAsState
import com.markettwits.core_ui.components.design.LocalDesktopShortcuts
import com.markettwits.waifupics.gallery.items.components.GalleryPointer
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.focus.onFocusChanged
import com.markettwits.core_ui.components.image.LocalArtworkUpscaling
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import org.jetbrains.compose.resources.stringResource
import waifupics.modules.features.gallery.generated.resources.*
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import com.markettwits.waifupics.gallery.items.model.ImageFavoriteUi
import com.markettwits.waifupics.gallery.items.components.animations.GalleryImageTransition

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MediaComponent(
    media: ImageFavoriteUi,
    modifier: Modifier = Modifier,
    selectionState: Boolean,
    previewOpen: Boolean,
    selected: Boolean,
    onItemClick: (ImageFavoriteUi) -> Unit,
    onItemLongClick: (ImageFavoriteUi) -> Unit,
    imageTransition: GalleryImageTransition? = null,
    preserveAspectRatio: Boolean = false,
    pointer: GalleryPointer? = null,
) {
    // Keep clickable's lazy interaction source on compact touch screens.
    val interactions = if (LocalArtworkUpscaling.current) null else remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val hovered = interactions?.collectIsHoveredAsState()?.value == true
    val desktop = LocalDesktopShortcuts.current
    if (desktop && pointer != null) {
        DisposableEffect(pointer, media.id, focused, hovered) {
            if (focused) pointer.focusedPhoto = media.id
            if (hovered) pointer.hoveredPhoto = media.id
            onDispose {
                if (pointer.focusedPhoto == media.id) pointer.focusedPhoto = null
                if (pointer.hoveredPhoto == media.id) pointer.hoveredPhoto = null
            }
        }
    }
    val select = stringResource(Res.string.gallery_select_photo)
    val clickLabel = when {
        !selectionState -> stringResource(Res.string.gallery_open_photo)
        selected -> stringResource(Res.string.gallery_deselect_photo)
        else -> select
    }
    val shape = RoundedCornerShape(if (desktop) 10.dp else 16.dp)
    val zoom = if (desktop) animateFloatAsState(if (hovered && !selectionState) 1.035f else 1f,
        MaterialTheme.motionScheme.fastSpatialSpec(), label = "Photo hover") else null
    MediaImage(
        image = media, hoverZoom = zoom, previewOpen = previewOpen,
        selectionState = selectionState,
        selected = selected,
        imageTransition = imageTransition,
        preserveAspectRatio = preserveAspectRatio,
        modifier = modifier
            .clip(shape).onFocusChanged { focused = it.isFocused }.pointerHoverIcon(PointerIcon.Hand)
            .then(if (focused || hovered) Modifier.border(if (focused) 3.dp else 2.dp,
                MaterialTheme.colorScheme.secondary, shape) else Modifier)
            .semantics {
                if (!selectionState) onLongClick(label = select) { onItemLongClick(media); true }
            }
            .combinedClickable(
                interactionSource = interactions,
                onClickLabel = clickLabel,
                onClick = {
                    onItemClick(media)
                },
                onLongClick = null,
            )
    )
}
