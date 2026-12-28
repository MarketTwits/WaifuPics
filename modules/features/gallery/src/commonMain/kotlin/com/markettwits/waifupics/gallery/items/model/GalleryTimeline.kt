package com.markettwits.waifupics.gallery.items.model

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.math.roundToInt
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

internal data class GallerySection(val date: LocalDate?, val images: List<ImageFavoriteUi.Base>) {
    val key: String = date?.toString() ?: "undated"

    fun selectedCount(ids: Set<Int>): Int = if (ids.isEmpty()) 0 else images.count { it.id in ids }
}

internal fun gallerySections(images: List<ImageFavoriteUi>, zone: TimeZone, byMonth: Boolean = false): List<GallerySection> =
    images.asSequence().filterIsInstance<ImageFavoriteUi.Base>().groupBy { image ->
        image.savedDate(zone)?.let { if (byMonth) LocalDate(it.year, it.month.ordinal + 1, 1) else it }
    }
        .entries.sortedWith(compareByDescending { it.key })
        .map { (date, items) -> GallerySection(date, items) }

@OptIn(ExperimentalTime::class)
private fun ImageFavoriteUi.savedDate(zone: TimeZone): LocalDate? {
    savedAt?.let { return Instant.fromEpochMilliseconds(it).toLocalDateTime(zone).date }
    val parts = created.split('.')
    if (parts.size != 3) return null
    return runCatching { LocalDate(parts[2].toInt(), parts[1].toInt(), parts[0].toInt()) }.getOrNull()
}

// Keep a slice of the existing section instead of allocating a list of boxed IDs for every row.
internal class GalleryScrollRow(
    val firstItem: Int, val offset: Int, val section: GallerySection, val height: Int,
    private val gridStart: Int = -1, private val gridCount: Int = 0, val justified: GalleryJustifiedRow? = null
) {
    fun photoId(column: Int): Int? = when {
        justified != null -> justified.cells.getOrNull(column)?.image?.id
        column in 0 until gridCount -> section.images[gridStart + column].id
        else -> null
    }
}

internal data class GalleryAnchor(val id: Int, val viewportY: Int, val fraction: Float = 0f)
internal data class GalleryScrollTarget(val item: Int, val offset: Int)

/** Uses the same header, cell and spacing geometry as the grid, including incomplete day rows. */
internal class GalleryScrollGeometry(
    sections: List<GallerySection>,
    columns: Int,
    headerHeight: Int,
    photoHeight: Int,
    spacing: Int,
    private val topPadding: Int,
    bottomPadding: Int,
    viewportHeight: Int,
    justifiedRows: Map<String, List<GalleryJustifiedRow>>? = null
) {
    val rows: List<GalleryScrollRow>
    private val itemToRow: IntArray
    private val photoItems = mutableMapOf<Int, Int>()
    val maxOffset: Int
    init {
        require(columns > 0 && headerHeight > 0 && photoHeight > 0)
        val list = mutableListOf<GalleryScrollRow>()
        val mapping = IntArray(sections.sumOf { section ->
            1 + (justifiedRows?.getValue(section.key)?.size ?: section.images.size)
        })
        var offset = 0
        var item = 0
        sections.forEach { section ->
            list.add(GalleryScrollRow(item++, offset, section, headerHeight))
            mapping[item - 1] = list.lastIndex
            offset += headerHeight + spacing
            if (justifiedRows != null) {
                justifiedRows.getValue(section.key).forEach { row ->
                    list.add(GalleryScrollRow(item, offset, section, row.height, justified = row))
                    mapping[item] = list.lastIndex
                    row.cells.forEach { photoItems[it.image.id] = item }
                    item++
                    offset += row.height + spacing
                }
            } else {
                for (start in section.images.indices step columns) {
                    val count = minOf(columns, section.images.size - start)
                    repeat(count) { index ->
                        val id = section.images[start + index].id
                        mapping[item + index] = list.size
                        photoItems[id] = item + index
                    }
                    list.add(GalleryScrollRow(item, offset, section, photoHeight, start, count))
                    item += count
                    offset += photoHeight + spacing
                }
            }
        }
        rows = list
        itemToRow = mapping
        maxOffset = (topPadding + offset - (if (list.isEmpty()) 0 else spacing) + bottomPadding - viewportHeight)
            .coerceAtLeast(0)
    }

    fun itemForPhoto(id: Int): Int? = photoItems[id]

    fun target(anchor: GalleryAnchor): GalleryScrollTarget? {
        val item = itemForPhoto(anchor.id) ?: return null
        val row = rows[itemToRow[item]]
        return GalleryScrollTarget(row.firstItem, (row.height * anchor.fraction).roundToInt() - anchor.viewportY)
    }

    // Pinches can land in a gutter. Only taps require a precise hit.
    fun nearestPhoto(item: Int, x: Float): Int? {
        val row = rowForItem(item) ?: return null
        return row.justified?.cells?.minByOrNull { maxOf(0f, it.left - x, x - it.left - it.width) }?.image?.id
            ?: row.photoId(item - row.firstItem)
    }

    fun firstPhotoInItem(item: Int): Int? = rowForItem(item)?.photoId(0)

    fun photoAt(item: Int, x: Float, y: Float): Int? = rowForItem(item)?.justified?.photoAt(x, y)

    private fun rowForItem(item: Int): GalleryScrollRow? =
        if (rows.isEmpty()) null else rows[itemToRow[item.coerceIn(itemToRow.indices)]]

    fun sectionOfItem(item: Int): GallerySection? = rowForItem(item)?.section

    fun offsetOf(item: Int, itemOffset: Int): Int =
        if (rows.isEmpty()) 0 else (rows[itemToRow[item.coerceIn(itemToRow.indices)]].offset + itemOffset)
            .coerceIn(0, maxOffset)

    /** An overlay switches dates only when the next section's real header reaches the top. */
    fun pinnedSection(item: Int, itemOffset: Int): GallerySection? {
        val offset = offsetOf(item, itemOffset) - topPadding
        return if (rows.isEmpty() || offset < 0) null else rowAt(offset).section
    }

    fun target(fraction: Float): GalleryScrollTarget {
        if (rows.isEmpty()) return GalleryScrollTarget(0, 0)
        val offset = (fraction.coerceIn(0f, 1f) * maxOffset).toInt()
        val row = rowAt(offset)
        return GalleryScrollTarget(row.firstItem, offset - row.offset)
    }

    fun sectionAt(fraction: Float): GallerySection? =
        rows.takeIf { it.isNotEmpty() }?.let {
            if (fraction >= 1f) rows.last().section
            else rowAt((fraction.coerceIn(0f, 1f) * maxOffset).toInt()).section
        }

    private fun rowAt(offset: Int): GalleryScrollRow {
        var low = 0
        var high = rows.lastIndex
        while (low < high) {
            val mid = (low + high + 1) / 2
            if (rows[mid].offset <= offset) low = mid else high = mid - 1
        }
        return rows[low]
    }
}
