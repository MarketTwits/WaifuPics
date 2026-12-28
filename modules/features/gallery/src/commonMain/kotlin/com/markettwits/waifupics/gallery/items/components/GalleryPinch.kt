package com.markettwits.waifupics.gallery.items.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.lazy.grid.LazyGridLayoutInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import com.markettwits.waifupics.gallery.items.model.GalleryAnchor
import com.markettwits.waifupics.gallery.items.model.GalleryScrollGeometry
import kotlin.math.roundToInt

internal fun LazyGridLayoutInfo.pinchAnchor(center: Offset, geometry: GalleryScrollGeometry): GalleryAnchor? {
    val y = center.y + viewportStartOffset
    val item = visibleItemsInfo.asSequence()
        .filter { it.contentType == "image" || it.contentType == "proportional-row" }
        .minByOrNull {
            val dx = maxOf(0f, it.offset.x - center.x, center.x - it.offset.x - it.size.width)
            val dy = maxOf(0f, it.offset.y - y, y - it.offset.y - it.size.height)
            dx * dx + dy * dy
        } ?: return null
    val id = geometry.nearestPhoto(item.index, center.x - item.offset.x) ?: return null
    val within = (y - item.offset.y).coerceIn(0f, item.size.height.toFloat())
    return GalleryAnchor(id, item.offset.y + within.roundToInt(), within / item.size.height.coerceAtLeast(1))
}

internal fun pinchColumns(columns: Int, capacity: Int, scale: Float): Int? {
    val max = minOf(capacity, 6)
    if (max < 2) return null
    return when {
        scale >= 1.22f && columns > 2 -> minOf(max, columns - 1)
        scale <= 0.82f && columns < max -> columns + 1
        else -> null
    }
}

/** Consume only multi-touch. One density step per pinch avoids competing with grid relayout. */
@Composable
internal fun Modifier.galleryPinch(onPinch: (Offset, Float) -> Boolean): Modifier {
    val update by rememberUpdatedState(onPinch)
    return pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var initial = 0f
            var applied = false
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val fingers = event.changes.filter { it.pressed }
                if (fingers.size == 2 && !applied) {
                    val a = fingers[0].position
                    val b = fingers[1].position
                    val distance = (a - b).getDistance()
                    if (initial == 0f) initial = distance.coerceAtLeast(viewConfiguration.touchSlop)
                    else applied = update((a + b) / 2f, distance / initial)
                }
                if (initial > 0f) event.changes.forEach { it.consume() }
            } while (event.changes.any { it.pressed })
        }
    }
}
