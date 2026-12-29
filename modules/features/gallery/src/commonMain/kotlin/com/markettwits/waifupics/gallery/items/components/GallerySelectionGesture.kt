package com.markettwits.waifupics.gallery.items.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import com.markettwits.theme.components.WaifuSpacing
import com.markettwits.waifupics.gallery.items.model.GallerySelectionRange
import com.markettwits.waifupics.gallery.items.model.RangeStart
import com.markettwits.waifupics.gallery.items.model.rangeStart
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

internal fun LazyGridState.photoAt(point: Offset, horizontalInset: Float, clampToContent: Boolean = false, obscuredTop: Float = 0f,
    rowPhotoAt: ((Int, Float, Float) -> Int?)? = null): Int? {
    val info = layoutInfo
    val bottom = (info.viewportSize.height - info.afterContentPadding - 1).coerceAtLeast(1).toFloat()
    val headerBottom = info.visibleItemsInfo.filter { it.key.toString().startsWith("date-") && it.offset.y <= 0 }
        .maxOfOrNull { it.offset.y + it.size.height - info.viewportStartOffset } ?: 0
    val top = maxOf((headerBottom + info.mainAxisItemSpacing + 1).toFloat(), obscuredTop + 1f).coerceIn(1f, bottom)
    val y = if (clampToContent) point.y.coerceIn(top, bottom) else point.y
    // Item offsets exclude content padding; pointer coordinates include the full grid viewport.
    val position = Offset(point.x - horizontalInset, y + info.viewportStartOffset)
    fun contains(offset: androidx.compose.ui.unit.IntOffset, size: androidx.compose.ui.unit.IntSize) =
        position.x >= offset.x && position.x < offset.x + size.width &&
            position.y >= offset.y && position.y < offset.y + size.height
    if (info.visibleItemsInfo.any { it.key.toString().startsWith("date-") && contains(it.offset, it.size) }) return null
    val item = info.visibleItemsInfo.firstOrNull {
        (it.key.toString().startsWith("photo-") || it.key.toString().startsWith("row-")) && contains(it.offset, it.size)
    } ?: return null
    return if (item.key.toString().startsWith("row-"))
        rowPhotoAt?.invoke(item.index, position.x - item.offset.x, position.y - item.offset.y)
    else item.key.toString().removePrefix("photo-").toIntOrNull()
}

private suspend fun AwaitPointerEventScope.awaitRangeStart(
    down: PointerInputChange, selecting: Boolean
): PointerInputChange? {
    var last = down
    // Decide once before the grid handles movement. A tap still belongs to the thumbnail.
    val claimed = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
        var direction = RangeStart.Pending
        while (direction == RangeStart.Pending) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.singleOrNull() ?: return@withTimeoutOrNull false
            if (change.id != down.id || !change.pressed || change.isConsumed) return@withTimeoutOrNull false
            last = change
            val distance = change.position - down.position
            direction = rangeStart(distance.x, distance.y, viewConfiguration.touchSlop, selecting)
        }
        direction == RangeStart.Select
    }
    // A timeout on a stationary finger activates the original long-press gesture.
    return if (claimed == false) null else last
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun Modifier.gallerySelectionGesture(
    state: LazyGridState,
    ids: List<Int>,
    selectedIds: Set<Int>,
    selectionMode: Boolean,
    onSelection: (Set<Int>) -> Unit,
    onFinish: () -> Unit,
    onPreview: (Int?) -> Unit,
    viewportTranslationY: () -> Float = { 0f },
    obscuredTop: () -> Float = { 0f },
    rowPhotoAt: ((Int, Float, Float) -> Int?)? = null
): Modifier {
    val currentIds by rememberUpdatedState(ids)
    val currentSelection by rememberUpdatedState(selectedIds)
    val currentMode by rememberUpdatedState(selectionMode)
    val changeSelection by rememberUpdatedState(onSelection)
    val preview by rememberUpdatedState(onPreview)
    val finishSelection by rememberUpdatedState(onFinish)
    val translationY by rememberUpdatedState(viewportTranslationY)
    val currentObscuredTop by rememberUpdatedState(obscuredTop)
    val currentRowPhotoAt by rememberUpdatedState(rowPhotoAt)
    val haptic = LocalHapticFeedback.current
    return pointerInput(state, ids) {
        val horizontalInset = WaifuSpacing.content.toPx()
        coroutineScope {
            val gestureScope = this
            fun photoAt(point: Offset, clampToContent: Boolean = false): Int? {
                if (!clampToContent && point.y < currentObscuredTop()) return null
                val shift = translationY()
                return state.photoAt(point - Offset(0f, shift), horizontalInset, clampToContent,
                    obscuredTop = (currentObscuredTop() - shift).coerceAtLeast(0f), rowPhotoAt = currentRowPhotoAt)
            }
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                if (down.isConsumed || down.type == androidx.compose.ui.input.pointer.PointerType.Mouse) return@awaitEachGesture
                val anchor = photoAt(down.position) ?: return@awaitEachGesture
                val startedInSelectionMode = currentMode
                val baseline = currentSelection
                awaitPointerEvent(PointerEventPass.Final)
                val press = awaitRangeStart(down, startedInSelectionMode) ?: return@awaitEachGesture
                var position = press.position
                press.consume()
                val range = GallerySelectionRange(currentIds, baseline, anchor,
                    selecting = !startedInSelectionMode || anchor !in baseline)
                var lastId: Int? = null
                fun update(id: Int?) {
                    if (id != null && id != lastId) {
                        changeSelection(range.selectionAt(id))
                        if (lastId != null) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        lastId = id
                    }
                }
                update(anchor)
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                update(photoAt(position))
                // Keep the existing long press and drag. A longer stationary hold peeks
                // without leaving an accidental selection when the finger is released.
                var peeking = false
                val slop = viewConfiguration.touchSlop
                val hold = if (startedInSelectionMode) null else gestureScope.launch {
                    kotlinx.coroutines.delay(550)
                    if (lastId == anchor && (position - down.position).getDistance() <= slop) {
                        peeking = true
                        changeSelection(baseline)
                        preview(anchor)
                    }
                }
                val autoScroll = gestureScope.launch {
                    var previousFrame = 0L
                    while (isActive) {
                        val frame = withFrameNanos { it }
                        if (peeking || (position - down.position).getDistance() <= slop) continue
                        val seconds = if (previousFrame == 0L) 0f else ((frame - previousFrame) / 1_000_000_000f).coerceAtMost(0.05f)
                        previousFrame = frame
                        val info = state.layoutInfo
                        val edge = 56 * density
                        val bottom = (info.viewportSize.height - info.afterContentPadding).coerceAtLeast(1).toFloat()
                        val top = currentObscuredTop()
                        val speed = when {
                            position.y < top + edge -> -((top + edge - position.y) / edge).coerceIn(0f, 1f)
                            position.y > bottom - edge -> ((position.y - (bottom - edge)) / edge).coerceIn(0f, 1f)
                            else -> 0f
                        }
                        if (speed != 0f) {
                            state.scrollBy(speed * 800 * density * seconds)
                            update(photoAt(position, clampToContent = true))
                        }
                    }
                }
                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.size > 1) {
                            changeSelection(baseline)
                            break
                        }
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        position = change.position
                        if ((position - down.position).getDistance() > slop) hold?.cancel()
                        if (!peeking) update(photoAt(position, clampToContent = true))
                        change.consume()
                        if (!change.pressed) break
                    }
                } finally {
                    hold?.cancel()
                    if (peeking) preview(null)
                    autoScroll.cancel()
                    finishSelection()
                }
            }
        }
    }
}
