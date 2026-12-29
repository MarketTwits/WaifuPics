package com.markettwits.waifupics.random.components.image_state.suceess

import com.markettwits.core_ui.components.guide.Tip
import com.markettwits.core_ui.components.guide.guideTarget
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.key.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.*
import coil3.compose.AsyncImagePainter
import coil3.compose.LocalPlatformContext
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import com.markettwits.core_ui.components.image.LocalArtworkUpscaling
import com.markettwits.core_ui.components.image.ZoomIndicator
import com.markettwits.core_ui.components.image.artworkWheel
import com.markettwits.core_ui.components.zoomable.ScrollGesturePropagation
import com.markettwits.core_ui.components.zoomable.ZoomState
import com.markettwits.core_ui.components.zoomable.zoomable
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import waifupics.modules.features.random.image.generated.resources.*

@Composable
internal fun BoxScope.FeedImage(
    preview: Painter,
    sampled: Boolean,
    url: String,
    zoom: ZoomState?,
    focusMode: Boolean,
    matte: Boolean,
    onToggleControls: () -> Unit,
    onFavorite: (Offset) -> Unit
) {
    val upscale = LocalArtworkUpscaling.current
    val zoomed by remember(zoom) { derivedStateOf { zoom != null && zoom.scale > 1f } }
    // Never switch out the gesture target or replace a usable preview with a loading state.
    val painter = if (zoomed && sampled) originalOrPreview(url, preview) else preview
    val scope = rememberCoroutineScope()
    val toggle = stringResource(if (focusMode) Res.string.show_controls else Res.string.hide_controls)
    val reset = stringResource(Res.string.reset_image_zoom)
    val enlarge = stringResource(Res.string.zoom_in)
    val description = stringResource(if (zoomed) Res.string.zoomed_image else Res.string.original_image_size)
    val gestures = if (zoom == null) Modifier else {
        LaunchedEffect(zoom, preview, upscale) { zoom.setContentSize(preview.intrinsicSize, upscale) }
        fun scaleTo(value: Float) {
            scope.launch { zoom.changeScaleAtCenter(value.coerceIn(1f, zoom.maxScale), tween(160)) }
        }
        Modifier.semantics {
            stateDescription = description
            onClick(toggle) { onToggleControls(); true }
            customActions = listOf(CustomAccessibilityAction(if (zoomed) reset else enlarge) {
                scaleTo(if (zoomed) 1f else 2f)
                true
            })
        }.onKeyEvent { key ->
            if (key.type != KeyEventType.KeyUp || key.isCtrlPressed || key.isAltPressed || key.isMetaPressed) false
            else {
                when (key.key) {
                    Key.Enter, Key.Spacebar -> onToggleControls()
                    Key.Plus, Key.Equals -> scaleTo(zoom.scale * 1.25f)
                    Key.Minus -> scaleTo(zoom.scale / 1.25f)
                    Key.Zero -> scaleTo(1f)
                    else -> return@onKeyEvent false
                }
                true
            }
        }.focusable().then(artworkWheel(zoom, focusMode && matte)).zoomable(
            zoomState = zoom,
            enableOneFingerZoom = false,
            panWhileHeld = true,
            scrollGesturePropagation = ScrollGesturePropagation.NotZoomed,
            onTap = { onToggleControls() },
            onDoubleTap = { onFavorite(it) }
        )
    }
    Box(Modifier.fillMaxSize().clipToBounds().then(gestures), contentAlignment = Alignment.Center) {
        Image(painter, null, contentScale = if (upscale) ContentScale.Fit else ContentScale.Inside,
            modifier = Modifier.fillMaxSize()
                .guideTarget(Tip.Browse, zoom != null, preview.intrinsicSize, upscale)
                .then(if (matte || focusMode || zoomed) Modifier
                else Modifier.softFitEdges(preview.intrinsicSize)))
    }
    if (zoomed && zoom != null) ZoomIndicator(zoom.scale)
}

@Composable
private fun originalOrPreview(url: String, preview: Painter): Painter {
    val context = LocalPlatformContext.current
    val request = remember(context, url) {
        ImageRequest.Builder(context).data(url).diskCacheKey(url).size(coil3.size.Size.ORIGINAL).build()
    }
    val original = rememberAsyncImagePainter(request)
    val state by original.state.collectAsState()
    return if (state is AsyncImagePainter.State.Success) original else preview
}
