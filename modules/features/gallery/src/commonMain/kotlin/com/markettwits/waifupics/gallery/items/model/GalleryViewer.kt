package com.markettwits.waifupics.gallery.items.model

import com.markettwits.cache.image.ImageFavoriteCache

// A missing tap target must not open another photo. Only a viewer that already showed
// a photo may move to its neighbour after a removal. IDs can be reused after deletion.
internal fun List<ImageFavoriteUi.Base>.viewerIndex(
    target: ImageFavoriteUi.Base?,
    previousIndex: Int? = null,
    restored: ImageFavoriteCache? = null
): Int? {
    if (isEmpty() || target == null) return null
    // Restore skips conflicts with newer favorites. Never focus that replacement on Undo.
    if (restored != null) indexOfFirst { restored.matches(it) }.takeIf { it >= 0 }?.let { return it }
    val index = indexOfFirst { it.id == target.id }
    if (index < 0) return previousIndex?.coerceIn(indices)
    val match = this[index]
    return index.takeIf {
        match.savedAt == target.savedAt && match.imageUrl == target.imageUrl && match.protected == target.protected
    }
}

internal fun ImageFavoriteCache.matches(image: ImageFavoriteUi.Base): Boolean =
    id == image.id && netUrl == image.imageUrl && created == image.savedAt && protected == image.protected
