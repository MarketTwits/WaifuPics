package com.markettwits.waifupics.random.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.markettwits.core_ui.components.design.WaifuBackHandler
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.*
import androidx.compose.ui.unit.dp
import com.markettwits.core_ui.components.design.WaifuHint
import com.markettwits.core_ui.components.design.WaifuShareAnchor
import com.markettwits.core_ui.components.image.ArtworkScaleMenu
import com.markettwits.core_ui.components.image.DesktopArtworkState
import com.markettwits.core_ui.components.image.artworkBackdrop
import com.markettwits.core_ui.components.image.handleArtworkZoom
import com.markettwits.waifupics.filter.viewmodel.AgeRatingFilterViewModel
import com.markettwits.waifupics.random.components.bottom_info.ImageInformationContent
import com.markettwits.waifupics.random.components.image_state.ImageState
import com.markettwits.waifupics.random.model.RandomImageState
import com.markettwits.waifupics.random.viewmodel.ImageViewModel
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import waifupics.modules.features.random.image.generated.resources.*

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun DesktopFeed(
    artwork: DesktopArtworkState, model: ImageViewModel, filters: AgeRatingFilterViewModel,
    pager: PagerState, image: RandomImageState.Success?, loaded: ImageState.Success?,
    ready: Boolean, favorite: Boolean, loadingNext: Boolean, focusMode: Boolean,
    onFocusMode: (Boolean) -> Unit, wide: Boolean, modal: Boolean, onShare: () -> Unit,
    onInfo: () -> Unit, content: @Composable (onDetails: () -> Unit) -> Unit
) {
    var info by remember { mutableStateOf(false) }
    val filter by filters.state().collectAsState()
    val focus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    val blocked = modal || filter.isOpened
    val details = info && wide && !focusMode && image != null
    val toggleInfo = { if (wide && !focusMode) info = !info else onInfo() }
    LaunchedEffect(blocked, focusMode) { if (!blocked) focus.requestFocus() }
    WaifuBackHandler(enabled = !blocked && (focusMode || details)) {
        if (focusMode) onFocusMode(false) else info = false
    }
    BoxWithConstraints(Modifier.fillMaxSize().artworkBackdrop(image?.colorPalette)
        .focusRequester(focus).onPreviewKeyEvent { key ->
            if (blocked || !ready || key.isCtrlPressed || key.isMetaPressed || key.isAltPressed)
                return@onPreviewKeyEvent false
            if (key.type != KeyEventType.KeyUp) return@onPreviewKeyEvent when (key.key) {
                Key.DirectionLeft, Key.DirectionRight, Key.DirectionUp, Key.DirectionDown -> true
                else -> false
            }
            when (key.key) {
                Key.DirectionLeft, Key.DirectionUp -> {
                    if (pager.currentPage > 0) scope.launch { pager.animateScrollToPage(pager.currentPage - 1) }
                }
                Key.DirectionRight, Key.DirectionDown -> if (!loadingNext) model.fetchRandomImage()
                Key.I -> if (image != null) toggleInfo()
                Key.H -> if (image != null) onFocusMode(!focusMode)
                else -> return@onPreviewKeyEvent artwork.handleArtworkZoom(key.key, scope)
            }
            true
        }.onKeyEvent { key ->
            if (!blocked && ready && loaded != null && !key.isCtrlPressed && !key.isMetaPressed &&
                !key.isAltPressed && (key.key == Key.Spacebar || key.key == Key.Enter)) {
                if (key.type == KeyEventType.KeyUp) onFocusMode(!focusMode)
                true
            } else false
        }.focusable()) {
        val panelWidth = (maxWidth * .34f).coerceIn(280.dp, 360.dp)
        val compact = maxHeight < 480.dp || maxWidth < 430.dp
        val inset = if (wide || focusMode || maxWidth >= 350.dp) 0.dp else 56.dp
        Row(Modifier.fillMaxSize()) {
            BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
                val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
                val labels = maxWidth >= 520.dp * fontScale
                val nextLabelVisible = maxWidth >= 320.dp * fontScale
                val showTitles = wide && maxWidth >= 420.dp * fontScale
                Column(Modifier.fillMaxSize().padding(top = inset), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (!focusMode) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(if (compact) 48.dp else 66.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            if (showTitles) Text("Home", Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleLarge)
                            Spacer(Modifier.weight(1f))
                            ArtworkScaleMenu(artwork)
                            val label = stringResource(Res.string.image_information)
                            WaifuHint(label) {
                                TextButton(onClick = toggleInfo, enabled = image != null && ready) {
                                    Icon(Icons.Outlined.Info, label, Modifier.size(20.dp))
                                    if (showTitles) {
                                        Spacer(Modifier.width(6.dp))
                                        Text("Info")
                                    }
                                }
                            }
                            WaifuHint("Only image (H)") {
                                IconButton(onClick = { onFocusMode(true) }, enabled = loaded != null && ready) {
                                    Icon(Icons.Outlined.Fullscreen, "Only image")
                                }
                            }
                        }
                    }
                    Box(Modifier.weight(1f).fillMaxWidth().padding(
                        horizontal = if (focusMode) 0.dp else 12.dp), contentAlignment = Alignment.Center) {
                        content(toggleInfo)
                    }
                    if (!focusMode) {
                        Row(Modifier.horizontalScroll(rememberScrollState()).padding(
                            start = 8.dp, end = 8.dp, top = 4.dp, bottom = if (compact) 4.dp else 12.dp)) {
                            FeedToolbar(model, filters, ready, loaded != null, favorite, loadingNext,
                                labels, nextLabelVisible, onShare)
                        }
                    }
                }
                if (focusMode) Surface(Modifier.align(Alignment.TopEnd).padding(12.dp),
                    shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surface.copy(alpha = .92f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ArtworkScaleMenu(artwork)
                        IconButton({ onFocusMode(false) }) { Icon(Icons.Outlined.FullscreenExit, "Exit (Esc)") }
                    }
                }
            }
            AnimatedVisibility(details) {
                Surface(Modifier.width(panelWidth).fillMaxHeight()) {
                    Column {
                        Row(Modifier.fillMaxWidth().height(64.dp).padding(start = 20.dp, end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(Res.string.image_information), Modifier.weight(1f),
                                style = MaterialTheme.typography.titleMedium)
                            IconButton({ info = false }) { Icon(Icons.Outlined.Close, "Close") }
                        }
                        if (image != null) key(image.id, image.imageUrl) { ImageInformationContent(image, loaded, Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun FeedToolbar(model: ImageViewModel, filters: AgeRatingFilterViewModel, ready: Boolean,
    loaded: Boolean, favorite: Boolean, loading: Boolean, labels: Boolean, nextLabelVisible: Boolean, onShare: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val favoriteLabel = stringResource(if (favorite) Res.string.remove_favorite else Res.string.add_favorite)
    val share = stringResource(Res.string.share_image)
    val filter = stringResource(Res.string.age_rating_filters)
    val next = stringResource(Res.string.next_image)
    val nextLabel = if (loading) stringResource(Res.string.loading_more_images) else next
    HorizontalFloatingToolbar(expanded = true, contentPadding = PaddingValues(horizontal = 8.dp),
        colors = FloatingToolbarDefaults.standardFloatingToolbarColors(
            toolbarContainerColor = colors.surfaceContainerHigh,
            toolbarContentColor = colors.onSurfaceVariant),
        expandedShadowElevation = 3.dp) {
        FeedAction(if (favorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
            favoriteLabel, if (labels) stringResource(if (favorite) Res.string.favorited else Res.string.favorite) else null,
            enabled = ready && loaded, active = favorite, onClick = model::onClickAddToFavorite)
        WaifuHint(nextLabel) {
            Button(model::fetchRandomImage, enabled = ready && !loading,
                modifier = (if (nextLabelVisible) Modifier.heightIn(min = 48.dp) else Modifier.size(48.dp))
                    .semantics { contentDescription = nextLabel },
                contentPadding = if (nextLabelVisible) PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                    else PaddingValues(0.dp)) {
                if (loading) CircularProgressIndicator(Modifier.size(18.dp), color = LocalContentColor.current, strokeWidth = 2.dp)
                else Icon(Icons.AutoMirrored.Filled.ArrowForward, null, Modifier.size(if (nextLabelVisible) 18.dp else 22.dp))
                if (nextLabelVisible) {
                    Spacer(Modifier.width(8.dp))
                    Text(next, Modifier.clearAndSetSemantics {})
                }
            }
        }
        WaifuShareAnchor(ready && loaded, onShare, model::onClickShareImage, model::onClickShareLink) { anchor, click, hasMenu ->
            FeedAction(Icons.Outlined.Share, share, if (labels) stringResource(Res.string.share) else null,
                enabled = ready && loaded, modifier = anchor, hasMenu = hasMenu, onClick = click)
        }
        FeedAction(Icons.Outlined.FilterList, filter, if (labels) stringResource(Res.string.filter) else null,
            enabled = ready, onClick = filters::toggle)
    }
}

@Composable
private fun FeedAction(icon: ImageVector, description: String, label: String?, enabled: Boolean,
    modifier: Modifier = Modifier, active: Boolean = false, hasMenu: Boolean = false, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    WaifuHint(description) {
        TextButton(onClick, modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .semantics { contentDescription = description },
            enabled = enabled,
            contentPadding = PaddingValues(horizontal = if (label == null) 0.dp else 12.dp),
            colors = ButtonDefaults.textButtonColors(
                contentColor = if (active) colors.primary else colors.onSurfaceVariant)) {
            Icon(icon, null, Modifier.size(if (label == null) 24.dp else 20.dp))
            if (label != null) {
                Spacer(Modifier.width(8.dp))
                Text(label, Modifier.clearAndSetSemantics {})
                if (hasMenu) {
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.Outlined.KeyboardArrowDown, null, Modifier.size(16.dp))
                }
            }
        }
    }
}
