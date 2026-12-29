package com.markettwits.waifupics.random.components.image_state.suceess

import com.markettwits.core_ui.components.guide.Tip
import com.markettwits.core_ui.components.guide.guideTarget
import com.markettwits.core_ui.components.image.originalDimensions
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import com.markettwits.core_ui.components.image.artworkFrame
import kotlin.math.roundToInt
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import coil3.compose.LocalPlatformContext
import coil3.compose.SubcomposeAsyncImage
import coil3.request.ImageRequest
import androidx.compose.runtime.collectAsState
import coil3.size.Scale
import coil3.size.Precision
import com.markettwits.image_action.api.OriginalRequests
import com.markettwits.core_ui.components.image.LocalArtworkUpscaling
import com.markettwits.core_ui.components.image.DesktopArtwork
import com.markettwits.core_ui.components.image.DesktopArtworkState
import com.markettwits.core_ui.components.zoomable.rememberZoomState
import com.markettwits.core_ui.components.zoomable.ZoomState
import com.markettwits.waifupics.random.components.image_state.ImageState
import com.markettwits.waifupics.random.components.FeedCaption
import com.markettwits.waifupics.random.model.RandomImageState
import com.markettwits.waifupics.random.components.image_state.fuckup.ImageFuckup
import com.markettwits.waifupics.random.components.image_state.loading.ImageLoading

@Composable
internal fun ImageCardContent(
    modifier: Modifier = Modifier,
    desktopArtwork: DesktopArtworkState?,
    focusMode: Boolean,
    active: Boolean,
    settled: Boolean,
    image: RandomImageState.Success,
    onDetails: () -> Unit,
    animateBackground: Boolean,
    zoom: ZoomState?,
    onChangeImageState: (ImageState) -> Unit,
    onDoubleTapFavorite: () -> Boolean,
    onToggleControls: () -> Unit
) {

    val id = image.id
    val imageUrl = image.imageUrl
    var retryAttempt by remember(id, imageUrl) { mutableIntStateOf(0) }
    val hearts = remember(id, imageUrl) { mutableStateListOf<FavoriteHeart>() }
    var heartSequence by remember(id, imageUrl) { mutableIntStateOf(0) }
    val toggleControls by rememberUpdatedState(onToggleControls)
    val favorite by rememberUpdatedState(onDoubleTapFavorite)
    fun favoriteAt(position: Offset) {
        if (favorite()) {
            if (hearts.size >= 5) hearts.removeAt(0)
            hearts.add(FavoriteHeart(++heartSequence, position))
        }
    }
    val allowUpscaling = LocalArtworkUpscaling.current
    val context = LocalPlatformContext.current
    // A fast fling can cross several current pages before settling. Decode
    // the original only for the settled one, keeping previews for the others.
    val preview = if (desktopArtwork != null) !settled else !active
    val neighbour = if (preview) OriginalRequests.prefetch.collectAsState().value.pixels else 0
    val original = settled && desktopArtwork != null
    val request = remember(context, imageUrl, neighbour, original) {
        ImageRequest.Builder(context).data(imageUrl).diskCacheKey(imageUrl)
            .memoryCacheKey(imageUrl).placeholderMemoryCacheKey(imageUrl)
            .precision(Precision.INEXACT)
            .apply {
                when {
                    original -> size(coil3.size.Size.ORIGINAL)
                    neighbour > 0 -> size(neighbour).scale(Scale.FIT)
                }
            }.build()
    }
    val matte = !allowUpscaling

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        key(retryAttempt) {
            Box(
                modifier = Modifier
                    .fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                SubcomposeAsyncImage(
                    modifier = modifier
                        .fillMaxSize()
                        .testTag("feed-image-$id"),
                    model = request,
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.Center,
                    contentDescription = "View image",
                    loading = {
                        ImageLoading()
                        LaunchedEffect(id, imageUrl) { onChangeImageState(ImageState.Loading) }
                    }, success = {
                        val loadedPainter = it.painter
                        val result = it.result
                        val loaded = remember(id, imageUrl, result) {
                            val source = originalDimensions(imageUrl)
                            val decoded = result.image.takeUnless { result.isSampled }
                            ImageState.Success(id, imageUrl, source?.width ?: decoded?.width ?: 0,
                                source?.height ?: decoded?.height ?: 0, false)
                        }
                        if (desktopArtwork != null) {
                            val bitmap = result.image
                            val pixels = Size(
                                loaded.width.takeIf { it > 0 }?.toFloat() ?: bitmap.width.toFloat(),
                                loaded.height.takeIf { it > 0 }?.toFloat() ?: bitmap.height.toFloat())
                            val transform = rememberZoomState(25f)
                            CaptionedArtwork(pixels, desktopArtwork, transform, focusMode,
                                caption = { FeedCaption(image.imageData, loaded, onDetails) }) {
                                Box(Modifier.semantics { onClick { toggleControls(); true } }) {
                                    DesktopArtwork(loadedPainter, pixels, desktopArtwork, transform,
                                        active = active, enabled = active, description = "View image", imageUrl = imageUrl,
                                        onTap = { toggleControls() }, framed = !focusMode,
                                        onFavorite = ::favoriteAt) { it.guideTarget(Tip.Browse, active) }
                                    FavoriteHeartOverlay(hearts, onFinished = { hearts.remove(it) })
                                }
                            }
                        } else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            if (!matte) AnimatedImageBackground(loadedPainter, image.colorPalette, animateBackground)
                            FeedImage(
                                preview = loadedPainter,
                                sampled = result.isSampled,
                                url = imageUrl,
                                zoom = zoom,
                                focusMode = focusMode,
                                matte = matte,
                                onToggleControls = { toggleControls() },
                                onFavorite = ::favoriteAt
                            )
                            FavoriteHeartOverlay(hearts, onFinished = { hearts.remove(it) })
                        }
                        LaunchedEffect(loaded) { onChangeImageState(loaded) }
                    },
                    error = {
                        val message = it.result.throwable.message ?: "Could not load image"
                        ImageFuckup(onRetry = { retryAttempt++ })
                        LaunchedEffect(id, imageUrl, it.result) {
                            onChangeImageState(ImageState.Error(message))
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun CaptionedArtwork(
    pixels: Size, desktopArtwork: DesktopArtworkState, transform: ZoomState, focusMode: Boolean,
    caption: @Composable () -> Unit, artwork: @Composable () -> Unit
) {
    Layout(modifier = Modifier.fillMaxSize(), content = {
        artwork()
        Box { if (!focusMode) caption() }
    }) { children, constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val footer = if (!focusMode && height >= 264.dp.roundToPx())
            children[1].measure(Constraints(maxWidth = width, maxHeight = height / 3)) else null
        val stageHeight = height - (footer?.height ?: 0)
        val stage = children[0].measure(Constraints.fixed(width, stageHeight))
        val frame = artworkFrame(pixels, Size(width.toFloat(), stageHeight.toFloat()),
            density, desktopArtwork.mode, framed = !focusMode)
        val gap = 12.dp.roundToPx()
        layout(width, height) {
            stage.place(0, 0)
            // Keep the caption near small photos. Read the scale during
            // placement so panning/zooming never remeasures the text.
            if (footer != null) {
                val y = captionTop(stageHeight, frame.height * transform.scale, gap)
                footer.placeRelative((width - footer.width) / 2, y)
            }
        }
    }
}

internal fun captionTop(stageHeight: Int, imageHeight: Float, gap: Int): Int =
    minOf(stageHeight, ((stageHeight + imageHeight) / 2).roundToInt() + gap)

internal data class FavoriteHeart(val sequence: Int, val position: Offset)
