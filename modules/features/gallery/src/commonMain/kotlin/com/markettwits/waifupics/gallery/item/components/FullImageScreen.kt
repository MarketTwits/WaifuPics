package com.markettwits.waifupics.gallery.item.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.*
import com.markettwits.core_ui.components.image.LocalArtworkUpscaling
import com.markettwits.core_ui.components.design.WaifuImageLinkFeedback
import com.markettwits.core_ui.components.design.WaifuImagePreparationDialog
import com.markettwits.core_ui.components.design.WaifuImageShareSheet
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import com.markettwits.core_ui.provider.ApplicationViewModel
import com.markettwits.waifupics.gallery.common.GalleryDeletion
import org.koin.compose.koinInject
import com.markettwits.core_ui.components.zoomable.rememberZoomState
import com.markettwits.core_ui.components.zoomable.ZoomState
import androidx.compose.ui.geometry.Offset
import com.markettwits.waifupics.gallery.item.components.bottomBar.BottomBarScreenImage
import com.markettwits.waifupics.gallery.item.components.image.ZoomablePagerImage
import com.markettwits.waifupics.gallery.item.components.image.PrefetchGalleryBackdrops
import com.markettwits.waifupics.gallery.item.components.info.InfoImageBottomSheet
import com.markettwits.waifupics.gallery.item.components.topbar.TopBarScreenImage
import com.markettwits.waifupics.gallery.item.viewmodel.GalleryScreenViewModel
import com.markettwits.waifupics.gallery.item.viewmodel.GalleryScreenViewModel.ImageAction
import com.markettwits.waifupics.gallery.items.components.animations.GalleryImageTransition
import com.markettwits.waifupics.gallery.items.model.ImageFavoriteUi
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import waifupics.modules.features.gallery.generated.resources.Res
import waifupics.modules.features.gallery.generated.resources.gallery_save_failed
import waifupics.modules.features.gallery.generated.resources.gallery_share_failed
import waifupics.modules.features.gallery.generated.resources.gallery_use_as_failed
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun ImageScreenFull(modifier: Modifier = Modifier,
    imageTransition: GalleryImageTransition? = null,
    onBottomOverlayHeightChanged: (Dp) -> Unit = {},
    onCurrentImageChanged: (Int) -> Unit = {}, onClickPop: () -> Unit) {
    val viewModel: GalleryScreenViewModel = ApplicationViewModel()
    val deletion = koinInject<GalleryDeletion>()
    val matte = !LocalArtworkUpscaling.current
    val focusRequester = remember { FocusRequester() }
    val currentImage by viewModel.currentImage().collectAsState()
    val state by viewModel.state().collectAsState()
    val actionInProgress by viewModel.actionInProgress.collectAsState()
    var showInfo by remember { mutableStateOf(false) }
    var showShare by remember { mutableStateOf(false) }
    val images = remember(state.items) { state.items.filterIsInstance<ImageFavoriteUi.Base>() }
    val ids = remember(images) { images.map { it.id } }
    val pagerState = rememberPagerState(initialPage = images.indexOfFirst { it.id == currentImage.id }.coerceAtLeast(0)) {
        images.size
    }
    var visibleId by rememberSaveable { mutableIntStateOf(currentImage.id) }
    var restoredFocus by remember { mutableStateOf<Int?>(null) }
    var showUI by rememberSaveable { mutableStateOf(true) }
    var previewIndex by remember { mutableStateOf<Int?>(null) }
    var previewCommitted by remember { mutableStateOf(false) }
    var navigatingBack by remember { mutableStateOf(false) }
    var activeZoom by remember { mutableStateOf<ZoomState?>(null) }
    val scope = rememberCoroutineScope()
    var navigationJob by remember { mutableStateOf<Job?>(null) }
    val dismissOffset = remember { Animatable(0f) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var dragActive by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val dismissThreshold = with(density) { 120.dp.toPx() }
    val reportImage by rememberUpdatedState(onCurrentImageChanged)
    val pop by rememberUpdatedState(onClickPop)
    val close: () -> Unit = {
        if (!navigatingBack) {
            navigatingBack = true
            navigationJob?.cancel()
            scope.launch {
                val zoom = activeZoom
                if (zoom != null && zoom.scale > 1.01f) zoom.changeScale(1f, Offset.Zero, tween(160))
                pop()
            }
        }
    }
    // NavHost owns predictive back: it seeks the shared image transition with the gesture,
    // animates cancellation back to the viewer, and pops only after a committed gesture.
    LaunchedEffect(imageTransition?.visible) {
        if (imageTransition?.visible == false) {
            navigationJob?.cancel()
            previewIndex = null
            previewCommitted = false
            // Keep one stable source image while Navigation seeks the return transition.
            if (images.isNotEmpty() && pagerState.isScrollInProgress) {
                pagerState.scrollToPage(pagerState.currentPage.coerceIn(images.indices))
            }
        }
    }
    LaunchedEffect(deletion) { deletion.restoredFocus.collect {
        if (!navigatingBack && imageTransition?.visible != false) restoredFocus = it
    } }
    LaunchedEffect(ids, restoredFocus) {
        if (images.isEmpty()) {
            close()
            return@LaunchedEffect
        }
        val restoredIndex = images.indexOfFirst { it.id == restoredFocus }.takeIf { it >= 0 }
        if (restoredIndex != null) {
            visibleId = images[restoredIndex].id
        }
        val index = restoredIndex ?: images.indexOfFirst { it.id == visibleId }.takeIf { it >= 0 }
            ?: pagerState.currentPage.coerceIn(images.indices)
        pagerState.scrollToPage(index)
        if (restoredIndex != null) restoredFocus = null
        snapshotFlow { pagerState.currentPage }.collect { page ->
            images.getOrNull(page)?.let {
                visibleId = it.id
                viewModel.setCurrentItem(page)
                reportImage(it.id)
                if (previewCommitted && previewIndex == page) {
                    previewIndex = null
                    previewCommitted = false
                }
            }
        }
    }
    if (images.isEmpty()) return
    val actionSnackbar = remember { SnackbarHostState() }
    WaifuImageLinkFeedback(viewModel.imageLinksCopied, actionSnackbar)
    val saveFailed = stringResource(Res.string.gallery_save_failed)
    val shareFailed = stringResource(Res.string.gallery_share_failed)
    val useAsFailed = stringResource(Res.string.gallery_use_as_failed)
    LaunchedEffect(viewModel, saveFailed, shareFailed, useAsFailed) {
        viewModel.actionFailures.collect { failure ->
            actionSnackbar.showSnackbar(when (failure) {
                ImageAction.Save -> saveFailed
                ImageAction.Share -> shareFailed
                ImageAction.UseAs -> useAsFailed
            })
        }
    }
    if (!matte) PrefetchGalleryBackdrops(images, pagerState)
    LaunchedEffect(matte) { if (matte) focusRequester.requestFocus() }
    val page = pagerState.currentPage.coerceIn(images.indices)
    val displayedIndex = previewIndex?.coerceIn(images.indices) ?: page
    val displayed = images[displayedIndex]
    val busy = imageTransition?.running == true || navigatingBack
    val controlsVisible = showUI && dragOffset == 0f && !busy
    val imageOffset = if (dragActive) dragOffset else dismissOffset.value
    val dismissProgress = (imageOffset / (dismissThreshold * 3)).coerceIn(0f, 1f)
    val keyboard = if (matte) Modifier.focusRequester(focusRequester).onPreviewKeyEvent { event ->
        if (event.type != KeyEventType.KeyUp) false else when (event.key) {
            Key.Escape -> { close(); true }
            Key.DirectionLeft, Key.DirectionRight -> {
                if (!busy && previewIndex == null && activeZoom?.scale == 1f) {
                    val step = if (event.key == Key.DirectionLeft) -1 else 1
                    val target = (page + step).coerceIn(images.indices)
                    if (target != page) scope.launch { pagerState.animateScrollToPage(target) }
                    true
                } else false
            }
            else -> false
        }
    }.focusable() else Modifier
    BoxWithConstraints(modifier.fillMaxSize().then(keyboard).background(
        if (matte) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.background)) {
        val showFilmstrip = !matte || maxHeight >= 440.dp
        val artworkInsets = if (matte) Modifier.padding(horizontal = 16.dp).padding(
            top = 72.dp, bottom = if (showFilmstrip && images.size > 1) 148.dp else 80.dp
        ) else Modifier
        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize().then(artworkInsets), pageSpacing = 12.dp,
            beyondViewportPageCount = 1, userScrollEnabled = !busy && previewIndex == null,
            flingBehavior = PagerDefaults.flingBehavior(pagerState), key = { images[it].id }) { index ->
            val image = images[index]
            val zoom = rememberZoomState(maxScale = 8f)
            val active = index == page
            DisposableEffect(active, zoom) {
                if (active) activeZoom = zoom
                onDispose { if (activeZoom === zoom) activeZoom = null }
            }
            val canDismiss = active && !busy && previewIndex == null && zoom.scale <= 1.01f
            Box(Modifier.fillMaxSize()
                .pointerInput(canDismiss) {
                    if (!canDismiss) return@pointerInput
                    var dismissing = false
                    detectVerticalDragGestures(
                        onDragStart = {
                            dismissing = zoom.scale <= 1.01f
                            if (dismissing) {
                                scope.launch { dismissOffset.stop() }
                                dragOffset = dismissOffset.value
                                dragActive = true
                            }
                        },
                        onVerticalDrag = { change, delta ->
                            if (dismissing) {
                                change.consume()
                                dragOffset = (dragOffset + delta).coerceAtLeast(0f)
                            }
                        },
                        onDragEnd = {
                            if (dismissing) {
                                if (dragOffset >= dismissThreshold) {
                                    scope.launch { dismissOffset.snapTo(dragOffset); dragActive = false; close() }
                                }
                                else scope.launch {
                                    dismissOffset.snapTo(dragOffset)
                                    dragActive = false
                                    dismissOffset.animateTo(0f, spring())
                                    dragOffset = 0f
                                }
                            }
                        },
                        onDragCancel = {
                            if (dismissing) scope.launch {
                                dismissOffset.snapTo(dragOffset); dragActive = false
                                dismissOffset.animateTo(0f, spring()); dragOffset = 0f
                            }
                        }
                    )
                }.offset { IntOffset(0, if (active) imageOffset.roundToInt() else 0) }.graphicsLayer {
                    if (active) {
                        alpha = 1f - dismissProgress * 0.3f
                    }
                }) {
                ZoomablePagerImage(image, zoom, showUI, active,
                    resetZoom = !active && !pagerState.isScrollInProgress,
                    frameScale = if (active) 1f - dismissProgress * 0.16f else 1f,
                    imageTransition = imageTransition) {
                    showUI = !showUI
                }
            }
        }
        if (previewIndex != null) {
            Box(Modifier.fillMaxSize().background(
                if (matte) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.background
            ).then(artworkInsets)) {
                ZoomablePagerImage(displayed, rememberZoomState(), showUI, active = false,
                    resetZoom = false, frameScale = 1f, imageTransition = null, onItemClick = {})
            }
        }
        TopBarScreenImage(showUI = controlsVisible, createdDate = displayed.created,
            position = displayedIndex + 1, total = images.size,
            informationEnabled = previewIndex == null && !pagerState.isScrollInProgress && currentImage.id == displayed.id,
            matte = matte,
            isZoomed = (activeZoom?.scale ?: 1f) > 1.01f,
            onToggleZoom = if (matte) ({
                activeZoom?.let { zoom ->
                    scope.launch { zoom.changeScaleAtCenter(if (zoom.scale > 1.01f) 1f else 2f, tween(160)) }
                }
            }) else null,
            onClickGoBack = close, onClickInformation = { showInfo = true })
        BottomBarScreenImage(showUI = controlsVisible, images = images, selectedIndex = displayedIndex,
            onPreview = {
                navigationJob?.cancel()
                previewCommitted = false
                previewIndex = it
            }, onSelect = { target, animate ->
                navigationJob?.cancel()
                if (target == page) { previewIndex = null; previewCommitted = false }
                else {
                    val animatePage = animate && abs(target - page) <= 1
                    if (!animatePage) { previewIndex = target; previewCommitted = true }
                    navigationJob = scope.launch {
                        if (animatePage) pagerState.animateScrollToPage(target, animationSpec = tween(240))
                        else pagerState.scrollToPage(target)
                        previewIndex = null
                        previewCommitted = false
                    }
                }
            }, actionsEnabled = previewIndex == null && !pagerState.isScrollInProgress && currentImage.id == displayed.id,
            onClickDeleteImage = viewModel::onClickDelete, onClickShareImage = { showShare = true },
            onHeightChanged = onBottomOverlayHeightChanged, matte = matte, showFilmstrip = showFilmstrip)
        SnackbarHost(actionSnackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
        if (showInfo) InfoImageBottomSheet(
            onShare = { showShare = true },
            onSave = viewModel::onClickSaveToGallery,
            onDismiss = { showInfo = false }
        )
        if (showShare) WaifuImageShareSheet(
            onDismiss = { showShare = false },
            onShareImage = viewModel::onClickShareImage,
            onShareLink = viewModel::onClickShareLink
        )
        when (actionInProgress) {
            ImageAction.Save -> WaifuImagePreparationDialog(saving = true, onCancel = viewModel::cancelImagePreparation)
            ImageAction.Share -> WaifuImagePreparationDialog(onCancel = viewModel::cancelImagePreparation)
            else -> Unit
        }
    }
}
