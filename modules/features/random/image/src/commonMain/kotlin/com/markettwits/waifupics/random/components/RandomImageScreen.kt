package com.markettwits.waifupics.random.components

import com.markettwits.core_ui.components.guide.*
import com.markettwits.image_action.api.OriginalRequests
import waifupics.modules.features.random.image.generated.resources.image_action_failed
import androidx.compose.animation.*
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import com.markettwits.core_ui.components.design.LocalWaifuSnackbar
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.*
import com.markettwits.core_ui.components.design.LocalDesktopShortcuts
import com.markettwits.core_ui.components.image.DesktopArtworkState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.ExperimentalComposeUiApi
import com.markettwits.core_ui.components.design.WaifuOverlayButton
import com.markettwits.core_ui.components.design.WaifuHint
import com.markettwits.core_ui.components.design.WaifuImageLinkFeedback
import com.markettwits.core_ui.components.design.WaifuImagePreparationDialog
import com.markettwits.core_ui.components.design.WaifuImageShareSheet
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.markettwits.core_ui.provider.ApplicationViewModel
import com.markettwits.waifupics.filter.components.AgeRatingFilter
import com.markettwits.waifupics.filter.viewmodel.AgeRatingFilterViewModel
import com.markettwits.waifupics.random.components.bottom_info.BottomImageInfo
import com.markettwits.waifupics.random.components.bottom_info.ImageInformationSheet
import com.markettwits.waifupics.random.components.image_state.ImageState
import com.markettwits.waifupics.random.components.image_state.fuckup.ImageFuckup
import com.markettwits.waifupics.random.components.image_state.loading.ImageLoading
import com.markettwits.waifupics.random.components.image_state.suceess.ImageCardContent
import com.markettwits.core_ui.components.design.WaifuBackHandler
import com.markettwits.core_ui.components.zoomable.rememberZoomState
import kotlinx.coroutines.launch
import com.markettwits.waifupics.random.components.vertical_panel.VerticalControlPanel
import com.markettwits.waifupics.random.model.RandomImageState
import com.markettwits.waifupics.random.viewmodel.ImageViewModel
import com.markettwits.waifupics.random.viewmodel.PagerNavigation
import kotlin.math.max
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.stringResource
import waifupics.modules.features.random.image.generated.resources.Res
import waifupics.modules.features.random.image.generated.resources.retry_loading
import waifupics.modules.features.random.image.generated.resources.feed_load_failed
import waifupics.modules.features.random.image.generated.resources.image_information
import waifupics.modules.features.random.image.generated.resources.exit_full_screen

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun RandomImageScreen(
    randomImageViewModel: ImageViewModel = ApplicationViewModel(),
    paddingValues: PaddingValues,
    wideFeed: Boolean = false,
    hasNavigationRail: Boolean = false,
    onViewerVisibilityChanged: (Boolean) -> Unit = {},
) {
    val filterViewModel: AgeRatingFilterViewModel = ApplicationViewModel()
    val state by randomImageViewModel.state().collectAsState()
    val images by randomImageViewModel.images().collectAsState()
    val currentIndex by randomImageViewModel.currentIndex().collectAsState()
    val requestedPage by randomImageViewModel.requestedPage().collectAsState()
    val isFetching by randomImageViewModel.isFetching().collectAsState()
    val loadingError by randomImageViewModel.loadingError().collectAsState()
    val imageState by randomImageViewModel.loadedImageState().collectAsState()
    val favorites by randomImageViewModel.favorites().collectAsState()
    val isPreparingShare by randomImageViewModel.isPreparingShare.collectAsState()
    var information by remember { mutableStateOf<ImageDetails?>(null) }
    var showShare by remember { mutableStateOf(false) }
    val snackbar = LocalWaifuSnackbar.current
    WaifuImageLinkFeedback(randomImageViewModel.imageLinksCopied, snackbar)
    val pagerState = rememberPagerState(initialPage = currentIndex, pageCount = { max(images.size, 1) })
    val hasImages = images.isNotEmpty()
    val retryLabel = stringResource(Res.string.retry_loading)
    val actionErrorLabel = stringResource(Res.string.image_action_failed)
    val feedErrorLabel = stringResource(Res.string.feed_load_failed)
    val reportViewer by rememberUpdatedState(onViewerVisibilityChanged)
    val useArtworkLayout = LocalDesktopShortcuts.current || wideFeed
    val artwork = if (useArtworkLayout) remember { DesktopArtworkState() } else null
    var focusMode by remember { mutableStateOf(false) }
    val controls = updateTransition(focusMode, label = "Feed focus")
    val visible = images.getOrNull(pagerState.currentPage) as? RandomImageState.Success
    // Only the visible mobile page owns a transform. Neighbours keep their bounded previews.
    val zoom = if (!useArtworkLayout && visible != null) key(visible.id, visible.imageUrl) { rememberZoomState(25f) } else null
    val zoomed by remember(zoom, artwork) {
        derivedStateOf { ((zoom ?: artwork?.zoom)?.scale ?: 1f) > 1f }
    }
    val scope = rememberCoroutineScope()
    fun exitMobileViewer() {
        // Restoring the rail or the compact toolbar resizes the viewport and
        // cancels zoom animations. Finish the transform before changing layout.
        scope.launch {
            if (zoomed) zoom?.changeScaleAtCenter(1f, tween(160))
            focusMode = false
        }
    }
    WaifuBackHandler(enabled = !useArtworkLayout && (focusMode || zoomed) &&
        information == null && !showShare && !isPreparingShare, onBack = ::exitMobileViewer)
    LaunchedEffect(focusMode) { reportViewer(focusMode) }
    DisposableEffect(Unit) { onDispose { reportViewer(false) } }

    FeedPagerEffects(randomImageViewModel, pagerState, requestedPage, hasImages)
    val activeImage = images.getOrNull(currentIndex) as? RandomImageState.Success
    LaunchedEffect(state, loadingError, activeImage?.id) {
        val owner = activeImage?.id
        val error = state as? RandomImageState.Error
        if (error != null && hasImages && snackbar.showSnackbar(if (error.message == loadingError) feedErrorLabel else actionErrorLabel,
                actionLabel = if (error.message == loadingError) retryLabel else null) == SnackbarResult.ActionPerformed &&
            !pagerState.isScrollInProgress && randomImageViewModel.requestedPage().value == null &&
            (randomImageViewModel.images().value.getOrNull(pagerState.settledPage) as? RandomImageState.Success)?.id == owner &&
            randomImageViewModel.loadingError().value == error.message) {
            randomImageViewModel.retryLoading()
        }
    }
    LaunchedEffect(images) {
        if (!hasImages) focusMode = false
        if (information != null && images.none {
                it is RandomImageState.Success && it.id == information?.image?.id &&
                    it.imageUrl == information?.image?.imageUrl
            }) information = null
    }
    val actionsReady = !isPreparingShare && !pagerState.isScrollInProgress && requestedPage == null
    val loadedImage = (imageState as? ImageState.Success)?.takeIf {
        it.id == activeImage?.id && it.networkUrl == activeImage.imageUrl
    }
    val openInfo: () -> Unit = { activeImage?.let { information = ImageDetails(it, loadedImage) } }
    val openShare: () -> Unit = { if (loadedImage != null && actionsReady) showShare = true }
    val loadingNext = isFetching && (images.isEmpty() || currentIndex == images.lastIndex)
    val isFavorite = activeImage?.id in favorites

    val guide = LocalGuide.current
    if (guide != null) {
        val filter by filterViewModel.state().collectAsState()
        GuidePause(loadedImage == null || !actionsReady || focusMode || zoomed ||
            information != null || showShare || filter.isOpened)
        val start = remember(guide) { pagerState.settledPage }
        LaunchedEffect(guide, pagerState.settledPage, focusMode, zoomed) {
            if (pagerState.settledPage != start || focusMode) guide.learned(Tip.Browse)
            if (zoomed) guide.learned(Tip.Inspect)
        }
    }

    val feed: @Composable (onDetails: () -> Unit) -> Unit = { onDetails ->
        if (!hasImages) {
            when (state) {
                is RandomImageState.Error -> ImageFuckup(randomImageViewModel::retryLoading)
                else -> ImageLoading()
            }
        } else {
            VerticalPager(
                state = pagerState,
                key = { page -> (images.getOrNull(page) as? RandomImageState.Success)?.id ?: page },
                modifier = Modifier.fillMaxSize(),
                userScrollEnabled = !zoomed && information == null && !showShare && !isPreparingShare,
                pageSpacing = 0.dp,
                beyondViewportPageCount = OriginalRequests.prefetch.collectAsState().value.neighbours
            ) { page ->
                val image = images.getOrNull(page) as? RandomImageState.Success
                if (image != null) {
                    ImageCardContent(
                        image = image,
                        desktopArtwork = artwork,
                        onDetails = {
                            if (actionsReady && page == pagerState.settledPage && image.id == activeImage?.id) onDetails()
                        },
                        focusMode = focusMode,
                        active = pagerState.currentPage == page,
                        settled = pagerState.settledPage == page,
                        zoom = if (pagerState.currentPage == page) zoom else null,
                        animateBackground = page == pagerState.currentPage &&
                            !pagerState.isScrollInProgress && information == null,
                        onChangeImageState = {
                            randomImageViewModel.obtainImageState(image.id, image.imageUrl, it)
                        },
                        onDoubleTapFavorite = {
                            actionsReady && page == pagerState.settledPage &&
                                randomImageViewModel.onDoubleTapFavorite(image.id).also { if (it) guide?.learned(Tip.Save) }
                        },
                        onToggleControls = {
                            if (actionsReady && page == pagerState.settledPage && image.id == activeImage?.id) {
                                focusMode = !focusMode
                            }
                        }
                    )
                }
            }
        }
    }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (artwork != null) {
            val visibleLoaded = loadedImage?.takeIf { it.id == visible?.id && it.networkUrl == visible.imageUrl }
            DesktopFeed(artwork, randomImageViewModel, filterViewModel, pagerState, visible, visibleLoaded,
                actionsReady, visible?.id in favorites, loadingNext, focusMode, onFocusMode = { focusMode = it },
                hasNavigationRail = hasNavigationRail, zoomed = zoomed,
                modal = showShare || information != null || isPreparingShare,
                onShare = openShare, onInfo = openInfo, content = feed)
        } else BoxWithConstraints(Modifier.fillMaxSize()) {
            val density = LocalDensity.current
            var captionHeight by remember(density) { mutableStateOf(140.dp) }
            val compactControls = maxHeight - paddingValues.calculateTopPadding() -
                paddingValues.calculateBottomPadding() < 420.dp
            Box(Modifier.fillMaxSize()
                .then(if (compactControls && !focusMode) Modifier.padding(bottom = 68.dp) else Modifier)) {
                feed(openInfo)
            }

            controls.AnimatedVisibility(
                visible = { !it }, modifier = Modifier.align(Alignment.BottomCenter),
                enter = fadeIn(tween(200)), exit = fadeOut(tween(140))
            ) {
                // Start fading above the caption even when large type wraps the metadata.
                val background = MaterialTheme.colorScheme.background
                val height = if (compactControls) 80.dp
                    else captionHeight + paddingValues.calculateBottomPadding() + 96.dp
                val fade = if (compactControls) 0.9f else 96.dp / height
                Box(Modifier.fillMaxWidth().height(height).background(Brush.verticalGradient(
                    0f to Color.Transparent, fade to background.copy(alpha = 0.88f),
                    1f to background.copy(alpha = 0.96f)
                )))
            }

            Box(Modifier.fillMaxSize().padding(paddingValues)) {
                controls.AnimatedVisibility(
                    visible = { !it }, modifier = Modifier.fillMaxSize(),
                    enter = fadeIn(tween(200)), exit = fadeOut(tween(140))
                ) {
                    Box(Modifier.fillMaxSize()) {
                        if (!compactControls) activeImage?.let { image ->
                            BottomImageInfo(
                                modifier = Modifier.align(Alignment.BottomStart).widthIn(max = 440.dp)
                                    .fillMaxWidth()
                                    .onSizeChanged { captionHeight = with(density) { it.height.toDp() } }
                                    .padding(start = 20.dp, end = 92.dp, bottom = 20.dp),
                                imageData = image.imageData,
                                colorPalette = image.colorPalette,
                                loadedImage = loadedImage,
                                compact = false,
                                infoEnabled = actionsReady && !focusMode,
                                onInfo = openInfo
                            )
                        }
                        Row(
                            modifier = if (compactControls) {
                                Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp)
                                    .horizontalScroll(rememberScrollState())
                            } else {
                                Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 16.dp)
                            },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            VerticalControlPanel(
                                imageState = imageState,
                                actionsReady = actionsReady && !focusMode,
                                showLabels = !compactControls,
                                horizontal = compactControls,
                                isLoadingNext = loadingNext,
                                isFavorite = isFavorite,
                                imageId = activeImage?.id,
                                onClickAddToFavorite = {
                                    guide?.learned(Tip.Save)
                                    randomImageViewModel.onClickAddToFavorite()
                                },
                                onClickFetchRandomImage = randomImageViewModel::fetchRandomImage,
                                onClickShareImage = openShare,
                                onClickFilter = filterViewModel::toggle
                            )
                            if (compactControls && activeImage != null) {
                                WaifuOverlayButton(stringResource(Res.string.image_information), openInfo,
                                    enabled = actionsReady && !focusMode) {
                                    Icon(Icons.Outlined.Info, contentDescription = null)
                                }
                            }
                        }
                    }
                }
            }
            if (focusMode) ExitFullScreenButton(onBack = ::exitMobileViewer)
        }
        AgeRatingFilter(viewModel = filterViewModel)
        information?.let { details ->
            ImageInformationSheet(details.image, (imageState as? ImageState.Success)?.takeIf {
                it.id == details.image.id && it.networkUrl == details.image.imageUrl
            } ?: details.loadedImage, onDismiss = { information = null })
        }
        if (showShare) WaifuImageShareSheet(
            onDismiss = { showShare = false },
            onShareImage = randomImageViewModel::onClickShareImage,
            onShareLink = randomImageViewModel::onClickShareLink
        )
        if (isPreparingShare) WaifuImagePreparationDialog(onCancel = randomImageViewModel::cancelSharePreparation)
    }
}

