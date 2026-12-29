package com.markettwits.waifupics.gallery.item.components

import com.markettwits.core_ui.components.guide.*
import com.markettwits.image_action.api.OriginalRequests
import com.markettwits.cache.image.ImageFavoriteCache
import com.markettwits.core_ui.components.image.DesktopArtworkState
import com.markettwits.core_ui.components.image.artworkBackdrop
import com.markettwits.core_ui.components.image.handleArtworkZoom
import com.markettwits.core_ui.components.design.LocalDesktopShortcuts
import androidx.compose.material3.SnackbarResult
import waifupics.modules.features.gallery.generated.resources.gallery_retry
import waifupics.modules.features.gallery.generated.resources.gallery_too_large
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.markettwits.core_ui.components.design.WaifuBackHandler
import kotlinx.coroutines.delay
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import com.markettwits.core_ui.components.design.LocalWaifuSnackbar
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import com.markettwits.core_ui.components.image.LocalArtworkUpscaling
import com.markettwits.core_ui.components.design.WaifuImageLinkFeedback
import com.markettwits.core_ui.components.design.WaifuImagePreparationDialog
import com.markettwits.core_ui.components.design.WaifuImageShareSheet
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import com.markettwits.core_ui.provider.ApplicationViewModel
import com.markettwits.waifupics.gallery.common.GalleryDeletion
import org.koin.compose.koinInject
import com.markettwits.core_ui.components.zoomable.rememberZoomState
import com.markettwits.core_ui.components.zoomable.ZoomState
import androidx.compose.ui.geometry.Offset
import com.markettwits.core_ui.components.image.dismissImage
import com.markettwits.core_ui.components.image.rememberImageDismissState
import com.markettwits.waifupics.gallery.item.components.bottomBar.BottomBarScreenImage
import com.markettwits.waifupics.gallery.item.components.image.ZoomablePagerImage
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
import com.markettwits.waifupics.gallery.items.components.AlbumSheet
import com.markettwits.waifupics.gallery.items.model.member
import com.markettwits.waifupics.gallery.items.model.ImageFavoriteUiState
import com.markettwits.waifupics.gallery.items.model.viewerIndex
import com.markettwits.waifupics.gallery.items.model.GalleryBookmark
import com.markettwits.waifupics.gallery.items.model.matches
import com.markettwits.waifupics.gallery.items.model.ViewerSession
import androidx.compose.material3.CircularProgressIndicator
import com.markettwits.waifupics.gallery.items.viewmodel.GalleryViewModel
import kotlin.math.abs
import com.markettwits.core_ui.components.image.viewerIdleTimeout
import com.markettwits.core_ui.components.image.ZoomIndicator

