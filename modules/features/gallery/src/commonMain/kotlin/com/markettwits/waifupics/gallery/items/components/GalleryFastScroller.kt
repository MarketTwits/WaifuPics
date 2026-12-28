package com.markettwits.waifupics.gallery.items.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.markettwits.theme.components.WaifuSize
import com.markettwits.theme.components.WaifuSpacing
import com.markettwits.waifupics.gallery.items.model.GalleryScrollGeometry
import com.markettwits.waifupics.gallery.items.model.GallerySection
import com.markettwits.waifupics.gallery.items.model.galleryScrollbarThumb
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.collectLatest
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.stringResource
import waifupics.modules.features.gallery.generated.resources.*

private class ScrollbarRequest(val geometry: GalleryScrollGeometry, val progress: Float)

/** Paint and pointer input use one fixed rail; moving dates never move the thumb. */
@Composable
internal fun GalleryFastScroller(state: LazyGridState, geometry: GalleryScrollGeometry,
    modifier: Modifier = Modifier, overscroll: GalleryOverscrollEffect? = null, pinnedHeaderHeight: Dp = 0.dp) {
    if (geometry.maxOffset <= 0) return
    val actualProgress by remember(state, geometry) {
        derivedStateOf {
            when {
                !state.canScrollBackward -> 0f
                !state.canScrollForward -> 1f
                else -> (geometry.offsetOf(state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset)
                    .toFloat() / geometry.maxOffset).coerceIn(0f, 1f)
            }
        }
    }
    var dragging by remember { mutableStateOf(false) }
    var dragProgress by remember { mutableFloatStateOf(0f) }
    var request by remember { mutableStateOf<ScrollbarRequest?>(null) }
    LaunchedEffect(state, geometry) {
        snapshotFlow { request }.collectLatest { command ->
            if (command != null) {
                try {
                    if (command.geometry === geometry) {
                        val target = geometry.target(command.progress)
                        state.scrollToItem(target.item, target.offset)
                    }
                } finally {
                    // A grid gesture may interrupt scrolling, but must not leave a stale thumb.
                    // A completed/cancelled old command must not clear a more recent drag position.
                    if (request === command) request = null
                }
            }
        }
    }
    val progressState = remember(state, geometry) {
        derivedStateOf {
            if (dragging) dragProgress else request?.takeIf { it.geometry === geometry }?.progress ?: actualProgress
        }
    }
    // Read the moving thumb in placement, draw and semantics. Normal flings should only
    // recompose this host when the period changes, not for each pixel of scrolling.
    val date by remember(progressState) { derivedStateOf { geometry.sectionAt(progressState.value)?.date } }
    val period = galleryPeriodLabel(date)
    val description = stringResource(Res.string.gallery_fast_scroll)
    val thumbWidth by animateDpAsState(if (dragging) 10.dp else 6.dp, label = "Gallery scroll handle width")
    val haptic = LocalHapticFeedback.current
    val seek: (Float) -> Unit = { value ->
        if (value.isFinite()) {
            val progress = value.coerceIn(0f, 1f)
            val previous = if (dragging) dragProgress else
                request?.takeIf { it.geometry === geometry }?.progress ?: actualProgress
            if (geometry.sectionAt(previous)?.key != geometry.sectionAt(progress)?.key) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            dragProgress = progress
            request = ScrollbarRequest(geometry, progress)
        }
    }
    BoxWithConstraints(modifier.fillMaxWidth().shareScrollbarPointerInput()) {
        val density = LocalDensity.current
        val trackHeight = with(density) { maxHeight.toPx() }
        val hitSize = with(density) { WaifuSize.touchTarget.toPx() }
        val viewport by remember(state) {
            derivedStateOf { state.layoutInfo.viewportSize.height.toFloat() }
        }
        if (viewport <= 0f || trackHeight < hitSize) return@BoxWithConstraints
        val restLength = with(density) { 36.dp.toPx() }
        val minimum = with(density) { 18.dp.toPx() }
        val touchInset = with(density) { WaifuSpacing.content.toPx() }
        val dateSlop = with(density) { 4.dp.toPx() }
        val pinnedHeight by rememberUpdatedState(with(density) { pinnedHeaderHeight.toPx() })
        val latestSeek by rememberUpdatedState(seek)
        val latestOverscroll by rememberUpdatedState(overscroll)
        val thumb by remember(progressState, trackHeight, viewport, density) {
            derivedStateOf {
                galleryScrollbarThumb(trackHeight, viewport, geometry.maxOffset.toFloat(), progressState.value,
                    if (dragging) 0f else latestOverscroll?.displacement ?: 0f, restLength, minimum)
            }
        }
        // The 48 dp touch target is always larger than the visual thumb (18–36 dp).
        fun hitTop() = (thumb.center - hitSize / 2f).coerceIn(0f, trackHeight - hitSize)
        fun overHeader(y: Float): Boolean {
            if (pinnedHeight > 0f && y <= pinnedHeight + dateSlop) return true
            val info = state.layoutInfo
            val displacement = latestOverscroll?.displacement ?: 0f
            return info.visibleItemsInfo.any { item ->
                if (!item.key.toString().startsWith("date-")) return@any false
                val top = item.offset.y - info.viewportStartOffset - info.beforeContentPadding + displacement
                y in (top - dateSlop)..(top + item.size.height + dateSlop)
            }
        }
        val color = MaterialTheme.colorScheme.primary.copy(alpha = if (dragging) 1f else 0.65f)

        if (dragging) {
            Surface(Modifier.align(Alignment.TopEnd).padding(end = 52.dp)
                .offset { IntOffset(0, hitTop().roundToInt()) }, shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface, shadowElevation = 2.dp) {
                Text(period, Modifier.padding(horizontal = WaifuSpacing.item, vertical = WaifuSpacing.small),
                    style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }
        }
        // Semantics follow the enlarged thumb, rather than describing the entire track as a button.
        Box(Modifier.align(Alignment.TopEnd).offset { IntOffset(0, hitTop().roundToInt()) }
            .size(WaifuSize.touchTarget).semantics {
                contentDescription = description
                stateDescription = period
                progressBarRangeInfo = ProgressBarRangeInfo(progressState.value, 0f..1f)
                setProgress { overscroll?.reset(); seek(it); true }
            })
        Canvas(Modifier.align(Alignment.TopEnd).width(WaifuSize.touchTarget).fillMaxHeight()
            .scrollbarPointerInput(Triple(progressState, trackHeight, density)) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    if (down.isConsumed || down.position.y !in hitTop()..(hitTop() + hitSize)) {
                        return@awaitEachGesture
                    }
                    // The outer rail owns its thumb; the inner part lets date controls receive the tap.
                    if (down.position.x < size.width - touchInset && overHeader(down.position.y)) return@awaitEachGesture
                    val startY = down.position.y
                    val startProgress = progressState.value
                    val dragThumb = galleryScrollbarThumb(trackHeight, viewport, geometry.maxOffset.toFloat(),
                        startProgress, 0f, restLength, minimum)
                    latestOverscroll?.reset()
                    down.consume()
                    dragProgress = startProgress
                    dragging = true
                    // Hold any existing grid fling without moving the thumb away from the finger.
                    latestSeek(startProgress)
                    try {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.changes.count { it.pressed } > 1) break
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            latestSeek(dragThumb.progressAfterDrag(startProgress, change.position.y - startY))
                            change.consume()
                            if (!change.pressed) break
                        }
                    } finally {
                        dragging = false
                    }
                }
            }) {
            val width = thumbWidth.toPx()
            drawRoundRect(color, Offset(size.width - 4.dp.toPx() - width, thumb.top),
                Size(width, thumb.height), CornerRadius(width / 2f))
        }
    }
}

/** Read the changing pinned date here, outside the lazy grid's content builder. */
@Composable
internal fun GalleryScrollOverlay(
    pinned: State<GallerySection?>,
    byMonth: Boolean,
    today: LocalDate,
    selectedIds: Set<Int>,
    onSelect: (GallerySection) -> Unit,
    onLayout: () -> Unit,
    onSearch: (() -> Unit)?,
    gridState: LazyGridState,
    geometry: GalleryScrollGeometry,
    bottomPadding: Dp,
    overscroll: GalleryOverscrollEffect,
) {
    val section = pinned.value
    if (section != null) {
        GalleryPinnedDateHeader(section, byMonth, today, selectedIds,
            onSelectGroup = { onSelect(section) }, onLayout = onLayout, onSearch = onSearch)
    }
    GalleryFastScroller(gridState, geometry, Modifier.fillMaxHeight()
        .padding(top = WaifuSpacing.small, bottom = bottomPadding), overscroll = overscroll,
        pinnedHeaderHeight = if (section != null) GalleryDateHeaderHeight - WaifuSpacing.small else 0.dp)
}