@Composable
internal fun BoxScope.ExitFullScreenButton(onBack: () -> Unit) {
    val label = stringResource(Res.string.exit_full_screen)
    // Keep the same position as Home's menu button, independently of pager and zoom transforms.
    Box(Modifier.align(Alignment.TopStart).windowInsetsPadding(
        WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Start)
    ).padding(start = 8.dp).height(56.dp), contentAlignment = Alignment.Center) {
        WaifuHint(if (LocalDesktopShortcuts.current) "$label (Esc)" else label) {
            WaifuOverlayButton(label, onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = null)
            }
        }
    }
}

private data class ImageDetails(val image: RandomImageState.Success, val loadedImage: ImageState.Success?)

@Composable
private fun FeedPagerEffects(
    model: ImageViewModel,
    pagerState: PagerState,
    request: PagerNavigation?,
    hasImages: Boolean,
) {
    val currentRequest by rememberUpdatedState(request)
    val currentHasImages by rememberUpdatedState(hasImages)
    // Only explicit navigation commands drive the pager; swiping never feeds an animation back.
    LaunchedEffect(pagerState, model, request, hasImages) {
        if (request == null) return@LaunchedEffect
        if (!hasImages || request.page !in 0 until pagerState.pageCount) return@LaunchedEffect
        try {
            if (request.immediate || request.page == 0) pagerState.scrollToPage(request.page)
            else pagerState.animateScrollToPage(request.page)
        } catch (e: CancellationException) {
            // A finger can interrupt an animation without cancelling this screen's effect.
            currentCoroutineContext().ensureActive()
            snapshotFlow { pagerState.isScrollInProgress }.first { !it }
        }
        model.onNavigationCompleted(request, pagerState.settledPage)
    }
    LaunchedEffect(pagerState, model) {
        snapshotFlow {
            if (currentHasImages && currentRequest == null && !pagerState.isScrollInProgress)
                pagerState.settledPage else null
        }.collect { page ->
            if (page != null) model.onPageChanged(page)
        }
    }
}
