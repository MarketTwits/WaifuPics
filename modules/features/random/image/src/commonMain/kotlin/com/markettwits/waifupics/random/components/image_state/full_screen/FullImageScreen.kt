package com.markettwits.waifupics.random.components.image_state.full_screen

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ZoomOutMap
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import com.markettwits.core_ui.components.design.WaifuBackHandler
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import com.markettwits.core_ui.components.image.dismissImage
import com.markettwits.core_ui.components.image.rememberImageDismissState
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.key.*
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImagePainter
import coil3.compose.LocalPlatformContext
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import com.markettwits.core_ui.components.design.WaifuOverlayButton
import com.markettwits.core_ui.components.image.LocalArtworkUpscaling
import com.markettwits.core_ui.components.zoomable.ScrollGesturePropagation
import com.markettwits.core_ui.components.zoomable.rememberZoomState
import com.markettwits.core_ui.components.zoomable.zoomable
import com.markettwits.waifupics.random.components.image_state.suceess.AnimatedImageBackground
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import waifupics.modules.features.random.image.generated.resources.*
import kotlin.math.roundToInt

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun FullImageScreen(
    modifier: Modifier = Modifier,
    imageUrl: String,
    preview: Painter,
    colorPalette: List<List<Int>>,
    imageTransition: HomeImageTransition,
    transitionRunning: Boolean,
    isVisible: Boolean,
    onShare: () -> Unit,
    onDismiss: () -> Unit
) {
    val allowUpscaling = LocalArtworkUpscaling.current
    val zoomState = rememberZoomState(maxScale = 25f)
    val context = LocalPlatformContext.current
    val imageRequest = remember(context, imageUrl) {
        ImageRequest.Builder(context).data(imageUrl).size(coil3.size.Size.ORIGINAL).build()
    }
    var retryAttempt by remember { mutableIntStateOf(0) }
    val fullPainter = key(retryAttempt) { rememberAsyncImagePainter(imageRequest) }
    val fullState by fullPainter.state.collectAsState()
    // Keep the already decoded artwork throughout the shared transition, even on a slow connection.
    val painter = if (!transitionRunning && fullState is AsyncImagePainter.State.Success) fullPainter else preview
    val scope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }
    val swipe = rememberImageDismissState()
    var showControls by remember { mutableStateOf(true) }
    var closing by remember { mutableStateOf(false) }
    val dismiss by rememberUpdatedState(onDismiss)
    val isZoomed = zoomState.scale > 1.01f
    val closeDescription = stringResource(Res.string.close_full_image)
    val resetDescription = stringResource(Res.string.reset_image_zoom)
    val zoomDescription = stringResource(if (isZoomed) Res.string.zoomed_image else Res.string.original_image_size)
    val close: () -> Unit = {
        if (isVisible && !closing) {
            closing = true
            scope.launch {
                if (isZoomed) zoomState.changeScale(1f, Offset.Zero, tween(160))
                dismiss()
            }
        }
    }
    val canDismiss = isVisible && !closing && !transitionRunning && !isZoomed
    val controlsVisible = showControls && isVisible && !closing && !transitionRunning && !swipe.moving
    // Consume repeated Back presses until the return transition has disposed the viewer.
    WaifuBackHandler(enabled = true, onBack = close)
    LaunchedEffect(isVisible) { if (isVisible) focusRequester.requestFocus() }
    LaunchedEffect(painter, allowUpscaling) {
        val success = fullState as? AsyncImagePainter.State.Success
        zoomState.setContentSize(if (painter === fullPainter && success != null)
            Size(success.result.image.width.toFloat(), success.result.image.height.toFloat()) else preview.intrinsicSize, allowUpscaling)
    }
    LaunchedEffect(isZoomed) { if (isZoomed) swipe.reset() }

    BoxWithConstraints(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).clipToBounds()
        .focusRequester(focusRequester).onPreviewKeyEvent {
            if (it.key == Key.Escape && it.type == KeyEventType.KeyUp) { close(); true } else false
        }.focusable().semantics {
            stateDescription = zoomDescription
            customActions = listOf(CustomAccessibilityAction(closeDescription) { close(); true },
                CustomAccessibilityAction(resetDescription) {
                    scope.launch { zoomState.changeScale(1f, Offset.Zero, tween(200)) }; true
                })
        }, contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - swipe.progress * 0.7f }) {
            if (allowUpscaling) AnimatedImageBackground(preview, colorPalette,
                animate = isVisible && !transitionRunning && !closing && !swipe.moving)
        }
        // Keep one full-screen zoom viewport so scaling never changes its size or focal point.
        // Safe insets belong to the overlay controls, which are drawn above the artwork below.
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().dismissImage(swipe, canDismiss, close)) {
                HomeSharedImage(painter, stringResource(Res.string.full_image), imageTransition,
                    Modifier.clipToBounds().zoomable(zoomState,
                        zoomEnabled = isVisible && !closing && !transitionRunning,
                        scrollGesturePropagation = ScrollGesturePropagation.NotZoomed,
                        onTap = { if (isVisible && !closing && !transitionRunning) showControls = !showControls }))
            }
        }
        AnimatedVisibility(controlsVisible,
            modifier = Modifier.align(Alignment.TopCenter).safeDrawingPadding(),
            enter = fadeIn(tween(180)) + slideInVertically(tween(220)) { -it / 4 },
            exit = fadeOut(tween(120)) + slideOutVertically(tween(160)) { -it / 4 }) {
            Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                FullImageButton(closeDescription, close) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, null, Modifier.size(22.dp))
                }
                Spacer(Modifier.weight(1f))
                FullImageButton(stringResource(Res.string.share_image), onShare) {
                    Icon(Icons.Outlined.Share, null, Modifier.size(22.dp))
                }
                if (fullState is AsyncImagePainter.State.Error) FullImageButton(
                    stringResource(Res.string.retry_loading), { retryAttempt++ }) {
                    Icon(Icons.Outlined.Refresh, null, Modifier.size(22.dp))
                }
                if (!allowUpscaling) {
                    FullImageButton(stringResource(Res.string.zoom_out), {
                        scope.launch { zoomState.changeScaleAtCenter(zoomState.scale / 1.5f, tween(160)) }
                    }, enabled = isZoomed) {
                        Icon(Icons.Filled.Remove, null, Modifier.size(22.dp))
                    }
                    FullImageButton(stringResource(Res.string.zoom_in), {
                        scope.launch { zoomState.changeScaleAtCenter(zoomState.scale * 1.5f, tween(160)) }
                    }, enabled = zoomState.scale < zoomState.maxScale) {
                        Icon(Icons.Filled.Add, null, Modifier.size(22.dp))
                    }
                }
                AnimatedVisibility(isZoomed, enter = fadeIn(tween(160)), exit = fadeOut(tween(120))) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                            contentColor = MaterialTheme.colorScheme.secondary) {
                            val scaleLabel = (zoomState.scale * 10).roundToInt()
                            Text("${scaleLabel / 10}.${scaleLabel % 10}×", Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                style = MaterialTheme.typography.labelMedium)
                        }
                        FullImageButton(resetDescription, { scope.launch { zoomState.changeScale(1f, Offset.Zero, tween(200)) } }) {
                            Icon(Icons.Outlined.ZoomOutMap, null, Modifier.size(22.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FullImageButton(description: String, onClick: () -> Unit, enabled: Boolean = true, content: @Composable () -> Unit) {
    WaifuOverlayButton(description, onClick, enabled = enabled, content = content)
}
