package com.markettwits.waifupics.gallery.items.model

import kotlin.math.abs

internal enum class RangeStart { Pending, Select, Scroll }

/** Only a clearly horizontal start can claim a new range without another long press. */
internal fun rangeStart(dx: Float, dy: Float, slop: Float, selecting: Boolean): RangeStart = when {
    dx * dx + dy * dy < slop * slop -> RangeStart.Pending
    selecting && abs(dx) > abs(dy) * 1.5f -> RangeStart.Select
    else -> RangeStart.Scroll
}

data class GalleryLayout(val columns: Int = 0, val byMonth: Boolean = false, val keepAspectRatio: Boolean = false)

/** Every update starts from the original selection; reversing restores items outside the range. */
internal class GallerySelectionRange(
    private val ids: List<Int>,
    private val original: Set<Int>,
    anchorId: Int,
    private val selecting: Boolean = anchorId !in original
) {
    private val anchor = ids.indexOf(anchorId)
    private val positions = ids.withIndex().associate { it.value to it.index }

    fun selectionAt(id: Int): Set<Int> {
        val end = positions[id] ?: return original
        if (anchor < 0) return original
        val range = ids.subList(minOf(anchor, end), maxOf(anchor, end) + 1).toSet()
        return if (selecting) original + range else original - range
    }
}

internal fun toggleGalleryGroup(original: Set<Int>, group: Set<Int>): Set<Int> =
    if (group.isNotEmpty() && original.containsAll(group)) original - group else original + group

internal fun invertGallerySelection(visible: List<Int>, selected: Set<Int>): Set<Int> =
    visible.filterNotTo(linkedSetOf(), selected::contains)

internal fun extendGallerySelection(visible: List<Int>, selected: Set<Int>, end: Int): Set<Int> {
    val anchor = selected.lastOrNull() ?: end
    val startIndex = visible.indexOf(anchor)
    val endIndex = visible.indexOf(end)
    if (endIndex < 0) return selected
    if (startIndex < 0) return setOf(end)
    val interval = visible.subList(minOf(startIndex, endIndex), maxOf(startIndex, endIndex) + 1)
    return selected + if (startIndex > endIndex) interval.asReversed() else interval
}
