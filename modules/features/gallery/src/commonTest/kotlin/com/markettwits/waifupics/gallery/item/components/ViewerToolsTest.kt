package com.markettwits.waifupics.gallery.item.components

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails

class ViewerToolsTest {
    @Test
    fun compareCyclesOverOnlyUnpinnedPhotosInBothDirections() {
        for (size in 2..12) for (pinned in 0 until size) for (step in listOf(-1, 1)) {
            var current = pinned
            val visited = mutableSetOf<Int>()
            repeat(size - 1) {
                current = comparisonIndex(size, pinned, current, step)
                visited += current
            }
            assertEquals((0 until size).toSet() - pinned, visited)
            assertEquals(visited.first(), comparisonIndex(size, pinned, current, step))
        }
        assertFails { comparisonIndex(1, 0, 0, 1) }
    }
}
