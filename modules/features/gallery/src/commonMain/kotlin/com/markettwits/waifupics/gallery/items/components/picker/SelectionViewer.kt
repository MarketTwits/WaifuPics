package com.markettwits.waifupics.gallery.items.components.picker

import com.markettwits.image_action.api.OriginalRequests
import com.markettwits.core_ui.components.image.DesktopArtworkState
import com.markettwits.core_ui.components.image.ArtworkScaleMenu
import com.markettwits.core_ui.components.image.artworkBackdrop
import com.markettwits.core_ui.components.image.handleArtworkZoom
import com.markettwits.core_ui.components.design.LocalDesktopShortcuts
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.*
import androidx.compose.ui.unit.dp
import com.markettwits.core_ui.components.design.LocalFullScreenDialog
import com.markettwits.core_ui.components.image.dismissImage
import com.markettwits.core_ui.components.image.rememberImageDismissState
import com.markettwits.core_ui.components.zoomable.rememberZoomState
import com.markettwits.waifupics.gallery.item.components.image.ZoomablePagerImage
import com.markettwits.waifupics.gallery.items.model.ImageFavoriteUi
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import waifupics.modules.features.gallery.generated.resources.*

/** Only selection can change here. Never navigate the underlying album or delete a favorite. */
@Composable
internal fun SelectionViewer(
    images: List<ImageFavoriteUi>, initialPage: Int, onRemove: ((Int) -> Unit)?, onBack: () -> Unit
) {
    if (images.isEmpty()) return
    val artwork = if (LocalDesktopShortcuts.current) remember { DesktopArtworkState() } else null
    val pages by rememberUpdatedState(images)
    val pager = rememberPagerState(initialPage.coerceIn(images.indices)) { pages.size }
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    val page = pager.currentPage.coerceIn(images.indices)
    val current = images[page]
    val swipe = rememberImageDismissState()
    val ready = !pager.isScrollInProgress && !swipe.moving
    fun move(step: Int) {
        val target = page + step
        if (ready && target in pages.indices) scope.launch { pager.animateScrollToPage(target) }
    }
    LocalFullScreenDialog.current(onBack) {
        LaunchedEffect(Unit) { focus.requestFocus() }
        val backdrop = if (artwork != null) Modifier.artworkBackdrop(current.metadata?.colorPalette)
            else Modifier.background(MaterialTheme.colorScheme.surface)
        Column(Modifier.fillMaxSize().then(backdrop).safeDrawingPadding()
            .focusRequester(focus).onPreviewKeyEvent {
                if (it.isAltPressed || it.isCtrlPressed || it.isMetaPressed) false
                else if (it.type != KeyEventType.KeyUp) {
                    artwork != null && (it.key == Key.DirectionLeft || it.key == Key.DirectionRight ||
                        (onRemove == null && it.key == Key.Spacebar))
                } else when (it.key) {
                    Key.DirectionLeft -> { move(-1); true }
                    Key.DirectionRight -> { move(1); true }
                    Key.Spacebar -> if (onRemove == null) { onBack(); true } else false
                    else -> artwork?.handleArtworkZoom(it.key, scope) == true
                }
            }.focusable()) {
            Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(Res.string.gallery_selection_grid))
                }
                Text(stringResource(Res.string.gallery_viewer_position, page + 1, images.size),
                    style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (artwork != null) ArtworkScaleMenu(artwork)
            }
            HorizontalPager(pager, Modifier.fillMaxWidth().weight(1f), beyondViewportPageCount = OriginalRequests.prefetch.collectAsState().value.neighbours,
                key = { pages.getOrNull(it)?.id ?: "removed-$it" }) { index ->
                val image = pages.getOrNull(index) ?: return@HorizontalPager
                val active = page == index
                val zoom = rememberZoomState(maxScale = if (artwork == null) 8f else 25f)
                val drag = if (active) Modifier.dismissImage(swipe, zoom.scale <= 1.01f, onBack) else Modifier
                ZoomablePagerImage(image, zoom, uiEnabled = true, active = active,
                    original = index == pager.settledPage, resetZoom = !active && !pager.isScrollInProgress,
                    dismissing = active && swipe.moving, gesture = drag, imageTransition = null,
                    desktopArtwork = artwork, onItemClick = {})
            }
            Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { move(-1) }, enabled = ready && page > 0) {
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, stringResource(Res.string.gallery_previous))
                }
                if (onRemove != null) FilledTonalButton(enabled = ready, onClick = {
                    if (pages.getOrNull(page)?.id == current.id) {
                        pager.requestScrollToPage(page.coerceAtMost((pages.size - 2).coerceAtLeast(0)))
                        onRemove(current.id)
                    }
                }) {
                    Icon(Icons.Outlined.RemoveCircleOutline, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(Res.string.gallery_deselect_one))
                }
                IconButton(onClick = { move(1) }, enabled = ready && page < images.lastIndex) {
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, stringResource(Res.string.gallery_next))
                }
            }
        }
    }
}
