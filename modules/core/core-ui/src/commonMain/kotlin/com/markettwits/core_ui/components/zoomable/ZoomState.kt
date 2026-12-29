/*
 * Copyright 2022 usuiat
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.markettwits.core_ui.components.zoomable

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.DecayAnimationSpec
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.markettwits.core_ui.components.image.fitArtworkSize
import androidx.compose.ui.input.pointer.util.VelocityTracker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max

/**
 * A state object that manage scale and offset.
 *
 * @param maxScale The maximum scale of the content.
 * @param contentSize Size of content (i.e. image size.) If Zero, the
 *     composable layout size will be used as content size.
 * @param velocityDecay The decay animation spec for fling behaviour.
 * @floatRange(from = 1.0) val maxScale: Float = 5f
 */
@Stable
class ZoomState(
    val maxScale: Float = 5f,

    private var contentSize: Size = Size.Zero,
    private val velocityDecay: DecayAnimationSpec<Float> = exponentialDecay(),
) {
    init {
        require(maxScale >= 1.0f) { "maxScale must be at least 1.0." }
    }

    private var _scale = Animatable(1f).apply {
        updateBounds(0.9f, maxScale)
    }

    /** The scale of the content. */
    val scale: Float
        get() = _scale.value

    private var _offsetX = Animatable(0f)

    /** The horizontal offset of the content. */
    val offsetX: Float
        get() = _offsetX.value

    private var _offsetY = Animatable(0f)

    /** The vertical offset of the content. */
    val offsetY: Float
        get() = _offsetY.value

    private var layoutSize = Size.Zero
    private var doubleTapStage = ImageZoomStage.Fit
    private var motion: Job? = null

    private fun stopMotion() {
        motion?.cancel()
        motion = null
    }

    // Coordinate all axes as one cancellable operation, including any running inertia.
    private suspend fun animateMotion(block: suspend CoroutineScope.() -> Unit) = coroutineScope {
        stopMotion()
        val animation = launch(block = block)
        motion = animation
        try {
            animation.join()
        } finally {
            if (motion === animation) motion = null
        }
    }

    /**
     * Set composable layout size.
     *
     * Basically This function is called from [Modifier.zoomable] only.
     *
     * @param size The size of composable layout size.
     */
    fun setLayoutSize(size: Size) {
        if (layoutSize == size) return
        layoutSize = size
        doubleTapStage = if (abs(scale - 1f) < 0.001f) ImageZoomStage.Fit else ImageZoomStage.Gesture
        stopMotion()
        updateFitContentSize()
    }

    /**
     * Set the content size.
     *
     * @param size The content size, for example an image size in pixel.
     */
    fun setContentSize(size: Size, allowUpscaling: Boolean = true) {
        if (!size.validPixels() || (contentSize == size && this.allowUpscaling == allowUpscaling)) return
        contentSize = size
        this.allowUpscaling = allowUpscaling
        doubleTapStage = if (abs(scale - 1f) < 0.001f) ImageZoomStage.Fit else ImageZoomStage.Gesture
        stopMotion()
        updateFitContentSize()
    }

    /** Keep the same physical magnification when the fitted frame changes under a zoomed photo. */
    internal suspend fun resizeArtwork(frame: Size) {
        if (!frame.validPixels()) return
        val target = if (scale > 1f && contentSize.validPixels())
            (scale * contentSize.width / frame.width).coerceIn(1f, maxScale) else 1f
        setContentSize(frame, allowUpscaling = false)
        if (target == scale) return
        _scale.snapTo(target)
        updateFitContentSize()
        doubleTapStage = if (target == 1f) ImageZoomStage.Fit else ImageZoomStage.Gesture
    }

    private var allowUpscaling = true
    private var fitContentSize = Size.Zero

    private fun updateFitContentSize() {
        fitContentSize = fitArtworkSize(contentSize, layoutSize, allowUpscaling)
        val bounds = calculateNewBounds(scale)
        _offsetX.updateBounds(bounds.left, bounds.right)
        _offsetY.updateBounds(bounds.top, bounds.bottom)
    }

    /** Reset the scale and the offsets. */
    suspend fun reset() = coroutineScope {
        stopMotion()
        doubleTapStage = ImageZoomStage.Fit
        launch { _scale.snapTo(1f) }
        _offsetX.updateBounds(0f, 0f)
        launch { _offsetX.snapTo(0f) }
        _offsetY.updateBounds(0f, 0f)
        launch { _offsetY.snapTo(0f) }
    }

    private val velocityTracker = VelocityTracker()

    internal fun startGesture() {
        stopMotion()
        velocityTracker.resetTracking()
    }

    internal fun willChangeOffset(pan: Offset): Boolean {
        var willChange = true
        val ratio = (abs(pan.x) / abs(pan.y))
        if (ratio > 3) {   // Horizontal drag
            if ((pan.x < 0) && (_offsetX.value == _offsetX.lowerBound)) {
                // Drag R to L when right edge of the content is shown.
                willChange = false
            }
            if ((pan.x > 0) && (_offsetX.value == _offsetX.upperBound)) {
                // Drag L to R when left edge of the content is shown.
                willChange = false
            }
        } else if (ratio < 0.33) { // Vertical drag
            if ((pan.y < 0) && (_offsetY.value == _offsetY.lowerBound)) {
                // Drag bottom to top when bottom edge of the content is shown.
                willChange = false
            }
            if ((pan.y > 0) && (_offsetY.value == _offsetY.upperBound)) {
                // Drag top to bottom when top edge of the content is shown.
                willChange = false
            }
        }
        return willChange
    }

    // Precision devices can send several events before the next animation frame.
    // Apply each delta immediately so later events start from the updated scale.
    internal suspend fun applyWheelDelta(delta: Float, position: Offset) {
        if (!delta.isFinite() || delta == 0f || !position.x.isFinite() || !position.y.isFinite()) return
        val target = (scale * exp(-delta.coerceIn(-4f, 4f) * .16f)).coerceIn(1f, maxScale)
        if (target == scale) return
        stopMotion()
        doubleTapStage = if (target == 1f) ImageZoomStage.Fit else ImageZoomStage.Gesture
        val offset = calculateNewOffset(target, position, Offset.Zero)
        val bounds = calculateNewBounds(target)
        _offsetX.updateBounds(bounds.left, bounds.right)
        _offsetY.updateBounds(bounds.top, bounds.bottom)
        _offsetX.snapTo(offset.x)
        _offsetY.snapTo(offset.y)
        _scale.snapTo(target)
    }

    internal suspend fun applyGesture(
        pan: Offset,
        zoom: Float,
        position: Offset,
        timeMillis: Long
    ) = coroutineScope {
        stopMotion()
        val newScale = (scale * zoom).coerceIn(0.9f, maxScale)
        doubleTapStage = if (abs(newScale - 1f) < 0.001f) ImageZoomStage.Fit else ImageZoomStage.Gesture
        val newOffset = calculateNewOffset(newScale, position, pan)
        val newBounds = calculateNewBounds(newScale)

        _offsetX.updateBounds(newBounds.left, newBounds.right)
        launch {
            _offsetX.snapTo(newOffset.x)
        }

        _offsetY.updateBounds(newBounds.top, newBounds.bottom)
        launch {
            _offsetY.snapTo(newOffset.y)
        }

        launch {
            _scale.snapTo(newScale)
        }

        if (zoom == 1f) {
            velocityTracker.addPosition(timeMillis, position)
        } else {
            velocityTracker.resetTracking()
        }
    }

    /**
     * Change the scale with animation.
     *
     * Zoom in or out to [targetScale] around the [position].
     *
     * @param targetScale The target scale value.
     * @param position Zoom around this point.
     * @param animationSpec The animation configuration.
     */
    suspend fun changeScale(
        targetScale: Float,
        position: Offset,
        animationSpec: AnimationSpec<Float> = spring(),
    ) {
        doubleTapStage = if (abs(targetScale - 1f) < 0.001f) ImageZoomStage.Fit else ImageZoomStage.Gesture
        animateScale(targetScale, position, animationSpec)
    }

    suspend fun changeScaleAtCenter(targetScale: Float, animationSpec: AnimationSpec<Float> = spring()) =
        changeScale(targetScale, Offset(layoutSize.width / 2f, layoutSize.height / 2f), animationSpec)

    /** Geometry-aware zoom. Matching stages are skipped; a manual transform returns to fit. */
    suspend fun zoomOnDoubleTap(position: Offset) {
        val geometry = ImageZoomGeometry.calculate(layoutSize, contentSize, maxScale, allowUpscaling) ?: return
        val next = geometry.nextStage(doubleTapStage, scale) ?: return
        doubleTapStage = next
        animateScale(geometry.scale(next), position, tween(250, easing = CubicBezierEasing(0.215f, 0.61f, 0.355f, 1f)))
    }

    private suspend fun animateScale(targetScale: Float, position: Offset,
        animationSpec: AnimationSpec<Float>) = animateMotion {
        val newScale = targetScale.coerceIn(1f, maxScale)
        val newOffset = calculateNewOffset(newScale, position, Offset.Zero)
        val newBounds = calculateNewBounds(newScale)

        val x = newOffset.x.coerceIn(newBounds.left, newBounds.right)
        launch {
            _offsetX.updateBounds(null, null)
            _offsetX.animateTo(x, animationSpec)
            _offsetX.updateBounds(newBounds.left, newBounds.right)
        }

        val y = newOffset.y.coerceIn(newBounds.top, newBounds.bottom)
        launch {
            _offsetY.updateBounds(null, null)
            _offsetY.animateTo(y, animationSpec)
            _offsetY.updateBounds(newBounds.top, newBounds.bottom)
        }

        launch {
            _scale.animateTo(newScale, animationSpec)
        }
    }

    private fun calculateNewOffset(
        newScale: Float,
        position: Offset,
        pan: Offset,
    ): Offset {
        return imageZoomOffset(layoutSize, Offset(offsetX, offsetY), scale, newScale, position, pan)
    }

    private fun calculateNewBounds(
        newScale: Float,
    ): Rect {
        val newSize = fitContentSize * newScale
        val boundX = max((newSize.width - layoutSize.width), 0f) * 0.5f
        val boundY = max((newSize.height - layoutSize.height), 0f) * 0.5f
        return Rect(-boundX, -boundY, boundX, boundY)
    }

    internal suspend fun finishGesture(snapBack: Boolean) {
        when {
            snapBack || scale < 1f -> changeScaleAtCenter(1f)
            // Reciprocal pinch deltas can leave a scale just above 1. The image
            // looks fitted, but the next drag would still be consumed as a pan.
            scale > 1f && scale <= 1.01f -> reset()
            else -> startFling()
        }
    }

    internal suspend fun startFling() {
        val velocity = velocityTracker.calculateVelocity()
        if (velocity.x == 0f && velocity.y == 0f) return
        animateMotion {
            if (velocity.x != 0f) {
                launch { _offsetX.animateDecay(velocity.x, velocityDecay) }
            }
            if (velocity.y != 0f) {
                launch { _offsetY.animateDecay(velocity.y, velocityDecay) }
            }
        }
    }

    /**
     * Animates the centering of content by modifying the offset and scale
     * based on content coordinates.
     *
     * @param offset The offset to apply for centering the content.
     * @param scale The scale to apply for zooming the content.
     * @param animationSpec AnimationSpec for centering and scaling.
     */
    suspend fun centerByContentCoordinate(
        offset: Offset,
        scale: Float = 3f,
        animationSpec: AnimationSpec<Float> = tween(700),
    ) = coroutineScope {
        val fitContentSizeFactor = fitContentSize.width / contentSize.width

        val boundX = max((fitContentSize.width * scale - layoutSize.width), 0f) / 2f
        val boundY = max((fitContentSize.height * scale - layoutSize.height), 0f) / 2f

        suspend fun executeZoomWithAnimation() {
            listOf(
                async {
                    val fixedTargetOffsetX =
                        ((fitContentSize.width / 2 - offset.x * fitContentSizeFactor) * scale)
                            .coerceIn(
                                minimumValue = -boundX,
                                maximumValue = boundX,
                            ) // Adjust zoom target position to prevent execute zoom animation to out of content boundaries
                    _offsetX.animateTo(fixedTargetOffsetX, animationSpec)
                },
                async {
                    val fixedTargetOffsetY =
                        ((fitContentSize.height / 2 - offset.y * fitContentSizeFactor) * scale)
                            .coerceIn(minimumValue = -boundY, maximumValue = boundY)
                    _offsetY.animateTo(fixedTargetOffsetY, animationSpec)
                },
                async {
                    _scale.animateTo(scale, animationSpec)
                },
            ).awaitAll()
        }

        if (scale > _scale.value) {
            _offsetX.updateBounds(-boundX, boundX)
            _offsetY.updateBounds(-boundY, boundY)
            executeZoomWithAnimation()
        } else {
            executeZoomWithAnimation()
            _offsetX.updateBounds(-boundX, boundX)
            _offsetY.updateBounds(-boundY, boundY)
        }
    }

    /**
     * Animates the centering of content by modifying the offset and scale
     * based on layout coordinates.
     *
     * @param offset The offset to apply for centering the content.
     * @param scale The scale to apply for zooming the content.
     * @param animationSpec AnimationSpec for centering and scaling.
     */
    suspend fun centerByLayoutCoordinate(
        offset: Offset,
        scale: Float = 3f,
        animationSpec: AnimationSpec<Float> = tween(700),
    ) = coroutineScope {

        val boundX = max((fitContentSize.width * scale - layoutSize.width), 0f) / 2f
        val boundY = max((fitContentSize.height * scale - layoutSize.height), 0f) / 2f

        suspend fun executeZoomWithAnimation() {
            listOf(
                async {
                    val fixedTargetOffsetX =
                        ((layoutSize.width / 2 - offset.x) * scale)
                            .coerceIn(
                                minimumValue = -boundX,
                                maximumValue = boundX,
                            ) // Adjust zoom target position to prevent execute zoom animation to out of content boundaries
                    _offsetX.animateTo(fixedTargetOffsetX, animationSpec)
                },
                async {
                    val fixedTargetOffsetY = ((layoutSize.height / 2 - offset.y) * scale)
                        .coerceIn(minimumValue = -boundY, maximumValue = boundY)
                    _offsetY.animateTo(fixedTargetOffsetY, animationSpec)
                },
                async {
                    _scale.animateTo(scale, animationSpec)
                },
            ).awaitAll()
        }

        if (scale > _scale.value) {
            _offsetX.updateBounds(-boundX, boundX)
            _offsetY.updateBounds(-boundY, boundY)
            executeZoomWithAnimation()
        } else {
            executeZoomWithAnimation()
            _offsetX.updateBounds(-boundX, boundX)
            _offsetY.updateBounds(-boundY, boundY)
        }
    }
}

/**
 * Creates a [ZoomState] that is remembered across compositions.
 *
 * @param maxScale The maximum scale of the content.
 * @param contentSize Size of content (i.e. image size.) If Zero, the
 *     composable layout size will be used as content size.
 * @param velocityDecay The decay animation spec for fling behaviour.
 */
@Composable
fun rememberZoomState(
    maxScale: Float = 5f,
    contentSize: Size = Size.Zero,
    velocityDecay: DecayAnimationSpec<Float> = exponentialDecay(),
) = remember {
    ZoomState(maxScale, contentSize, velocityDecay)
}
