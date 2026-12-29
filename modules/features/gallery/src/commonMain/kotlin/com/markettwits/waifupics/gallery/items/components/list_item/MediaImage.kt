package com.markettwits.waifupics.gallery.items.components.list_item

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import org.jetbrains.compose.resources.stringResource
import waifupics.modules.features.gallery.generated.resources.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import coil3.SingletonImageLoader
import coil3.compose.LocalPlatformContext
import coil3.memory.MemoryCache
import com.markettwits.waifupics.gallery.common.galleryImageCacheKey
import androidx.compose.runtime.State
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.ScaleFactor
import com.markettwits.core_ui.components.image.LocalArtworkUpscaling
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.markettwits.waifupics.gallery.common.rememberGalleryImageRequest
import com.markettwits.waifupics.gallery.common.placeholder
import com.markettwits.waifupics.gallery.items.components.picker.CheckBox
import com.markettwits.waifupics.gallery.items.model.ImageFavoriteUi
import com.markettwits.waifupics.gallery.items.components.animations.GalleryImageTransition

@Composable
internal fun MediaImage(image: ImageFavoriteUi, selectionState: Boolean,
    selected: Boolean, previewOpen: Boolean, modifier: Modifier = Modifier,
    imageTransition: GalleryImageTransition? = null, preserveAspectRatio: Boolean = false,
    hoverZoom: State<Float>? = null) {
    val allowUpscaling = LocalArtworkUpscaling.current
    val inset = if (selectionState) animateDpAsState(if (selected) 6.dp else 0.dp,
        MaterialTheme.motionScheme.fastSpatialSpec(), label = "Selection inset").value.coerceAtLeast(0.dp) else 0.dp
    val shape = RoundedCornerShape(16.dp + inset * (4f / 3f))
    Box((if (preserveAspectRatio) modifier else modifier.aspectRatio(0.8f)).semantics { this.selected = selected }) {
        val imageModifier = Modifier.fillMaxSize().padding(inset)
        var failed by remember(image.id, image.imageUrl) { mutableStateOf(false) }
        var attempt by remember(image.id, image.imageUrl) { mutableIntStateOf(0) }
        if (failed) {
            // Selection review and quick look leave the grid composed. Rebind a failed
            // tile when the preview has since loaded it, without retrying unrelated URLs.
            val context = LocalPlatformContext.current
            LaunchedEffect(previewOpen, image.id, image.imageUrl) {
                if (!previewOpen && SingletonImageLoader.get(context).memoryCache
                        ?.get(MemoryCache.Key(galleryImageCacheKey(image))) != null) {
                    attempt++
                }
            }
        }
        key(attempt) {
            AsyncImage(
                onError = { failed = true }, onSuccess = { failed = false },
                model = rememberGalleryImageRequest(image), contentDescription = null,
                // The outer clickable already clips the tile. Only inset photos need another outline.
                clipToBounds = false,
                modifier = (imageTransition?.image(imageModifier, image.id) ?: imageModifier)
                    .then(if (hoverZoom == null) Modifier else Modifier.graphicsLayer {
                        scaleX = hoverZoom.value
                        scaleY = hoverZoom.value
                    })
                    .then(if (inset > 0.dp) Modifier.clip(shape) else Modifier)
                    .background(image.placeholder(MaterialTheme.colorScheme.surfaceContainer))
                    .then(if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape) else Modifier),
                contentScale = when {
                    preserveAspectRatio -> if (allowUpscaling) ContentScale.Fit else ContentScale.Inside
                    allowUpscaling -> ContentScale.Crop
                    else -> CropWithoutUpscaling
                }
            )
        }
        if (failed) {
            Icon(Icons.Outlined.BrokenImage, stringResource(Res.string.gallery_thumbnail_failed),
                modifier = Modifier.align(Alignment.Center).size(28.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        AnimatedVisibility(visible = selectionState) {
            Box(Modifier.padding(8.dp)) { CheckBox(isChecked = selected) }
        }
    }
}


private object CropWithoutUpscaling : ContentScale {
    override fun computeScaleFactor(srcSize: Size, dstSize: Size): ScaleFactor {
        val scale = ContentScale.Crop.computeScaleFactor(srcSize, dstSize).scaleX.coerceAtMost(1f)
        return ScaleFactor(scale, scale)
    }
}
