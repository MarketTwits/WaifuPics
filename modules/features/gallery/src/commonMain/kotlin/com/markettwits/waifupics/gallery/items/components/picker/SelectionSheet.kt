package com.markettwits.waifupics.gallery.items.components.picker

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import com.markettwits.core_ui.components.design.WaifuTextButton
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import com.markettwits.core_ui.components.design.WaifuHint
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.markettwits.core_ui.components.design.WaifuSheet
import com.markettwits.core_ui.provider.ApplicationViewModel
import com.markettwits.image_action.api.OriginalCache
import com.markettwits.waifupics.gallery.items.components.sizeLabel
import com.markettwits.waifupics.gallery.common.GalleryActionBar
import com.markettwits.waifupics.gallery.common.rememberGalleryImageRequest
import com.markettwits.waifupics.gallery.items.model.ImageFavoriteUi
import org.jetbrains.compose.resources.stringResource
import waifupics.modules.features.gallery.generated.resources.*

@Composable
internal fun SelectionHeader(
    count: Int,
    allSelected: Boolean,
    onClear: () -> Unit,
    onToggleAll: () -> Unit,
    onReview: () -> Unit,
    modifier: Modifier = Modifier
) {
    val label = stringResource(Res.string.selected_count, count)
    val review = stringResource(Res.string.gallery_review)
    Row(modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        val close = stringResource(Res.string.close)
        WaifuHint(close) {
            IconButton(onClick = onClear) { Icon(Icons.Outlined.Close, close) }
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            FilledTonalButton(
                enabled = count > 0,
                onClick = onReview,
                modifier = Modifier.semantics {
                    liveRegion = LiveRegionMode.Polite
                    contentDescription = "$review, $label"
                },
                contentPadding = PaddingValues(horizontal = 14.dp)
            ) {
                Text(label, modifier = Modifier.clearAndSetSemantics {}, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelLargeEmphasized)
                Spacer(Modifier.width(6.dp))
                Icon(Icons.Outlined.ExpandMore, null, Modifier.size(20.dp))
            }
        }
        val toggle = stringResource(if (allSelected) Res.string.gallery_deselect_all else Res.string.gallery_select_all)
        WaifuHint(toggle) {
            IconButton(onClick = onToggleAll) {
                Icon(if (allSelected) Icons.Outlined.Deselect else Icons.Outlined.SelectAll, toggle)
            }
        }
    }
}

/** Review uses the live selection. Closing it must not reset the underlying grid or the query. */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun SelectionPreview(
    images: List<ImageFavoriteUi>,
    onRemove: (Int) -> Unit,
    onInvert: () -> Unit,
    onDismiss: () -> Unit
) {
    val grid = rememberLazyGridState()
    var start by remember { mutableStateOf<Int?>(null) }
    val page = start
    if (page != null) {
        SelectionViewer(images, page, onRemove) { start = null }
        return
    }
    WaifuSheet(title = stringResource(Res.string.selected_count, images.size), onDismissRequest = onDismiss) { dismiss ->
        val cache = ApplicationViewModel<OriginalCache>()
        val bytes = remember(images) { mutableStateOf<Long?>(null) }
        LaunchedEffect(cache, images) {
            bytes.value = cache.cachedBytes(images.asSequence().map { it.imageUrl })
        }
        FlowRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            WaifuTextButton(onClick = onInvert) {
                Icon(Icons.Outlined.SwapHoriz, null, Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(Res.string.gallery_invert))
            }
            bytes.value?.let {
                Text(it.sizeLabel(), Modifier.align(Alignment.CenterVertically),
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        LazyVerticalGrid(
            state = grid,
            columns = GridCells.Adaptive(104.dp),
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(images, key = { _, image -> image.id }) { index, image ->
                Box(Modifier.animateItem().aspectRatio(0.8f).clip(MaterialTheme.shapes.medium)) {
                    AsyncImage(
                        model = rememberGalleryImageRequest(image),
                        contentDescription = stringResource(Res.string.gallery_review_open, index + 1, images.size),
                        contentScale = ContentScale.Inside,
                        modifier = Modifier.fillMaxSize().clickable { start = index }
                    )
                    FilledIconButton(
                        onClick = {
                            onRemove(image.id)
                            if (images.size == 1) dismiss()
                        },
                        modifier = Modifier.align(Alignment.TopEnd),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.inverseSurface,
                            contentColor = MaterialTheme.colorScheme.inverseOnSurface
                        )
                    ) {
                        Icon(Icons.Outlined.Close, stringResource(Res.string.gallery_review_item, index + 1),
                            Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
internal fun SelectionSheet(
    modifier: Modifier = Modifier,
    selectedMedia: List<ImageFavoriteUi>,
    onAlbums: () -> Unit,
    inAlbum: Boolean,
    selectionState: Boolean,
    preparing: Boolean,
    shareImages: () -> Unit,
    shareOriginal: () -> Unit,
    shareLink: () -> Unit,
    saveImages: () -> Unit,
    deleteImages: () -> Unit,
    onHeightChanged: (Dp) -> Unit = {}
) {
    val density = LocalDensity.current
    val motion = MaterialTheme.motionScheme
    var height by remember { mutableStateOf(0.dp) }
    LaunchedEffect(selectionState, height) { onHeightChanged(if (selectionState) height else 0.dp) }
    AnimatedVisibility(
        visible = selectionState,
        modifier = modifier.onSizeChanged { height = with(density) { it.height.toDp() } },
        enter = fadeIn(motion.fastEffectsSpec()) + slideInVertically(motion.defaultSpatialSpec()) { it },
        exit = fadeOut(motion.fastEffectsSpec()) + slideOutVertically(motion.fastSpatialSpec()) { it }
    ) {
        GalleryActionBar(
            enabled = selectionState && !preparing && selectedMedia.isNotEmpty(),
            inAlbum = inAlbum,
            onShareImage = shareOriginal, onShareLink = shareLink.takeIf { selectedMedia.size == 1 },
            onShare = shareImages, onSave = saveImages, onAlbums = onAlbums, onDelete = deleteImages,
            modifier = Modifier.navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }
}
