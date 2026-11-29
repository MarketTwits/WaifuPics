package com.markettwits.waifupics.gallery.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Size
import com.markettwits.waifupics.gallery.items.model.ImageFavoriteUi

/** Reuse the loaded grid image while the viewer decodes its full-resolution replacement. */
@Composable
internal fun rememberGalleryImageRequest(image: ImageFavoriteUi, originalSize: Boolean = false): ImageRequest {
    val context = LocalPlatformContext.current
    return remember(context, image.id, image.imageUrl, originalSize) {
        val key = galleryImageCacheKey(image)
        ImageRequest.Builder(context).data(image.imageUrl)
            .placeholderMemoryCacheKey(key)
            .crossfade(false)
            .apply {
                if (originalSize) memoryCacheKey("$key-original").size(Size.ORIGINAL)
                else memoryCacheKey(key)
            }
            .build()
    }
}

internal fun galleryImageCacheKey(image: ImageFavoriteUi): String = "gallery-${image.id}-${image.imageUrl}"
