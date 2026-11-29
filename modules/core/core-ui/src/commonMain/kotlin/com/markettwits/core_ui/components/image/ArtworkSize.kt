package com.markettwits.core_ui.components.image

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Size

/** Controls automatic fit. Explicit zoom is still available in the viewer. */
val LocalArtworkUpscaling = staticCompositionLocalOf { true }

fun fitArtworkSize(image: Size, viewport: Size, allowUpscaling: Boolean = true): Size {
    if (!viewport.hasPixels()) return Size.Zero
    if (!image.hasPixels()) return viewport
    val fit = minOf(viewport.width / image.width, viewport.height / image.height)
    return image * if (allowUpscaling) fit else fit.coerceAtMost(1f)
}

internal fun Size.hasPixels(): Boolean =
    width.isFinite() && height.isFinite() && width > 0 && height > 0
