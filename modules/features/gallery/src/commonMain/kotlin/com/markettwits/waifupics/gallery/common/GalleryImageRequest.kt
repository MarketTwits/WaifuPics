package com.markettwits.waifupics.gallery.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.IntSize
import androidx.compose.runtime.collectAsState
import com.markettwits.image_action.api.OriginalRequests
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
    val viewport = if (decode == GalleryDecode.Screen) LocalWindowInfo.current.containerSize else IntSize.Zero
    val previewPixels = if (decode == GalleryDecode.Preview)
        OriginalRequests.prefetch.collectAsState().value.pixels else 0
    val static = LocalStaticImages.current
    return remember(context, static, image.id, image.imageUrl, image.width, image.height, decode, previewPixels, viewport) {
        val key = galleryImageCacheKey(image)
        val mode = if (previewPixels >= 1024 && prefetchAtOriginalSize(image.width, image.height))
            GalleryDecode.Original else decode
        // A shared key lets Coil reuse any sufficiently large decode. Its size check still
        // rejects a downsampled bitmap for Size.ORIGINAL. Especially important on Web,
        // where a second decode can also mean another round trip to the origin.
        ImageRequest.Builder(context).data(image.imageUrl).diskCacheKey(image.imageUrl)
            .memoryCacheKey(key)
            .placeholderMemoryCacheKey(key)
            .precision(Precision.INEXACT)
            .crossfade(when {
                static -> 0
                mode == GalleryDecode.Grid -> 110
                mode == GalleryDecode.Preview -> 0
                else -> 140
            })
            .apply {
                when (mode) {
                    GalleryDecode.Grid -> Unit
                    GalleryDecode.Screen -> if (viewport.width > 0 && viewport.height > 0) {
                        size(viewport.width, viewport.height).scale(Scale.FIT)
                    } else size(Size.ORIGINAL)
                    GalleryDecode.Preview -> size(previewPixels).scale(Scale.FIT)
                    GalleryDecode.Original -> size(Size.ORIGINAL)
                }
                if (mode != GalleryDecode.Grid) {
                    error { SingletonImageLoader.get(context).memoryCache?.get(MemoryCache.Key(key))?.image }
                }
            }.build()
    }
}

internal enum class GalleryDecode { Grid, Preview, Screen, Original }

internal fun galleryImageCacheKey(image: ImageFavoriteUi): String = "gallery-${image.id}-${image.imageUrl}"

// Decode small neighbours once; bound large
// and unknown ones to the preview size until the user settles on that page.
internal fun prefetchAtOriginalSize(width: Int, height: Int): Boolean =
    width in 1..1600 && height in 1..1600 && width.toLong() * height <= 1_500_000L

val LocalStaticImages = compositionLocalOf { false }

internal fun ImageFavoriteUi.placeholder(surface: Color): Color {
    val rgb = metadata?.colorPalette?.firstOrNull() ?: return surface
    if (rgb.size < 3 || rgb[0] !in 0..255 || rgb[1] !in 0..255 || rgb[2] !in 0..255) return surface
    return lerp(surface, Color(rgb[0], rgb[1], rgb[2]), .32f)
}
