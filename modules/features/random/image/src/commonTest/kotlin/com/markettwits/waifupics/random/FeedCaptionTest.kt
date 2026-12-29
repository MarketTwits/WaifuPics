package com.markettwits.waifupics.random

import androidx.compose.ui.unit.dp
import com.markettwits.waifupics.random.components.CaptionLayout
import com.markettwits.waifupics.random.components.captionLayout
import kotlin.test.Test
import kotlin.test.assertEquals

class FeedCaptionTest {
    @Test fun narrowWindowKeepsResolutionAndRatingTogether() {
        assertEquals(CaptionLayout(true, 0.dp, false),
            captionLayout(216.dp, 100.dp, 100.dp, 130.dp, 80.dp))
        assertEquals(CaptionLayout(false, 0.dp, false),
            captionLayout(110.dp, 100.dp, 100.dp, 130.dp, 80.dp))
    }

    @Test fun longArtistUsesOnlyRemainingSpace() {
        assertEquals(CaptionLayout(true, 128.dp, false),
            captionLayout(360.dp, 100.dp, 100.dp, 640.dp, 75.dp))
        assertEquals(CaptionLayout(true, 185.dp, true),
            captionLayout(620.dp, 100.dp, 100.dp, 640.dp, 75.dp))
    }

    @Test fun missingFieldsReserveNoSpace() {
        assertEquals(CaptionLayout(true, 0.dp, true),
            captionLayout(196.dp, 0.dp, 100.dp, 0.dp, 80.dp))
        assertEquals(CaptionLayout(false, 64.dp, false),
            captionLayout(64.dp, 0.dp, 0.dp, 64.dp, 0.dp))
    }
}