@Composable
fun ImageScreenFull(modifier: Modifier = Modifier,
    imageTransition: GalleryImageTransition? = null,
    isCurrentDestination: () -> Boolean = { true },
    onBottomOverlayHeightChanged: (Dp) -> Unit = {},
    previousScreen: @Composable () -> Unit = {},
    onCurrentImageChanged: (Int) -> Unit = {}, onClickPop: () -> Unit) {
    val viewModel: GalleryScreenViewModel = ApplicationViewModel()
    val deletion = koinInject<GalleryDeletion>()
    val gallery = ApplicationViewModel<GalleryViewModel>()
    val collections by gallery.collections.collectAsState()
    val album = collections.active?.album
    var showAlbums by remember { mutableStateOf(false) }
    val artwork = if (LocalDesktopShortcuts.current) remember { DesktopArtworkState() } else null
    val matte = !LocalArtworkUpscaling.current
    val focusRequester = remember { FocusRequester() }
    val currentImage by viewModel.currentImage().collectAsState()
    val session = rememberSaveable(saver = ViewerSession.saver) { ViewerSession() }
    if (currentImage === ImageFavoriteUi.Initial) {
        LaunchedEffect(session) {
            val bookmark = session.bookmark
            if (isCurrentDestination() && (bookmark == null || !gallery.restoreDetail(bookmark))) onClickPop()
        }
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val source = viewModel.state().collectAsState().value
    val actionInProgress by viewModel.actionInProgress.collectAsState()
    var showInfo by remember { mutableStateOf(false) }
    var showShare by remember { mutableStateOf(false) }
    val images = remember(source.items) { source.items.filterIsInstance<ImageFavoriteUi.Base>() }
    var comparison by remember(images) { mutableStateOf(false) }
    var interval by remember(images) { mutableIntStateOf(0) }
    val isCurrent by rememberUpdatedState(isCurrentDestination)
    var focus by remember { mutableStateOf(currentImage as? ImageFavoriteUi.Base) }
    var previousIndex by remember { mutableStateOf<Int?>(null) }
    var restoredFocus by remember { mutableStateOf<ImageFavoriteCache?>(null) }
    val visible = imageTransition?.visible != false
    val targetIndex = remember(source, restoredFocus, visible) {
        images.viewerIndex(focus, previousIndex, restoredFocus)
    }
    // Lazy layout can query an earlier key lambda as soon as pageCount changes (e.g. undo).
    // Page count, identity and content must always read the same snapshot.
    val pages by rememberUpdatedState(images)
    val pagerState = rememberPagerState(initialPage = targetIndex ?: 0) { pages.size }
    var showUI by rememberSaveable { mutableStateOf(true) }
    var previewIndex by remember { mutableStateOf<Int?>(null) }
    var navigatingBack by remember { mutableStateOf(false) }
    var activeZoom by remember { mutableStateOf<ZoomState?>(null) }
    val scope = rememberCoroutineScope()
    var navigationJob by remember { mutableStateOf<Job?>(null) }
    val swipe = rememberImageDismissState()
    val albumSwipe = swipe.takeIf { album != null }
    val reportImage by rememberUpdatedState(onCurrentImageChanged)
    val pop by rememberUpdatedState(onClickPop)
    val guide = LocalGuide.current
    val guiding = guide?.showing == true
    val close: () -> Unit = {
        if (!navigatingBack && isCurrent()) {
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
    LaunchedEffect(visible, images) {
        navigationJob?.cancel()
        previewIndex = null
        if (!visible) {
            // Keep one stable source image while Navigation seeks the return transition.
            if (images.isNotEmpty() && pagerState.isScrollInProgress) {
                pagerState.scrollToPage(pagerState.currentPage.coerceIn(images.indices))
            }
        }
    }
    LaunchedEffect(deletion) { deletion.restoredFocus.collect {
        if (!navigatingBack && isCurrent()) restoredFocus = it
    } }
    LaunchedEffect(source, restoredFocus, visible, navigatingBack) {
        if (!visible || navigatingBack || !isCurrent() || source is ImageFavoriteUiState.Loading) return@LaunchedEffect
        if (targetIndex == null) {
            close()
            return@LaunchedEffect
        }
        // A gesture can cancel scrollToPage and with it the entire page observer.
        if (pagerState.currentPage != targetIndex) pagerState.requestScrollToPage(targetIndex)
        snapshotFlow { pagerState.currentPage }.collect { page ->
            val image = images.getOrNull(page) ?: return@collect
            if (!isCurrent() || navigatingBack || !viewModel.setCurrentItem(image, source)) return@collect
            focus = image
            previousIndex = page
            session.bookmark = GalleryBookmark.from(image, gallery.collections.value.active?.key, gallery.query.value)
            reportImage(image.id)
            if (restoredFocus?.matches(image) == true) restoredFocus = null
        }
    }
    if (targetIndex == null) return
    val actionSnackbar = LocalWaifuSnackbar.current
    WaifuImageLinkFeedback(viewModel.imageLinksCopied, actionSnackbar)
    LaunchedEffect(viewModel) {
        viewModel.imagesCopied.collect { actionSnackbar.showSnackbar("Image copied") }
    }
    val saveFailed = stringResource(Res.string.gallery_save_failed)
    val shareFailed = stringResource(Res.string.gallery_share_failed)
    val useAsFailed = stringResource(Res.string.gallery_use_as_failed)
    val tooLarge = stringResource(Res.string.gallery_too_large)
    val retry = stringResource(Res.string.gallery_retry)
    LaunchedEffect(viewModel, saveFailed, shareFailed, useAsFailed, retry, tooLarge, currentImage.id) {
        viewModel.actionFailures.collectLatest { failure ->
            if (currentImage.id != failure.imageId) return@collectLatest
            val message = when (failure.action) {
                ImageAction.Copy -> "Can’t copy this image. Try saving the original."
                ImageAction.Save -> saveFailed
                ImageAction.Share, ImageAction.ShareLink -> shareFailed
                ImageAction.UseAs -> useAsFailed
            }
            if (failure.tooLarge) actionSnackbar.showSnackbar(tooLarge)
            else if (actionSnackbar.showSnackbar(message, retry) == SnackbarResult.ActionPerformed &&
                viewModel.currentImage().value.id == failure.imageId) {
                when (failure.action) {
                    ImageAction.Copy -> viewModel.onClickCopyImage()
                    ImageAction.Save -> viewModel.onClickSaveToGallery()
                    ImageAction.Share -> viewModel.onClickShareImage()
                    ImageAction.ShareLink -> viewModel.onClickShareLink()
                    ImageAction.UseAs -> viewModel.onClickSetImageAs()
                }
            }
        }
    }
    // When the toolbar disappears, its focused menu button leaves the composition.
    LaunchedEffect(matte, artwork != null && showUI, guiding) {
        if (matte && !guiding) focusRequester.requestFocus()
    }
    val page = pagerState.currentPage.coerceIn(images.indices)
    val displayedIndex = previewIndex?.coerceIn(images.indices) ?: page
    val displayed = images[displayedIndex]
    val busy = imageTransition?.running == true || navigatingBack
    val playing = interval > 0
    fun stopPlayback() {
        interval = 0
        showUI = true
    }
    if (playing) {
        val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
        WaifuBackHandler(onBack = ::stopPlayback)
        LaunchedEffect(interval, lifecycle, visible) {
            if (lifecycle != Lifecycle.State.RESUMED || !visible) {
                stopPlayback()
                return@LaunchedEffect
            }
            activeZoom?.changeScaleAtCenter(1f, tween(160))
            while (isCurrent() && pages.size > 1) {
                delay(interval * 1000L)
                if (!isCurrent() || pages.size < 2) break
                val next = (pagerState.currentPage + 1) % pages.size
                if (next == 0) pagerState.scrollToPage(next) else pagerState.animateScrollToPage(next)
            }
        }
    }
    val controlsVisible = showUI && !swipe.moving && !busy && !playing
    LaunchedEffect(page, activeZoom?.scale?.let { it > 1.01f } == true) { swipe.reset() }
    val keyboard = if (matte) Modifier.focusRequester(focusRequester).onPreviewKeyEvent { event ->
        if (playing) {
            if (event.type == KeyEventType.KeyUp) stopPlayback()
            true
        } else if (comparison || event.isCtrlPressed || event.isAltPressed || event.isMetaPressed ||
            showInfo || showAlbums || showShare || actionInProgress != null) false
        else if (event.type != KeyEventType.KeyUp) {
            artwork != null && (event.key == Key.DirectionLeft || event.key == Key.DirectionRight)
        } else when (event.key) {
            Key.I -> { if (!busy && currentImage == displayed) showInfo = true; true }
            Key.H -> { showUI = !showUI; true }
            Key.Plus, Key.Equals, Key.Minus, Key.Zero -> {
                if (artwork != null) artwork.handleArtworkZoom(event.key, scope)
                else activeZoom?.let { zoom ->
                    val target = when (event.key) {
                        Key.Zero -> 1f
                        Key.Minus -> zoom.scale / 1.25f
                        else -> zoom.scale * 1.25f
                    }
                    scope.launch { zoom.changeScaleAtCenter(target.coerceIn(1f, zoom.maxScale)) }
                }
                true
            }
            Key.MoveHome, Key.MoveEnd -> {
                if (!busy && previewIndex == null) {
                    val target = if (event.key == Key.MoveHome) 0 else images.lastIndex
                    scope.launch { pagerState.scrollToPage(target) }
                }
                true
            }
            Key.DirectionLeft, Key.DirectionRight, Key.PageUp, Key.PageDown -> {
                if (!busy && previewIndex == null && (artwork != null || activeZoom?.scale == 1f)) {
                    val step = if (event.key == Key.DirectionLeft || event.key == Key.PageUp) -1 else 1
                    val target = (page + step).coerceIn(images.indices)
                    if (target != page) scope.launch { pagerState.animateScrollToPage(target) }
                    true
                } else false
            }
            else -> false
        }
    }.focusable() else Modifier
    val canGuide = visible && controlsVisible && !comparison && !showInfo && !showAlbums && !showShare &&
        previewIndex == null && !pagerState.isScrollInProgress && actionInProgress == null
    if (guide != null) {
        val zoomed = (activeZoom?.scale ?: 1f) > 1.01f
        GuidePause(!canGuide || zoomed)
        LaunchedEffect(guide, zoomed, showInfo) {
            if (zoomed) guide.learned(Tip.Zoom)
            if (showInfo) guide.learned(Tip.Info)
        }
    }
    BoxWithConstraints(modifier.fillMaxSize().then(keyboard).viewerIdleTimeout(displayed.id,
        canGuide && !guiding
    ) { showUI = false }) {
        if (albumSwipe?.moving == true) {
            Box(Modifier.fillMaxSize().clearAndSetSemantics { }) {
                previousScreen()
                // The preview is visual only, including in the margins of the desktop viewer.
                Box(Modifier.matchParentSize().pointerInput(Unit) {})
            }
        }
        val backdrop = Modifier.artworkBackdrop(displayed.metadata?.colorPalette)
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = albumSwipe?.backdropAlpha ?: 1f }.then(backdrop))
        val showFilmstrip = maxHeight >= 440.dp
        val artworkInsets = if (matte && (artwork == null || showUI)) Modifier.padding(horizontal = 16.dp).padding(
            top = 72.dp, bottom = if (showFilmstrip && images.size > 1) 148.dp else 80.dp
        ) else Modifier
        // Retry failed neighbours and strip thumbnails as well as the visible original.
        var retryGeneration by remember { mutableIntStateOf(0) }
        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize().then(artworkInsets), pageSpacing = 12.dp,
            beyondViewportPageCount = OriginalRequests.prefetch.collectAsState().value.neighbours, userScrollEnabled = !busy && !playing && !comparison && previewIndex == null,
            flingBehavior = PagerDefaults.flingBehavior(pagerState), key = { pages.getOrNull(it)?.id ?: "removed-$it" }) { index ->
            val image = pages.getOrNull(index) ?: return@HorizontalPager
            val zoom = rememberZoomState(maxScale = if (artwork == null) 8f else 25f)
            val active = index == page
            DisposableEffect(active, zoom) {
                if (active) activeZoom = zoom
                onDispose { if (activeZoom === zoom) activeZoom = null }
            }
            val canDismiss = active && !busy && previewIndex == null && zoom.scale <= 1.01f
            val gesture = if (active) Modifier.dismissImage(swipe, canDismiss, {
                guide?.learned(Tip.Close)
                close()
            }, fadeArtwork = albumSwipe == null) else Modifier
            ZoomablePagerImage(image, zoom, showUI, active,
                retryGeneration = retryGeneration, onRetry = { retryGeneration++ },
                original = index == pagerState.settledPage,
                resetZoom = !active && !pagerState.isScrollInProgress,
                dismissing = active && swipe.moving,
                gesture = gesture, albumSwipe = albumSwipe.takeIf { active },
                imageTransition = imageTransition, desktopArtwork = artwork) {
                // Single taps are delayed by double-tap detection. Ignore a previous page's callback.
                if (isCurrent() && !busy && !pagerState.isScrollInProgress &&
                    pages.getOrNull(pagerState.currentPage)?.id == image.id
                ) showUI = !showUI
            }
        }
        if (previewIndex != null) {
            Box(Modifier.fillMaxSize().then(backdrop).then(artworkInsets)) {
                ZoomablePagerImage(displayed, rememberZoomState(), showUI, active = false,
                    original = false, resetZoom = false, dismissing = false, imageTransition = null, desktopArtwork = artwork, onItemClick = {})
            }
        }
        if (!busy && !swipe.moving) ZoomIndicator(activeZoom?.scale ?: 1f)
        TopBarScreenImage(showUI = controlsVisible, createdDate = displayed.created,
            compact = !showFilmstrip && maxWidth >= 520.dp,
            position = displayedIndex + 1, total = images.size,
            informationEnabled = actionInProgress == null && previewIndex == null && !pagerState.isScrollInProgress && currentImage == displayed,
            matte = matte, desktopArtwork = artwork,
            isZoomed = (activeZoom?.scale ?: 1f) > 1.01f,
            onToggleZoom = if (matte) ({
                activeZoom?.let { zoom ->
                    scope.launch { zoom.changeScaleAtCenter(if (zoom.scale > 1.01f) 1f else 2f, tween(160)) }
                }
            }) else null,
            onClickGoBack = close, onClickInformation = { showInfo = true })
        BottomBarScreenImage(showUI = controlsVisible, retryGeneration = retryGeneration, images = images, selectedIndex = displayedIndex,
            onPreview = {
                navigationJob?.cancel()
                previewIndex = it
            }, onSelect = { target, animate ->
                navigationJob?.cancel()
                previewIndex = null
                if (target in images.indices && target != pagerState.currentPage) {
                    if (animate && abs(target - pagerState.currentPage) == 1) {
                        navigationJob = scope.launch {
                            pagerState.animateScrollToPage(target, animationSpec = tween(240))
                        }
                    } else {
                        pagerState.requestScrollToPage(target)
                    }
                }
            }, actionsEnabled = actionInProgress == null && previewIndex == null && !pagerState.isScrollInProgress && currentImage == displayed,
            onAlbums = { showAlbums = true }, inAlbum = album != null,
            onShareOriginal = viewModel::onClickShareImage, onShareLink = viewModel::onClickShareLink,
            onClickDeleteImage = {
                if (album != null) gallery.removeFromAlbum(listOf(displayed)) else viewModel.onClickDelete()
            }, onClickShareImage = { showShare = true },
            onHeightChanged = onBottomOverlayHeightChanged, matte = matte, showFilmstrip = showFilmstrip)
        if (playing) Box(Modifier.fillMaxSize().clickable(onClickLabel = "Stop slideshow", onClick = ::stopPlayback))
        if (comparison && images.size > 1) ComparePhotos(images, page) { comparison = false }
        if (showInfo) InfoImageBottomSheet(
            multiple = images.size > 1,
            onCopy = viewModel::onClickCopyImage,
            onCompare = { if (images.size > 1) comparison = true },
            onPlay = { seconds ->
                if (images.size > 1 && isCurrent()) {
                    navigationJob?.cancel()
                    showUI = false
                    interval = seconds
                }
            },
            onShare = { showShare = true },
            onSave = viewModel::onClickSaveToGallery,
            onAlbums = { showAlbums = true },
            onOpenAlbum = { key ->
                if (isCurrent() && !navigatingBack) {
                    gallery.openCollection(key)
                    close()
                }
            },
            onDismiss = { showInfo = false }
        )
        if (showAlbums) displayed.member()?.let { member ->
            AlbumSheet(setOf(member), onApplied = { showAlbums = false }, onDismiss = { showAlbums = false })
        }
        if (showShare) WaifuImageShareSheet(
            onDismiss = { showShare = false },
            onShareImage = viewModel::onClickShareImage,
            onShareLink = viewModel::onClickShareLink
        )
        when (actionInProgress) {
            ImageAction.Copy -> WaifuImagePreparationDialog(title = "Copying original…", onCancel = viewModel::cancelImagePreparation)
            ImageAction.Save -> WaifuImagePreparationDialog(saving = true, onCancel = viewModel::cancelImagePreparation)
            ImageAction.Share -> WaifuImagePreparationDialog(onCancel = viewModel::cancelImagePreparation)
            else -> Unit
        }
    }
}
