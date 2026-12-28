package com.markettwits.waifupics.gallery.items.model

import kotlin.time.Clock

enum class GalleryOrientation { Portrait, Landscape, Square }
enum class GalleryColor { Red, Orange, Yellow, Green, Cyan, Blue, Purple, Pink, Neutral }

data class GalleryQuery(
    val text: String = "",
    val orientation: GalleryOrientation? = null,
    val minLongEdge: Int = 0,
    val color: GalleryColor? = null,
    val recentDays: Int? = null,
) {
    val filterCount = (if (orientation != null) 1 else 0) + (if (minLongEdge > 0) 1 else 0) +
        (if (color != null) 1 else 0) + (if (recentDays != null) 1 else 0)
    val hasFilters get() = filterCount > 0
    fun withoutFilters() = GalleryQuery(text = text)
    val isEmpty get() = text.isBlank() && !hasFilters
}

/** Built only for the currently accessible section. Keep timeline order for both grid and pager. */
internal class GallerySearch(private val section: ImageFavoriteUiState) {
    private val photos by lazy { section.items.filterIsInstance<ImageFavoriteUi.Base>() }
    private val fields by lazy {
        photos.map { image ->
            val info = image.metadata
            buildString {
                append(image.created).append(' ').append(image.id).append(' ')
                append(image.width).append('x').append(image.height).append(' ')
                append(info?.artistName.orEmpty()).append(' ').append(info?.sourceUrl.orEmpty())
                info?.tags?.forEach { append(' ').append(it) }
            }.lowercase()
        }
    }

    fun results(query: GalleryQuery?, now: Long = Clock.System.now().toEpochMilliseconds()): ImageFavoriteUiState {
        if (query == null || query.isEmpty || photos.isEmpty()) return section
        val words = query.text.lowercase().replace('×', 'x').split(whitespace).filter(String::isNotEmpty)
        val range = query.recentDays?.let { (now - it * 86_400_000L)..now }
        val matches = photos.filterIndexed { index, image ->
            (range == null || image.savedAt?.let(range::contains) == true) &&
                (query.orientation == null || image.orientation() == query.orientation) &&
                (query.minLongEdge == 0 || (image.width > 0 && image.height > 0 &&
                    maxOf(image.width, image.height) >= query.minLongEdge)) &&
                (query.color == null || image.metadata?.colorPalette?.any { paletteColor(it) == query.color } == true) &&
                words.all { it in fields[index] }
        }
        return when {
            section is ImageFavoriteUiState.Error -> ImageFavoriteUiState.Error(matches)
            matches.isEmpty() -> ImageFavoriteUiState.Empty
            else -> ImageFavoriteUiState.Base(matches)
        }
    }

    private companion object {
        val whitespace = Regex("\\s+")
    }
}

private fun ImageFavoriteUi.orientation(): GalleryOrientation? = when {
    width <= 0 || height <= 0 -> null
    width == height -> GalleryOrientation.Square
    width > height -> GalleryOrientation.Landscape
    else -> GalleryOrientation.Portrait
}

// Match hue independently of brightness. Near-grays and very dark colors have no reliable hue.
internal fun paletteColor(rgb: List<Int>): GalleryColor? {
    if (rgb.size < 3) return null
    val (r, g, b) = rgb
    val high = maxOf(r, g, b)
    val delta = high - minOf(r, g, b)
    if (high < 28 || delta < 12 || delta * 5 < high) return GalleryColor.Neutral
    val hue = (360 + when (high) {
        r -> 60 * (g - b) / delta
        g -> 120 + 60 * (b - r) / delta
        else -> 240 + 60 * (r - g) / delta
    }) % 360
    return when (hue) {
        in 15..41 -> GalleryColor.Orange
        in 42..74 -> GalleryColor.Yellow
        in 75..164 -> GalleryColor.Green
        in 165..199 -> GalleryColor.Cyan
        in 200..254 -> GalleryColor.Blue
        in 255..294 -> GalleryColor.Purple
        in 295..344 -> GalleryColor.Pink
        else -> GalleryColor.Red
    }
}
