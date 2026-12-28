package com.markettwits.waifupics.gallery.items.model

import kotlin.test.Test
import kotlin.test.assertEquals

class GallerySelectionRangeTest {
    private val photos = (1..12).toList()

    @Test fun resumingSelectionPreservesImagesChosenBeforeScrolling() {
        val previous = GallerySelectionRange(photos, emptySet(), 2).selectionAt(4)
        val resumed = GallerySelectionRange(photos, previous, 8)
        assertEquals(setOf(2, 3, 4, 8), resumed.selectionAt(8))
        assertEquals(setOf(2, 3, 4, 8, 9, 10), resumed.selectionAt(10))
        // Dragging backwards shrinks only this gesture's range.
        assertEquals(setOf(2, 3, 4, 8, 9), resumed.selectionAt(9))
        assertEquals(setOf(2, 3, 4), previous)
    }

    @Test fun resumingOnSelectedImageRemovesRangeWithoutLosingOtherSelections() {
        val previous = setOf(1, 2, 3, 4, 8, 10)
        val resumed = GallerySelectionRange(photos, previous, 3)
        assertEquals(setOf(1, 2, 4, 8, 10), resumed.selectionAt(3))
        assertEquals(setOf(1, 2, 8, 10), resumed.selectionAt(6))
        assertEquals(setOf(1, 2, 4, 8, 10), resumed.selectionAt(3))
    }

    @Test fun nextGestureUsesCommittedSelectionRatherThanAnEarlierBaseline() {
        val first = GallerySelectionRange(photos, setOf(1), 4).selectionAt(7)
        val second = GallerySelectionRange(photos, first, 6).selectionAt(5)
        val third = GallerySelectionRange(photos, second, 9).selectionAt(11)
        assertEquals(setOf(1, 4, 7), second)
        assertEquals(setOf(1, 4, 7, 9, 10, 11), third)
    }

    @Test fun resumingAfterGroupingOrGridChangesUsesCurrentVisualOrder() {
        val previous = setOf(2, 4)
        val reordered = listOf(12, 11, 10, 9, 8, 7, 6, 5, 4, 3, 2, 1)
        val resumed = GallerySelectionRange(reordered, previous, 9)
        assertEquals(setOf(2, 4, 9, 8, 7, 6), resumed.selectionAt(6))
    }

    @Test fun onlyDeliberateHorizontalMotionStartsARangeInSelectionMode() {
        assertEquals(RangeStart.Pending, rangeStart(4f, -3f, 10f, true))
        assertEquals(RangeStart.Scroll, rangeStart(15f, 1f, 10f, false))
        assertEquals(RangeStart.Scroll, rangeStart(4f, 20f, 10f, true))
        assertEquals(RangeStart.Scroll, rangeStart(15f, -13f, 10f, true))
        assertEquals(RangeStart.Select, rangeStart(14f, 3f, 10f, true))
        assertEquals(RangeStart.Select, rangeStart(-14f, -3f, 10f, true))
    }

    @Test fun selectAllAndReverseUseOnlyFilteredIds() {
        val visible = listOf(14, 2, 8, 23, 100)
        val range = GallerySelectionRange(visible, setOf(14), 2)
        assertEquals(visible.toSet(), range.selectionAt(100))
        val reversed = range.selectionAt(8)
        assertEquals(setOf(14, 2, 8), reversed)
        val all = toggleGalleryGroup(reversed, visible.toSet())
        assertEquals(visible.toSet(), all)
        assertEquals(emptySet(), toggleGalleryGroup(all, visible.toSet()))
    }

    @Test fun shiftSelectsInVisualOrderAndInvertNeverAddsFilteredItems() {
        val visible = listOf(14, 7, 11, 6, 2)
        assertEquals(listOf(6, 11, 7), extendGallerySelection(visible, setOf(6), 7).toList())
        assertEquals(setOf(7), extendGallerySelection(visible, emptySet(), 7))
        assertEquals(setOf(7), extendGallerySelection(visible, setOf(7), 99))
        assertEquals(listOf(14, 11, 2), invertGallerySelection(visible, setOf(6, 7, 99)).toList())
        assertEquals(emptySet(), invertGallerySelection(visible, visible.toSet()))
    }
}
