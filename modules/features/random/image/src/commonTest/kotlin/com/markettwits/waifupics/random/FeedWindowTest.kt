package com.markettwits.waifupics.random

import androidx.compose.ui.unit.dp
import com.markettwits.waifupics.random.components.feedInfoWidth
import com.markettwits.waifupics.random.components.image_state.suceess.captionTop
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FeedWindowTest {
    @Test fun captionFollowsThePhotoUntilItReachesTheReservedFooter() {
        assertEquals(612, captionTop(800, 400f, 12))
        assertEquals(800, captionTop(800, 790f, 12))
        assertEquals(800, captionTop(800, 1600f, 12))
    }

    @Test fun narrowAndShortWindowsKeepAllTheSpaceForThePhoto() {
        assertNull(feedInfoWidth(819.dp, 600.dp, 1f))
        assertNull(feedInfoWidth(1280.dp, 479.dp, 1f))
        assertNull(feedInfoWidth(860.dp, 720.dp, 1.3f))
    }

    @Test fun detailsPanelKeepsRoomForThePhotoAndActions() {
        assertEquals(300.dp, feedInfoWidth(820.dp, 480.dp, 1f))
        assertEquals(400.dp, feedInfoWidth(2000.dp, 900.dp, 1f))
        for (width in 820..2000 step 20) {
            for (scale in listOf(1f, 1.3f, 2f)) {
                val panel = feedInfoWidth(width.dp, 640.dp, scale) ?: continue
                assertTrue(width.dp - panel >= 520.dp)
                assertTrue(panel in 300.dp..400.dp)
            }
        }
    }
}
