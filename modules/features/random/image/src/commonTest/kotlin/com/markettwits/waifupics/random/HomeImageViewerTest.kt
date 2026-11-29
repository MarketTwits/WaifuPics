package com.markettwits.waifupics.random

import androidx.compose.ui.geometry.Size
import com.markettwits.core_ui.components.image.fitArtworkSize
import com.markettwits.waifupics.random.components.image_state.full_screen.shouldDismissHomeImage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HomeImageViewerTest {
    @Test
    fun artworkFitCanCapAutomaticMagnificationAtOriginalPixels() {
        val artwork = Size(460f, 640f)
        assertEquals(artwork, fitArtworkSize(artwork, Size(1800f, 1000f), allowUpscaling = false))
        assertEquals(Size(230f, 320f), fitArtworkSize(artwork, Size(920f, 320f), allowUpscaling = false))
        assertEquals(Size(690f, 960f), fitArtworkSize(artwork, Size(1000f, 960f)))
    }

    @Test fun artworkBoundsKeepPortraitAndLandscapeComposition() {
        assertEquals(Size(300f, 600f), fitArtworkSize(Size(1000f, 2000f), Size(400f, 600f)))
        assertEquals(Size(400f, 200f), fitArtworkSize(Size(2000f, 1000f), Size(400f, 600f)))
        assertEquals(Size(400f, 600f), fitArtworkSize(Size(800f, 1200f), Size(400f, 600f)))
    }

    @Test fun previewAndOriginalResolutionShareExactlyTheSameBounds() {
        val viewport = Size(1080f, 1920f)
        assertEquals(fitArtworkSize(Size(400f, 600f), viewport), fitArtworkSize(Size(1600f, 2400f), viewport))
    }

    @Test fun unavailableSizesNeverProduceInvalidLayoutDimensions() {
        assertEquals(Size(400f, 600f), fitArtworkSize(Size.Unspecified, Size(400f, 600f)))
        assertEquals(Size(400f, 600f), fitArtworkSize(Size.Zero, Size(400f, 600f)))
        assertEquals(Size.Zero, fitArtworkSize(Size(400f, 600f), Size.Zero))
    }

    @Test fun aShortDragOrReversingFlingReturnsToViewer() {
        assertFalse(dismiss(31f, 2000f))
        assertFalse(dismiss(90f, 1100f))
        assertFalse(dismiss(90f, -2000f))
        assertFalse(dismiss(-90f, 2000f))
    }

    @Test fun deliberateDragAndSameDirectionFlingDismissInEitherDirection() {
        assertTrue(dismiss(120f, 0f))
        assertTrue(dismiss(-120f, 0f))
        assertTrue(dismiss(40f, 1300f))
        assertTrue(dismiss(-40f, -1300f))
    }

    private fun dismiss(offset: Float, velocity: Float) = shouldDismissHomeImage(offset, velocity, 120f, 32f, 1200f)
}
