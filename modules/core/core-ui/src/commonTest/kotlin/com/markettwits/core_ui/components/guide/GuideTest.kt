package com.markettwits.core_ui.components.guide

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import kotlin.test.*

class GuideTest {
    @Test fun screensResumeIndependentlyAndPracticedStepsAreNotRepeated() {
        val writes = mutableListOf<Int>()
        val guide = GuideState { writes.add(it) }
        assertNull(guide.next(GuidePage.Home))
        guide.restore(0)
        assertNull(guide.next(null))
        guide.learned(Tip.Save)
        guide.learned(Tip.Save)
        assertEquals(Tip.Browse, guide.next(GuidePage.Home))
        guide.learned(Tip.Browse)
        assertEquals(listOf(2, 3), writes)
        val restored = GuideState {}
        restored.restore(writes.last())
        assertEquals(Tip.Inspect, restored.next(GuidePage.Home))
        assertEquals(Tip.Select, restored.next(GuidePage.Favorites))
        assertEquals(Tip.Zoom, restored.next(GuidePage.Viewer))
        restored.learned(Tip.Inspect)
        assertNull(restored.next(GuidePage.Home))
        assertEquals(Tip.Zoom, restored.next(GuidePage.Viewer))
    }

    @Test fun progressCountsPracticedActionsAndAlwaysEndsOnTheLastDot() {
        for (page in GuidePage.entries) {
            val tips = Tip.entries.filter { it.page == page }
            assertEquals(3, tips.size)
            for (mask in 0..511) {
                val guide = GuideState {}
                guide.restore(mask)
                val remaining = tips.filter { it.bit and mask == 0 }
                remaining.forEachIndexed { index, tip ->
                    assertEquals(tip, guide.next(page))
                    assertEquals(4 - remaining.size + index, guide.step(tip))
                    guide.learned(tip)
                }
                assertNull(guide.next(page))
            }
        }
    }

    @Test fun skipCannotBeUndoneByDelayedActionsOrRestore() {
        val writes = mutableListOf<Int>()
        val guide = GuideState { writes.add(it) }
        guide.restore(1)
        guide.skip()
        guide.learned(Tip.Inspect)
        guide.restore(1)
        guide.skip()
        assertEquals(listOf(-1), writes)
        assertNull(guide.next(GuidePage.Home))
        guide.replay()
        assertEquals(Tip.Browse, guide.next(GuidePage.Home))
    }

    @Test fun photoCutoutStaysWithinPanoramasPortraitsAndSmallOriginals() {
        val viewport = Rect(56f, 20f, 440f, 810f)
        for (pixels in listOf(Size(1600f, 900f), Size(1200f, 160f), Size(480f, 1600f), Size(68f, 54f))) {
            for (upscale in listOf(true, false)) {
                val image = fittedBounds(viewport, pixels, upscale)
                assertEquals(viewport.center, image.center)
                if (!upscale) {
                    assertTrue(image.width <= pixels.width)
                    assertTrue(image.height <= pixels.height)
                }
                for (tip in listOf(Tip.Browse, Tip.Inspect, Tip.Zoom, Tip.Close)) {
                    val spot = spotlight(tip, image, 1f, 1.65f, viewport.size)
                    assertTrue(spot.width > 0 && spot.height > 0)
                    assertTrue(spot.left >= image.left && spot.right <= image.right)
                    assertTrue(spot.top >= image.top && spot.bottom <= image.bottom)
                }
            }
        }
    }

    @Test fun onlyHighlightedControlReceivesTapsEvenDuringResize() {
        val button = Rect(36f, 60f, 144f, 108f)
        assertEquals(button, spotlight(Tip.Save, button, 1f))
        val ring = spotlight(Tip.Albums, button, 1f)
        assertTrue(ring.right > button.right)
        assertEquals(IntRect(36, 60, 144, 108), touchWindow(ring, button, 640, 480))
        assertEquals(IntRect(36, 60, 120, 80), touchWindow(ring, button, 120, 80))
        assertTrue(touchWindow(ring, button, 24, 24).isEmpty)
        assertTrue(touchWindow(ring, button, 0, 0).isEmpty)
    }

    @Test fun skipIsGlobalAndReplayWinsOverDelayedRestore() {
        val guide = GuideState {}
        guide.replay()
        guide.restore(-1)
        assertEquals(Tip.Browse, guide.next(GuidePage.Home))
        guide.skip()
        GuidePage.entries.forEach { assertNull(guide.next(it)) }
        guide.replay()
        assertEquals(Tip.Select, guide.next(GuidePage.Favorites))
        assertEquals(Tip.Zoom, guide.next(GuidePage.Viewer))
        Tip.entries.forEach { guide.learned(it) }
        GuidePage.entries.forEach { assertNull(guide.next(it)) }
        assertEquals(9, Tip.entries.map { it.bit }.distinct().size)
    }

    @Test fun largeTypeLeavesRoomForTheExplanationAndControls() {
        val safe = IntRect(14, 38, 306, 552)
        val target = spotlight(Tip.Browse, Rect(0f, 0f, 320f, 614f), 1f, 1.65f)
        assertTrue(target.top >= 72f)
        assertTrue(guideSpace(target, safe, 18, 1f).height >= 320)
    }

    @Test fun cutoutFollowsActualViewportAndCardStaysInsideInsets() {
        for ((w, h) in listOf(320 to 640, 384 to 790, 600 to 360, 640 to 360, 820 to 362, 1024 to 768, 1600 to 900)) {
            val safe = IntRect(16, 44, w - 16, h - 30)
            val image = Rect(0f, 0f, w.toFloat(), h.toFloat())
            val center = spotlight(Tip.Browse, image, 1f)
            assertEquals(w / 2f, center.center.x)
            for (target in listOf(center, Rect(8f, 50f, 84f, 110f),
                Rect(w - 76f, h - 124f, w - 8f, h - 70f))) {
                val space = guideSpace(target, safe, 16, 1f)
                val card = IntSize(space.width, minOf(space.height, 220))
                val pos = placeGuide(target, safe, card, 16)
                val frame = IntRect(pos, card)
                assertTrue(frame.left >= safe.left && frame.top >= safe.top)
                assertTrue(frame.right <= safe.right && frame.bottom <= safe.bottom)
                assertFalse(Rect(frame.left.toFloat(), frame.top.toFloat(), frame.right.toFloat(),
                    frame.bottom.toFloat()).overlaps(target), "card covers target in $w x $h")
            }
        }
    }
}
