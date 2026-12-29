package com.markettwits.waifupics.gallery.items.components

import com.markettwits.core_ui.components.guide.*
import com.markettwits.core_ui.components.design.WaifuTextButton
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.input.key.*
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.focusable
import com.markettwits.core_ui.components.design.LocalDesktopShortcuts
import com.markettwits.waifupics.gallery.items.components.picker.SelectionViewer
import com.markettwits.waifupics.gallery.items.components.allert_dialog.ProtectedAlertDialog
import com.markettwits.core_ui.components.design.WaifuDialog
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.runtime.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarResult
import com.markettwits.core_ui.components.design.LocalWaifuSnackbar
import kotlinx.coroutines.flow.first
import androidx.compose.material3.Text
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import com.markettwits.core_ui.components.image.LocalDesktopTransfer
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import com.markettwits.waifupics.gallery.common.GalleryDecode
import com.markettwits.waifupics.gallery.common.rememberGalleryImageRequest
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import com.markettwits.core_ui.components.design.WaifuBackHandler
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import com.markettwits.core_ui.provider.ApplicationViewModel
import com.markettwits.core_ui.components.design.WaifuLoadingIndicator
import com.markettwits.core_ui.components.design.WaifuImageLinkFeedback
import com.markettwits.core_ui.components.design.WaifuImagePreparationDialog
import com.markettwits.core_ui.components.design.WaifuImageShareSheet
import com.markettwits.theme.components.WaifuSpacing
import com.markettwits.waifupics.gallery.items.components.animations.GalleryImageTransition
import com.markettwits.waifupics.gallery.items.components.picker.SelectionSheet
import com.markettwits.waifupics.gallery.items.components.picker.SelectionHeader
import com.markettwits.waifupics.gallery.items.components.picker.SelectionPreview
import com.markettwits.waifupics.gallery.items.model.*
import com.markettwits.waifupics.gallery.items.viewmodel.GalleryViewModel
import kotlinx.datetime.TimeZoneContext
import org.jetbrains.compose.resources.stringResource
import waifupics.modules.features.gallery.generated.resources.*
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun isGallerySelecting(): Boolean = ApplicationViewModel<GalleryViewModel>().selectedState().collectAsState().value

