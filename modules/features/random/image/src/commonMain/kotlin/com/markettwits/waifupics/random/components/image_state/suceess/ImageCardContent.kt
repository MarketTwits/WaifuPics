package com.markettwits.waifupics.random.components.image_state.suceess

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import coil3.compose.LocalPlatformContext
import coil3.compose.SubcomposeAsyncImage
import coil3.request.ImageRequest
import coil3.size.Size
import com.markettwits.core_ui.components.image.LocalArtworkUpscaling
import com.markettwits.waifupics.random.components.image_state.full_screen.HomeImageTransition
import com.markettwits.waifupics.random.components.image_state.full_screen.HomeSharedImage
import com.markettwits.waifupics.random.components.image_state.ImageState
import com.markettwits.waifupics.random.components.image_state.fuckup.ImageFuckup
import com.markettwits.waifupics.random.components.image_state.loading.ImageLoading

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun SharedTransitionScope.ImageCardContent(
    modifier: Modifier = Modifier,
    imageUrl: String,
    id: Int,
    colorPalette: List<List<Int>>,
    animateBackground: Boolean,
    showSupportingPane: Boolean,
    sharedKey: String,
    fullscreenTransition: Transition<Boolean>,
    isFullscreenImage: Boolean,
    onChangeImageState: (ImageState) -> Unit,
    onDoubleTapFavorite: () -> Boolean,
    onOpenFullScreen: (Painter) -> Unit
) {

    var retryAttempt by remember(id, imageUrl) { mutableIntStateOf(0) }
    val hearts = remember(id, imageUrl) { mutableStateListOf<FavoriteHeart>() }
    var heartSequence by remember(id, imageUrl) { mutableIntStateOf(0) }
    val openFullScreen by rememberUpdatedState(onOpenFullScreen)
    val favorite by rememberUpdatedState(onDoubleTapFavorite)
    val allowUpscaling = LocalArtworkUpscaling.current
    val context = LocalPlatformContext.current
    val request = remember(context, imageUrl, allowUpscaling) {
        if (allowUpscaling) imageUrl
        else ImageRequest.Builder(context).data(imageUrl).size(Size.ORIGINAL).build()
    }
    val matte = !allowUpscaling || showSupportingPane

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
                        Box(Modifier.fillMaxSize()
                            .semantics { onClick { openFullScreen(loadedPainter); true } }
                            .then(if (matte) Modifier.onKeyEvent { event ->
                                if (event.type == KeyEventType.KeyUp && (event.key == Key.Enter || event.key == Key.Spacebar)) {
                                    openFullScreen(loadedPainter)
                                    true
                                } else false
                            }.focusable() else Modifier)
                            .pointerInput(id, imageUrl, loadedPainter) {
                                detectTapGestures(
                                    onTap = { openFullScreen(loadedPainter) },
                                    onDoubleTap = { position ->
                                        if (favorite()) {
                                            if (hearts.size >= 5) hearts.removeAt(0)
                                            hearts.add(FavoriteHeart(++heartSequence, position))
                                        }
                                    }
                                )
                            }, contentAlignment = Alignment.Center) {
                            if (!matte) AnimatedImageBackground(it.painter, colorPalette, animateBackground)
                            fullscreenTransition.AnimatedVisibility(
                                visible = { expanded -> !expanded || !isFullscreenImage },
                                modifier = Modifier.fillMaxSize(),
                                enter = fadeIn(tween(180)), exit = fadeOut(tween(180))
                            ) {
                                HomeSharedImage(loadedPainter, null,
                                    HomeImageTransition(this@ImageCardContent, this, sharedKey),
                                    when {
                                        showSupportingPane -> Modifier.padding(20.dp)
                                        matte -> Modifier
                                        else -> Modifier.softFitEdges(loadedPainter.intrinsicSize)
                                    })
                            }
                            FavoriteHeartOverlay(hearts, onFinished = { hearts.remove(it) })
                        }
                        LaunchedEffect(id, imageUrl, it.result) {
                            onChangeImageState(
                                ImageState.Success(
                                    id,
                                    imageUrl,
                                    it.result.image.width,
                                    it.result.image.height,
                                    false
                                )
                            )
                        }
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

internal data class FavoriteHeart(val sequence: Int, val position: Offset)
