package com.markettwits.waifupics.gallery.item.components.image

import com.markettwits.core_ui.components.guide.*
import com.markettwits.core_ui.components.image.DesktopArtwork
import com.markettwits.core_ui.components.image.DesktopArtworkState
import com.markettwits.core_ui.components.image.artworkWheel
import com.markettwits.core_ui.components.design.WaifuTextButton
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.shape.RoundedCornerShape
import com.markettwits.core_ui.components.image.ImageDismissState
import androidx.compose.ui.platform.LocalDensity
import com.markettwits.core_ui.components.image.LocalArtworkUpscaling
import com.markettwits.core_ui.components.image.fitArtworkSize
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.rememberAsyncImagePainter
import coil3.compose.AsyncImagePainter
import com.markettwits.waifupics.gallery.common.GalleryDecode
import com.markettwits.waifupics.gallery.common.rememberGalleryImageRequest
import com.markettwits.theme.components.WaifuSpacing
import kotlinx.coroutines.delay
import com.markettwits.core_ui.components.zoomable.ZoomState
import com.markettwits.core_ui.components.zoomable.zoomable
import com.markettwits.waifupics.gallery.items.components.animations.GalleryImageTransition
import com.markettwits.waifupics.gallery.items.components.galleryImageDescription
import com.markettwits.waifupics.gallery.items.model.ImageFavoriteUi
import org.jetbrains.compose.resources.stringResource
import waifupics.modules.features.gallery.generated.resources.*

@Composable
internal fun ZoomablePagerImage(image: ImageFavoriteUi, zoomState: ZoomState,
    uiEnabled: Boolean, active: Boolean, original: Boolean, resetZoom: Boolean, dismissing: Boolean,
    gesture: Modifier = Modifier, albumSwipe: ImageDismissState? = null,
    imageTransition: GalleryImageTransition?, desktopArtwork: DesktopArtworkState? = null,
    retryGeneration: Int = 0, onRetry: (() -> Unit)? = null,
    onItemClick: () -> Unit) {
    val allowUpscaling = LocalArtworkUpscaling.current
    val density = LocalDensity.current
    var contentSize by remember(image.id, image.imageUrl) { mutableStateOf(Size(image.width.toFloat(), image.height.toFloat())) }
    // Keep source geometry while replacing a viewport decode with the original on first zoom.
    // Pin it until the page is left so returning to fit does not trigger a third decode.
    val sampled = desktopArtwork == null && image.width > 0 && image.height > 0 &&
        image.width.toLong() * image.height > 1_500_000L
    var full by remember(image.id, image.imageUrl, original) { mutableStateOf(false) }
    var ready by remember(image.id, image.imageUrl, original) { mutableStateOf(false) }
    if (sampled && original && !full) {
        LaunchedEffect(zoomState.scale > 1.01f) { if (zoomState.scale > 1.01f) full = true }
    }
    val decode = when {
        !original -> GalleryDecode.Preview
        sampled && !full -> GalleryDecode.Screen
        else -> GalleryDecode.Original
    }
    val painter = rememberAsyncImagePainter(model = rememberGalleryImageRequest(image, decode), contentScale = ContentScale.Fit,
        onSuccess = {
            val size = Size(it.result.image.width.toFloat(), it.result.image.height.toFloat())
            ready = true
            if (((original && !it.result.isSampled) || contentSize.isEmpty()) && size.width > 0 && size.height > 0) {
                contentSize = size
            }
        })
    val loadState by painter.state.collectAsState()
    LaunchedEffect(retryGeneration) {
        if (retryGeneration > 0 && painter.state.value is AsyncImagePainter.State.Error) painter.restart()
    }
    if (desktopArtwork == null) LaunchedEffect(contentSize, allowUpscaling) { zoomState.setContentSize(contentSize, allowUpscaling) }
    var loading by remember(image.id) { mutableStateOf(false) }
    LaunchedEffect(loadState) {
        loading = false
        if (loadState is AsyncImagePainter.State.Loading) { delay(220); loading = true }
    }
    if (desktopArtwork == null) LaunchedEffect(resetZoom) { if (resetZoom) zoomState.reset() }
    val guideReady = active && original && loadState is AsyncImagePainter.State.Success
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (desktopArtwork == null && allowUpscaling) Box(Modifier.fillMaxSize().graphicsLayer { alpha = albumSwipe?.backdropAlpha ?: 1f }) {
            GalleryImageBackdrop(uiEnabled, painter)
        }
        val zoomEnabled = active && original &&
            (loadState is AsyncImagePainter.State.Success || (ready && full && loadState is AsyncImagePainter.State.Loading)) &&
            imageTransition?.running != true && !dismissing
        if (desktopArtwork != null) {
            DesktopArtwork(painter, contentSize, desktopArtwork, zoomState, active, zoomEnabled,
                galleryImageDescription(image), onItemClick, gesture, framed = uiEnabled, imageUrl = image.imageUrl) { frame ->
                val photo = frame.guideTarget(Tip.Zoom, guideReady)
                if (active) imageTransition?.image(photo, image.id) ?: photo else photo
            }
        } else {
            val fitted = fitArtworkSize(contentSize,
                Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()), allowUpscaling)
            val width = with(density) { fitted.width.toDp() }
            val height = with(density) { fitted.height.toDp() }
            val wheel = artworkWheel(zoomState, zoomEnabled)
            Box(Modifier.fillMaxSize().then(gesture).then(wheel).zoomable(zoomState = zoomState,
                zoomEnabled = zoomEnabled,
                onTap = { onItemClick() }),
                contentAlignment = Alignment.Center) {
                val frame = Modifier.size(width, height).guideTarget(Tip.Zoom, guideReady).then(
                    if (albumSwipe == null) Modifier else Modifier.graphicsLayer {
                        clip = albumSwipe.moving
                        shape = RoundedCornerShape(16.dp * (1f - albumSwipe.backdropAlpha))
                    }
                )
                Image(painter, galleryImageDescription(image),
                    modifier = if (active) imageTransition?.image(frame, image.id) ?: frame else frame,
                    contentScale = ContentScale.Fit)
            }
        }
        if (active && imageTransition?.running != true) {
            AnimatedVisibility(loading) { CircularProgressIndicator(Modifier.size(32.dp), strokeWidth = 2.dp) }
            if (loadState is AsyncImagePainter.State.Error) {
                Surface(modifier = Modifier.padding(horizontal = WaifuSpacing.screen)
                    .widthIn(max = 360.dp).heightIn(max = maxHeight * 0.6f)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                    shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(WaifuSpacing.screen), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(WaifuSpacing.small)) {
                        Text(stringResource(Res.string.gallery_image_load_failed), style = MaterialTheme.typography.bodyMedium)
                        WaifuTextButton(onClick = onRetry ?: painter::restart) { Text(stringResource(Res.string.gallery_retry)) }
                    }
                }
            }
        }
    }
}