data class GalleryPosition(val index: Int = 0, val offset: Int = 0)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun GalleryScreen(onClickGoDetail: (GalleryPosition) -> Unit, paddingValues: PaddingValues,
    previewPosition: GalleryPosition? = null, wide: Boolean = false,
    isCurrentDestination: () -> Boolean = { true },
    imageTransition: GalleryImageTransition? = null, returnToImageId: Int? = null,
    onBottomOverlayHeightChanged: (Dp) -> Unit = {}) {
    val viewModel: GalleryViewModel = ApplicationViewModel()
    val state = viewModel.state().collectAsState().value
    // A drag preview must never consume events or intercept Back from the viewer.
    if (previewPosition == null) {
        val shareSnackbar = LocalWaifuSnackbar.current
        WaifuImageLinkFeedback(viewModel.imageLinksCopied, shareSnackbar)
        val loadFailed = stringResource(Res.string.gallery_load_failed)
        val retry = stringResource(Res.string.gallery_retry)
        LaunchedEffect(state) {
            if (state is ImageFavoriteUiState.Error && state.items.isNotEmpty() &&
                shareSnackbar.showSnackbar(loadFailed, retry) == SnackbarResult.ActionPerformed) {
                viewModel.favoriteImages()
            }
        }
    }
    val loading = state is ImageFavoriteUiState.Loading
    val contentAlpha = remember { Animatable(if (returnToImageId != null) 1f else 0f) }
    var showLoading by remember { mutableStateOf(false) }
    LaunchedEffect(loading) {
        if (loading) {
            showLoading = false
            delay(180)
            showLoading = true
        } else {
            showLoading = false
            contentAlpha.animateTo(1f, tween(180))
        }
    }
    val selected by viewModel.selectedState().collectAsState()
    val selectedMedia = viewModel.selectedPhotoState()
    var reviewing by remember(selected) { mutableStateOf(false) }
    val preparation by viewModel.preparation.collectAsState()
    val hidden by viewModel.hiddenMode.collectAsState()
    val hiddenCount by viewModel.hiddenCount.collectAsState()
    val collections by viewModel.collections.collectAsState()
    val active = collections.active
    var adding by remember(hidden, active?.key) { mutableStateOf(false) }
    var showAlbums by if (hidden || selected) remember(hidden, selected) { mutableStateOf(false) }
        else rememberSaveable { mutableStateOf(false) }
    var confirmHidden by remember { mutableStateOf(false) }
    var cacheSettings by remember { mutableStateOf(false) }
    val savedLayout by viewModel.layout().collectAsState()
    val layout = savedLayout ?: GalleryLayout(keepAspectRatio = LocalDesktopShortcuts.current)
    var showLayout by rememberSaveable { mutableStateOf(false) }
    var showShare by remember { mutableStateOf(false) }
    val query by viewModel.query.collectAsState()
    var showFilters by remember(hidden) { mutableStateOf(false) }
    var focusOnOpen by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val desktop = LocalDesktopShortcuts.current
    var heldPhoto by remember(hidden, active?.key, query) { mutableStateOf<Int?>(null) }
    val pointer = remember(hidden, active?.key, query) { GalleryPointer() }
    val guide = LocalGuide.current
    val guiding = guide?.showing == true
    if (guide != null && previewPosition == null) {
        GuidePause(loading || hidden || selected || query != null || heldPhoto != null ||
            pointer.quickLook != null || pointer.dragging || pointer.menu != null || showLayout ||
            showFilters || cacheSettings || showAlbums || adding || preparation != null || showShare)
        LaunchedEffect(guide, selected, showAlbums, query != null) {
            if (selected) guide.learned(Tip.Select)
            if (showAlbums) guide.learned(Tip.Albums)
            if (query != null) guide.learned(Tip.Search)
        }
    }
    val keyboardFocus = remember { FocusRequester() }
    LaunchedEffect(selected, query == null, previewPosition, guiding) {
        if (selected) focusManager.clearFocus()
        if (desktop && !guiding && previewPosition == null && (query == null || selected)) keyboardFocus.requestFocus()
    }
    val normalGrid = rememberLazyGridState()
    val hiddenGrid = rememberLazyGridState()
    val searchGrid = rememberLazyGridState()
    val collectionGrid = key(hidden, active?.key) { rememberLazyGridState() }
    val openSearch: (() -> Unit)? = if (selected || query != null) null else ({
        searchGrid.requestScrollToItem(0)
        focusOnOpen = true
        viewModel.search(GalleryQuery())
    })
    // Compose dispatches Escape to BackHandler on key down. Handling key up too would pop twice.
    WaifuBackHandler(enabled = previewPosition == null && imageTransition?.visible != false && pointer.quickLook == null && (selected || hidden || query != null || active != null) && !reviewing && !adding && !showAlbums && !showShare && !showLayout && !showFilters && preparation == null &&
        !confirmHidden && !cacheSettings) {
        when {
            selected -> viewModel.clearSelection()
            query != null -> viewModel.search(null)
            active != null -> viewModel.openCollection(null)
            else -> viewModel.setHiddenMode(false)
        }
    }
    var pendingAnchor by remember(hidden, query, active?.key) { mutableStateOf<GalleryAnchor?>(null) }
    val selectedIds = remember(selectedMedia) { selectedMedia.mapTo(linkedSetOf()) { it.id } }
    val haptic = LocalHapticFeedback.current
    val gridState = when {
        previewPosition != null -> rememberLazyGridState(previewPosition.index, previewPosition.offset)
        query != null -> searchGrid
        active != null -> collectionGrid
        hidden -> hiddenGrid
        else -> normalGrid
    }
    val openImage: (ImageFavoriteUi.Base) -> Unit = { image ->
        if (previewPosition == null && isCurrentDestination() &&
            imageTransition?.running != true && imageTransition?.visible != false &&
            viewModel.toDetail(image, state)
        ) {
            onClickGoDetail(GalleryPosition(gridState.firstVisibleItemIndex, gridState.firstVisibleItemScrollOffset))
        }
    }
    val changeQuery: (GalleryQuery?) -> Unit = { new ->
        if (query != new && new != null) searchGrid.requestScrollToItem(0)
        viewModel.search(new)
    }
    val overscroll = rememberGalleryOverscrollEffect(gridState)
    val gridDragged = gridState.interactionSource.collectIsDraggedAsState()
    val today = rememberGalleryToday()
    val zone = TimeZoneContext.System.currentTimeZone()
    val sections = remember(state.items, zone, layout.byMonth) { gallerySections(state.items, zone, layout.byMonth) }
    if (guide != null && previewPosition == null) {
        GuidePause(sections.isEmpty() || gridState.isScrollInProgress)
    }
    val ids = remember(sections) { buildList { sections.forEach { section -> section.images.mapTo(this) { it.id } } } }
    val navigationInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    var selectionHeight by remember { mutableStateOf(0.dp) }
    val bottomPadding = if (selected) maxOf(navigationInset + 76.dp, selectionHeight) else WaifuSpacing.content + navigationInset

    val hiddenBar = if (hidden) 48.dp else 0.dp
    val searchBar = when {
        query == null -> 52.dp
        query?.hasFilters == true -> 120.dp
        else -> 68.dp
    }
    if (desktop && previewPosition == null && pointer.quickLook == null && !reviewing && query == null) {
        GalleryCopyTarget(pointer, selectedMedia)
    }
    val keyboardScope = rememberCoroutineScope()
    val shortcuts = if (previewPosition == null) Modifier.focusRequester(keyboardFocus)
        .onPreviewKeyEvent { key ->
            val command = key.isCtrlPressed || key.isMetaPressed
            if (pointer.quickLook != null || pointer.dragging || showAlbums || adding || showLayout || showFilters || cacheSettings || showShare ||
                reviewing || confirmHidden || preparation != null || pointer.drop != null || pointer.menu != null ||
                key.isAltPressed || key.isShiftPressed) return@onPreviewKeyEvent false
            val photo = pointer.focusedPhoto ?: pointer.hoveredPhoto
            val action: () -> Unit = when {
                desktop && !command && (query == null || selected) && ids.isNotEmpty() &&
                    key.key in listOf(Key.MoveHome, Key.MoveEnd, Key.PageUp, Key.PageDown) -> ({
                        val step = gridState.layoutInfo.visibleItemsInfo.size.coerceAtLeast(1)
                        val last = (gridState.layoutInfo.totalItemsCount - 1).coerceAtLeast(0)
                        val target = when (key.key) {
                            Key.MoveHome -> 0
                            Key.MoveEnd -> last
                            Key.PageUp -> gridState.firstVisibleItemIndex - step
                            else -> gridState.firstVisibleItemIndex + step
                        }
                        keyboardScope.launch { gridState.scrollToItem(target.coerceIn(0, last)) }
                    })
                desktop && !command && key.key == Key.Spacebar && photo != null && photo in ids &&
                    (query == null || selected || pointer.focusedPhoto != null) -> ({ pointer.quickLook = photo })
                desktop && command && key.key == Key.F && openSearch != null -> openSearch
                desktop && command && key.key == Key.A && ids.isNotEmpty() && (query == null || selected) ->
                    ({ viewModel.replaceSelection(ids.toSet()) })
                desktop && command && key.key == Key.I && selected ->
                    ({ viewModel.replaceSelection(invertGallerySelection(ids, selectedIds)) })
                else -> return@onPreviewKeyEvent false
            }
            if (key.type == KeyEventType.KeyUp) action()
            true
        }.then(if (desktop) Modifier.focusable() else Modifier) else Modifier
    BoxWithConstraints(Modifier.fillMaxSize().then(shortcuts).background(MaterialTheme.colorScheme.background)
        .wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = 1440.dp).fillMaxWidth()
        .padding(top = paddingValues.calculateTopPadding() + hiddenBar + searchBar).clipToBounds()
        .graphicsLayer { alpha = if (loading) 1f else contentAlpha.value }) {
        val density = LocalDensity.current
        val contentWidth = with(density) { maxWidth.roundToPx() - 2 * WaifuSpacing.content.roundToPx() }
            .coerceAtLeast(1)
        val spacing = with(density) { WaifuSpacing.small.roundToPx() }
        val automaticColumns = ((contentWidth + spacing) / with(density) { (130.dp + WaifuSpacing.small).roundToPx() })
            .coerceAtLeast(1)
        val capacity = ((contentWidth + spacing) / with(density) { (36.dp + WaifuSpacing.small).roundToPx() }).coerceAtLeast(1)
        val columns = (layout.columns.takeIf { it in 2..6 } ?: automaticColumns).coerceIn(1, capacity)
        val cellWidth = ceil((contentWidth - spacing * (columns - 1)).toDouble() / columns).toInt()
        val headerHeight = with(density) { GalleryDateHeaderHeight.roundToPx() }
        val footerHeight = with(density) { bottomPadding.roundToPx() }
        val viewport = with(density) { maxHeight.roundToPx() }
        val justifiedRows = remember(sections, layout.keepAspectRatio, contentWidth, columns, spacing, density) {
            if (layout.keepAspectRatio) sections.associate { section ->
                section.key to galleryJustifiedRows(section.images, contentWidth,
                    minOf((cellWidth / 0.8f).roundToInt(), with(density) { 280.dp.roundToPx() }),
                    spacing, with(density) { 48.dp.roundToPx() })
            } else null
        }
        val geometry = remember(sections, columns, cellWidth, spacing, headerHeight, footerHeight, viewport, justifiedRows) {
            GalleryScrollGeometry(sections, columns, headerHeight, (cellWidth / 0.8f).roundToInt(),
                spacing, spacing, footerHeight, viewport, justifiedRows)
        }
        if (previewPosition == null && sections.isNotEmpty()) {
            // Column and row indices change on resize. Keep the visible photo across both live
            // resize and Android activity re-creation. A pinch supplies its own precise anchor.
            // Navigation restores the exact grid offset. Only real resizes need a new anchor.
            var lastWidth by rememberSaveable { mutableIntStateOf(contentWidth) }
            var lastColumns by rememberSaveable { mutableIntStateOf(columns) }
            val restoreId = remember(gridState, contentWidth, columns) { viewModel.viewportPhotoId }
            LaunchedEffect(gridState, contentWidth, columns) {
                val resized = contentWidth != lastWidth || columns != lastColumns
                lastWidth = contentWidth
                lastColumns = columns
                if (resized && pendingAnchor == null && restoreId != null) {
                    geometry.target(GalleryAnchor(restoreId, headerHeight))?.let {
                        gridState.requestScrollToItem(it.item, it.offset)
                    }
                }
            }
            LaunchedEffect(gridState, geometry, hidden, active?.key, query) {
                snapshotFlow {
                    val info = gridState.layoutInfo
                    val item = info.visibleItemsInfo.firstOrNull {
                        it.offset.y + it.size.height > headerHeight &&
                            (it.key.toString().startsWith("photo-") || it.key.toString().startsWith("row-"))
                    }
                    if (item == null) null else geometry.firstPhotoInItem(item.index)
                }.collect { id ->
                    if (id != null && hidden == viewModel.hiddenMode.value &&
                        active?.key == viewModel.collections.value.active?.key && query == viewModel.query.value
                    ) viewModel.viewportPhotoId = id
                }
            }
        }
        LaunchedEffect(layout, geometry) {
            pendingAnchor?.let { anchor ->
                geometry.target(anchor)?.let { gridState.requestScrollToItem(it.item, it.offset) }
            }
            pendingAnchor = null
        }
        val returnOffset = headerHeight + spacing
        LaunchedEffect(gridState, imageTransition?.visible, returnToImageId) {
            if (imageTransition?.visible != false && returnToImageId != null) {
                val index = geometry.itemForPhoto(returnToImageId) ?: return@LaunchedEffect
                // Before the first measure even the previously tapped photo looks off-screen.
                val info = snapshotFlow { gridState.layoutInfo }.first { it.totalItemsCount > 0 }
                if (info.visibleItemsInfo.none { it.index == index && it.offset.y + it.size.height > headerHeight }) {
                    gridState.requestScrollToItem(index, -returnOffset)
                }
            }
        }
        val pinnedSection = remember(gridState, geometry) {
            derivedStateOf { geometry.pinnedSection(gridState.firstVisibleItemIndex, gridState.firstVisibleItemScrollOffset) }
        }
        LaunchedEffect(gridState, geometry) {
            var previous: String? = null
            snapshotFlow { pinnedSection.value?.key to gridDragged.value }.collect { (current, dragged) ->
                if (dragged && previous != null && current != null && current != previous) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                previous = current
            }
        }
        val firstVisible = if (guide != null && previewPosition == null) remember(gridState, geometry) {
            derivedStateOf {
                gridState.layoutInfo.visibleItemsInfo.firstNotNullOfOrNull {
                    if (it.offset.y + it.size.height / 2 < headerHeight) null
                    else geometry.firstPhotoInItem(it.index)
                }
            }
        } else null
        val selectSection: (GallerySection) -> Unit = { section ->
            viewModel.selectGroup(section.images.mapTo(mutableSetOf()) { it.id })
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        if (loading) {
            if (showLoading) WaifuLoadingIndicator(Modifier.align(Alignment.Center))
        } else if (sections.isEmpty()) {
            GalleryEmptyContent(state, query, active, hidden, hiddenCount, viewModel, changeQuery,
                onAdd = { adding = true }, onUnlock = { confirmHidden = true }, onCache = { cacheSettings = true })
        } else {
            val previewOpen = reviewing || pointer.quickLook != null
            LazyVerticalGrid(columns = GridCells.Fixed(if (layout.keepAspectRatio) 1 else columns), state = gridState, overscrollEffect = overscroll,
                modifier = Modifier.fillMaxSize()
                    .galleryPinch { center, scale ->
                        val next = pinchColumns(columns, capacity, scale) ?: return@galleryPinch false
                        val inset = with(density) { WaifuSpacing.content.toPx() }
                        pendingAnchor = gridState.layoutInfo.pinchAnchor(
                            center - Offset(inset, overscroll.displacement), geometry
                        )
                        overscroll.reset()
                        viewModel.setLayout(layout.copy(columns = next))
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        true
                    }
                    .galleryMouse(gridState, pointer, ids, selectedIds, collections,
                        onSelect = { viewModel.replaceSelection(it) },
                        rowPhoto = if (layout.keepAspectRatio) geometry::photoAt else null,
                        obscuredTop = { if (pinnedSection.value != null) headerHeight.toFloat() else 0f })
                    .gallerySelectionGesture(gridState, ids, selectedIds, selected,
                        onSelection = { viewModel.replaceSelection(it, keepMode = true) },
                        onFinish = viewModel::finishSelectionGesture,
                        onPreview = { heldPhoto = it },
                        viewportTranslationY = { overscroll.displacement },
                        obscuredTop = { if (pinnedSection.value != null) headerHeight.toFloat() else 0f },
                        rowPhotoAt = if (layout.keepAspectRatio) geometry::photoAt else null),
                horizontalArrangement = Arrangement.spacedBy(WaifuSpacing.small),
                verticalArrangement = Arrangement.spacedBy(WaifuSpacing.small),
                contentPadding = PaddingValues(start = WaifuSpacing.content, end = WaifuSpacing.content,
                    top = WaifuSpacing.small, bottom = bottomPadding)) {
                sections.forEach { section ->
                    item(key = "date-${section.key}", contentType = "date", span = { GridItemSpan(maxLineSpan) }) {
                        GalleryDateHeader(
                            label = if (layout.byMonth) galleryMonthLabel(section.date, today) else galleryDateLabel(section.date, today),
                            count = section.images.size,
                            selectedCount = section.selectedCount(selectedIds),
                            onSelectGroup = { selectSection(section) },
                            onSearch = if (section === sections.first() && pinnedSection.value == null) openSearch else null,
                            onLayout = if (section === sections.first() && pinnedSection.value == null) ({ showLayout = true }) else null)
                    }
                    galleryPhotos(section, justifiedRows?.getValue(section.key)) { image, frame ->
                        GalleryPhoto(viewModel, image, selected, image.id in selectedIds, pointer, previewOpen,
                            imageTransition, openImage, frame.guideTarget(Tip.Select, image.id == firstVisible?.value),
                            preserveAspectRatio = justifiedRows != null)
                    }
                }
            }
            if (previewPosition == null && (pointer.menu != null || pointer.drop != null)) {
                Box(Modifier.align(Alignment.TopStart)) {
                    GalleryPointerActions(pointer, selectedIds, viewModel::selection, onOpen = { id ->
                        (state.items.firstOrNull { it.id == id } as? ImageFavoriteUi.Base)?.let(openImage)
                    }, onAlbums = { id ->
                        if (id !in selectedIds) viewModel.replaceSelection(setOf(id))
                        showAlbums = true
                    }, onApplied = viewModel::clearSelection)
                }
            }
            GalleryScrollOverlay(pinnedSection, layout.byMonth, today, selectedIds, selectSection,
                onLayout = { showLayout = true }, onSearch = openSearch,
                gridState, geometry, bottomPadding, overscroll)
        }
        if (confirmHidden) ProtectedAlertDialog(hiddenCount,
            onSubmit = { confirmHidden = false; viewModel.setHiddenMode(true) },
            onDismiss = { confirmHidden = false })
        if (cacheSettings) CacheSettingsSheet { cacheSettings = false }
        heldPhoto?.let { id ->
            val photo = state.items.firstOrNull { it.id == id } as? ImageFavoriteUi.Base
            if (photo != null) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = .70f))
                    .safeDrawingPadding().padding(24.dp), contentAlignment = Alignment.Center) {
                    AsyncImage(rememberGalleryImageRequest(photo, GalleryDecode.Preview),
                        galleryImageDescription(photo), Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                }
            }
        }
        pointer.quickLook?.let { id ->
            val photos = remember(sections) { sections.flatMap { it.images } }
            val index = photos.indexOfFirst { it.id == id }
            if (index >= 0) key(id) {
                SelectionViewer(photos, index, onRemove = null) { pointer.quickLook = null }
            } else LaunchedEffect(id) { pointer.quickLook = null }
        }
        if (showLayout) GalleryLayoutSheet(layout, hiddenCount, hidden,
            onHidden = { if (hidden) viewModel.setHiddenMode(false) else confirmHidden = true },
            onCache = { cacheSettings = true }, onApply = { choice ->
            if (choice != layout) {
                pendingAnchor = gridState.layoutInfo.visibleItemsInfo.firstOrNull {
                    it.key.toString().startsWith("photo-") || it.key.toString().startsWith("row-")
                }?.let { info -> info.key.toString().removePrefix("photo-").toIntOrNull()
                    ?: geometry.firstPhotoInItem(info.index) }?.let { GalleryAnchor(it, headerHeight) }
                overscroll.reset()
                viewModel.setLayout(choice)
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }, onDismiss = { showLayout = false })
        SelectionSheet(modifier = Modifier.align(Alignment.BottomCenter), selectedMedia = selectedMedia,
            selectionState = selected, preparing = preparation != null,
            shareImages = {
                if (selectedMedia.size == 1) showShare = true
                else viewModel.shareImages()
            }, shareOriginal = viewModel::shareImages, shareLink = viewModel::shareImageLink,
            saveImages = viewModel::saveImages, onAlbums = { showAlbums = true },
            inAlbum = active?.album != null,
            deleteImages = { if (active?.album != null) viewModel.removeFromAlbum(selectedMedia) else viewModel.delete() },
            onHeightChanged = { selectionHeight = it; onBottomOverlayHeightChanged(it) })
        if (showShare) WaifuImageShareSheet(
            onDismiss = { showShare = false },
            onShareImage = viewModel::shareImages,
            onShareLink = viewModel::shareImageLink
        )
        preparation?.let { batch ->
            val progress by batch.progress.collectAsState()
            if (progress.failed > 0) {
                WaifuDialog(title = stringResource(Res.string.gallery_incomplete),
                    message = stringResource(Res.string.gallery_failed_count, progress.failed, progress.total),
                    confirmLabel = stringResource(Res.string.gallery_retry_failed), dismissLabel = stringResource(Res.string.close),
                    onConfirm = batch::retryFailed, onDismiss = viewModel::cancelSharePreparation)
            } else WaifuImagePreparationDialog(saving = progress.saving, onCancel = viewModel::cancelSharePreparation,
                fraction = if (progress.total > 1) progress.completed.toFloat() / progress.total else null,
                details = stringResource(Res.string.gallery_progress, progress.completed, progress.total, progress.bytes.sizeLabel()))
        }
    }
    if (adding) active?.album?.let { album ->
        AlbumFavoritesSheet(collections, album) { adding = false }
    }
    if (showAlbums) {
        AlbumSheet(selection = selectedMedia.mapNotNull { it.member() }.toSet(),
            onApplied = { showAlbums = false; viewModel.clearSelection() }, onDismiss = { showAlbums = false })
    }
    // Reuse the toolbar slot on phones and the collection slot on wide windows.
    // These are overlays, so starting a selection never relays out the grid's top edge.
    if (selected && !(wide && pointer.dragging && query == null)) {
        SelectionHeader(
            count = selectedMedia.size,
            allSelected = ids.isNotEmpty() && ids.size == selectedIds.size,
            onClear = viewModel::clearSelection,
            onToggleAll = { viewModel.selectGroup(ids.toSet()) },
            onReview = { reviewing = true },
            modifier = Modifier.fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally)
                .widthIn(max = 720.dp).fillMaxWidth()
                .padding(top = if (wide) paddingValues.calculateTopPadding() + hiddenBar
                    else WindowInsets.statusBars.asPaddingValues().calculateTopPadding())
                .height(if (wide) searchBar else 56.dp)
        )
        if (reviewing && selectedMedia.isNotEmpty()) {
            SelectionPreview(selectedMedia, onInvert = {
                viewModel.replaceSelection(invertGallerySelection(ids, selectedIds))
            }, onRemove = { id ->
                if (viewModel.selectedPhotoState().any { it.id == id }) viewModel.selection(id)
            }, onDismiss = { reviewing = false })
        }
    }
    if (query == null && (!wide || !selected || pointer.dragging)) {
        CollectionBar(collections, pointer, onAdd = { adding = true }, onOpen = viewModel::openCollection, onAlbums = { showAlbums = true },
            modifier = Modifier.fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally)
                .widthIn(max = 1440.dp).fillMaxWidth()
                .padding(top = paddingValues.calculateTopPadding() + hiddenBar).height(searchBar))
    }
    if (!wide || !selected) query?.let { current ->
        GallerySearchBar(current, ids.size, focusOnOpen, changeQuery, onFilter = { showFilters = true },
            modifier = Modifier.fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally)
                .widthIn(max = 1440.dp).fillMaxWidth()
                .padding(top = paddingValues.calculateTopPadding() + hiddenBar).height(searchBar))
        if (showFilters) GalleryFiltersSheet(current, changeQuery, onDismiss = { showFilters = false })
    }
    if (hidden) {
        WaifuTextButton(onClick = { viewModel.setHiddenMode(false) },
            modifier = Modifier.fillMaxWidth().padding(top = paddingValues.calculateTopPadding()).height(hiddenBar)) {
            Text(stringResource(Res.string.gallery_leave_hidden))
        }
    }
}


@Composable
private fun GalleryCopyTarget(pointer: GalleryPointer, selected: List<ImageFavoriteUi>) {
    val transfer = LocalDesktopTransfer.current ?: return
    val image = if (selected.isNotEmpty()) selected.singleOrNull()
        else pointer.focusedImage ?: pointer.hoveredImage
    if (image is ImageFavoriteUi.Base) DisposableEffect(transfer, image.imageUrl) {
        val release = transfer.activate(image.imageUrl)
        onDispose(release)
    }
}
