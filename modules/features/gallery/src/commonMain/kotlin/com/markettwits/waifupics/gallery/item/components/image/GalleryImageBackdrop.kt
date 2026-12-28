package com.markettwits.waifupics.gallery.item.components.image

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp

/** Draw the pager painter twice. No second request, decoder or independent network prefetch. */
@Composable
internal fun GalleryImageBackdrop(uiEnabled: Boolean, painter: Painter) {
    val opacity by animateFloatAsState(if (uiEnabled) 0.45f else 0.2f, label = "Viewer backdrop opacity")
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds(), contentAlignment = Alignment.Center) {
        // One sixteenth of the old blur buffer; 12 dp becomes 48 dp after enlargement.
        Image(painter, null, contentScale = ContentScale.Crop,
            modifier = Modifier.size(maxWidth * 0.25f, maxHeight * 0.25f).graphicsLayer {
                scaleX = 4f
                scaleY = 4f
                alpha = opacity
            }.blur(12.dp, edgeTreatment = BlurredEdgeTreatment.Unbounded))
    }
}
