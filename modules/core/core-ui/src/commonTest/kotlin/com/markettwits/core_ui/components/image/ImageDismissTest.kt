package com.markettwits.core_ui.components.image

import kotlin.test.*

class ImageDismissTest {
    @Test fun albumBackdropTracksTheFingerInBothDirectionsAndReturnsToOpaque() {
        assertEquals(1f, viewerBackdropAlpha(0f, 120f))
        for (direction in listOf(-1f, 1f)) {
            val partial = viewerBackdropAlpha(direction * 60f, 120f)
            val threshold = viewerBackdropAlpha(direction * 120f, 120f)
            assertTrue(threshold > 0f && threshold < partial && partial < 1f)
            assertEquals(0f, viewerBackdropAlpha(direction * 500f, 120f))
        }
    }
}
