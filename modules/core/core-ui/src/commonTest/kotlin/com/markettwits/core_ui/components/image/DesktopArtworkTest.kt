package com.markettwits.core_ui.components.image

import androidx.compose.ui.geometry.Size
import kotlin.test.Test
import kotlin.test.assertEquals

class DesktopArtworkTest {
    private val source = Size(800f, 450f)
    private val viewport = Size(1800f, 1050f)

    @Test fun autoLimitsPhysicalPixelsOnRetina() {
        assertEquals(source, artworkFrame(source, viewport, 1f, ArtworkScale.Auto))
        assertEquals(Size(1000f, 562.5f), artworkFrame(source, viewport, 2f, ArtworkScale.Auto))
        assertEquals(Size(1000f, 562.5f), artworkFrame(source, viewport, 3f, ArtworkScale.Auto))
    }

    @Test fun actualUsesOriginalAndFitFillsWithoutCropping() {
        assertEquals(source, artworkFrame(source, viewport, 2f, ArtworkScale.Actual))
        assertEquals(Size(1800f, 1012.5f), artworkFrame(source, viewport, 2f, ArtworkScale.Fit))
        assertEquals(Size(525f, 1050f), artworkFrame(Size(1200f, 2400f), viewport, 2f, ArtworkScale.Fit))
    }

    @Test fun baseFrameAlwaysFitsBeforeApplyingZoom() {
        for (mode in ArtworkScale.entries) {
            assertEquals(Size(400f, 225f), artworkFrame(source, Size(400f, 400f), 2f, mode))
            assertEquals(Size.Zero, artworkFrame(Size.Zero, viewport, 2f, mode))
            assertEquals(Size.Zero, artworkFrame(source, Size.Zero, 2f, mode))
        }
    }
}
