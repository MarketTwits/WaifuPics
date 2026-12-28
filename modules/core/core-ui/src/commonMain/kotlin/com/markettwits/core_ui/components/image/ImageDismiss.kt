package com.markettwits.core_ui.components.image

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

fun shouldDismissImage(offset: Float, velocity: Float, threshold: Float,
    minimumFlingDistance: Float, minimumVelocity: Float): Boolean =
    abs(offset) >= threshold || (abs(offset) >= minimumFlingDistance &&
        abs(velocity) >= minimumVelocity && offset * velocity > 0)

// Reveal most of the destination by the time the gesture reaches the dismissal threshold.
internal fun viewerBackdropAlpha(offset: Float, threshold: Float): Float =
    (1f - abs(offset) / (threshold * 1.4f)).coerceIn(0f, 1f)

@Stable
class ImageDismissState internal constructor(
    private val scope: CoroutineScope,
    internal val threshold: Float
) {
    internal var offset by mutableFloatStateOf(0f)
        private set
    val moving by derivedStateOf { offset != 0f }
    val backdropAlpha get() = viewerBackdropAlpha(offset, threshold)
    val progress get() = (abs(offset) / (threshold * 3f)).coerceAtMost(1f)
    private var returning: Job? = null

    internal fun start() { returning?.cancel() }
    internal fun drag(delta: Float) { offset += delta }
    fun reset() {
        returning?.cancel()
        offset = 0f
    }
    internal fun settle() {
        returning?.cancel()
        returning = scope.launch {
            animate(offset, 0f, animationSpec = spring(dampingRatio = 1f, stiffness = 450f)) { value, _ ->
                offset = value
            }
        }
    }
}

@Composable
fun rememberImageDismissState(): ImageDismissState {
    val scope = rememberCoroutineScope()
    val threshold = with(LocalDensity.current) { 120.dp.toPx() }
    return remember(scope, threshold) { ImageDismissState(scope, threshold) }
}

/** The untransformed parent tracks the finger. Only the artwork layer moves during the gesture. */
@Composable
fun Modifier.dismissImage(state: ImageDismissState, enabled: Boolean, onDismiss: () -> Unit,
    fadeArtwork: Boolean = true): Modifier {
    val close by rememberUpdatedState(onDismiss)
    val feedback = LocalHapticFeedback.current
    return pointerInput(state, enabled, feedback) {
        if (!enabled) return@pointerInput
        val tracker = VelocityTracker()
        val minimum = 32.dp.toPx()
        val speed = 1200.dp.toPx()
        var signalled = false
        fun signal() {
            if (!signalled) feedback.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
            signalled = true
        }
        detectVerticalDragGestures(
            onDragStart = {
                state.start()
                tracker.resetTracking()
                signalled = false
            },
            onVerticalDrag = { change, delta ->
                change.consume()
                tracker.addPosition(change.uptimeMillis, change.position)
                state.drag(delta)
                if (abs(state.offset) >= state.threshold) signal()
            },
            onDragEnd = {
                if (shouldDismissImage(state.offset, tracker.calculateVelocity().y, state.threshold, minimum, speed)) {
                    signal()
                    close()
                } else state.settle()
            },
            onDragCancel = { state.settle() }
        )
    }.graphicsLayer {
        translationY = state.offset
        scaleX = 1f - state.progress * 0.14f
        scaleY = scaleX
        alpha = if (fadeArtwork) 1f - state.progress * 0.3f else 1f
    }
}
