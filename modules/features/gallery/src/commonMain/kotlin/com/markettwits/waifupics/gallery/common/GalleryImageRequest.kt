package com.markettwits.waifupics.gallery.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import coil3.compose.LocalPlatformContext
import coil3.SingletonImageLoader
import coil3.memory.MemoryCache
import coil3.request.ImageRequest
import coil3.size.Scale
import coil3.size.Precision
import coil3.request.crossfade
import coil3.size.Size
import com.markettwits.waifupics.gallery.items.model.ImageFavoriteUi

/** Reuse the loaded grid image while the viewer decodes its full-resolution replacement. */
@Composable
internal fun rememberGalleryImageRequest(
    image: ImageFavoriteUi, decode: GalleryDecode = GalleryDecode.Grid
): ImageRequest {
    val context = LocalPlatformContext.current
    return remember(context, image.id, image.imageUrl, image.width, image.height, decode) {
        val key = galleryImageCacheKey(image)
        val mode = if (decode == GalleryDecode.Preview && prefetchAtOriginalSize(image.width, image.height))
            GalleryDecode.Original else decode
        // A shared key lets Coil reuse any sufficiently large decode. Its size check still
        // rejects a downsampled bitmap for Size.ORIGINAL. Especially important on Web,
        // where a second decode can also mean another round trip to the origin.
        ImageRequest.Builder(context).data(image.imageUrl).diskCacheKey(image.imageUrl)
            .memoryCacheKey(key)
            .placeholderMemoryCacheKey(key)
            .precision(Precision.INEXACT)
            .crossfade(if (mode == GalleryDecode.Original) 140 else 0)
            .apply {
                when (mode) {
                    GalleryDecode.Grid -> Unit
                    GalleryDecode.Preview -> size(1024).scale(Scale.FIT)
                    GalleryDecode.Original -> size(Size.ORIGINAL)
                }
                if (mode != GalleryDecode.Grid) {
                    error { SingletonImageLoader.get(context).memoryCache?.get(MemoryCache.Key(key))?.image }
                }
            }.build()
    }
}

internal enum class GalleryDecode { Grid, Preview, Original }

internal fun galleryImageCacheKey(image: ImageFavoriteUi): String = "gallery-${image.id}-${image.imageUrl}"

// HorizontalPager keeps one neighbour per side. Decode small neighbours once; bound large
// and unknown ones to the preview size until the user settles on that page.
internal fun prefetchAtOriginalSize(width: Int, height: Int): Boolean =
    width in 1..1600 && height in 1..1600 && width.toLong() * height <= 1_500_000L
