package com.markettwits.core_ui.components.guide

import androidx.compose.animation.core.*
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import com.markettwits.core_ui.components.design.*
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun GuideHost(guide: GuideState, page: GuidePage?, blocked: Boolean, reducedMotion: Boolean,
              keyboardFeed: Boolean, content: @Composable () -> Unit) {
    val tip = guide.next(page)
    val anchor = tip?.let { guide.bounds[it.anchor]?.rect }
    val ready = anchor != null && !blocked && guide.pauses == 0 && LocalWaifuSnackbar.current.current == null
    LaunchedEffect(page, ready) {
        guide.visiblePage = null
        if (ready) {
            delay(if (page == GuidePage.Home) 1100 else 700)
            guide.visiblePage = page
        }
    }
    val visible = ready && guide.visiblePage == page
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalGuide provides guide.takeIf { tip != null }) {
            Box(Modifier.matchParentSize().then(if (visible) Modifier.clearAndSetSemantics {
                hideFromAccessibility()
            } else Modifier)) { content() }
        }
        if (visible) {
            WaifuBackHandler(onBack = guide::skip)
            GuideOverlay(tip, anchor, keyboardFeed, reducedMotion, guide.step(tip), guide::skip) { guide.learned(tip) }
        }
    }
}

internal fun spotlight(
    tip: Tip, anchor: Rect, unit: Float, fontScale: Float = 1f, window: Size = anchor.size
): Rect {
    if (tip.anchor == Tip.Browse || tip.anchor == Tip.Zoom) {
        // Size the gesture for the window, but keep the entire cutout on the actual photo.
        // On tall screens a wide photo may have very large margins above and below it.
        val compact = window.width < 500 * unit && window.height > window.width &&
            window.height < (450 + 220 * fontScale) * unit
        val desired = if (compact) minOf(window.width * .32f, window.height * .2f, 108 * unit)
            else minOf(window.width * .46f, window.height * .38f, 182 * unit)
        val radius = minOf(desired, anchor.minDimension * .94f) / 2
        val edge = minOf(5 * unit, anchor.height * .025f)
        val top = anchor.top + radius + edge
        val bottom = maxOf(top, anchor.bottom - radius - edge)
        val y = if (compact) maxOf(window.height * .26f, radius + 72 * unit)
            else anchor.top + anchor.height * .41f
        return Rect(Offset(anchor.center.x, y.coerceIn(top, bottom)), radius)
    }
    if (tip == Tip.Select && anchor.height > 218 * unit) {
        return Rect(anchor.center, minOf(anchor.width / 2, 109 * unit))
    }
    // The wide heart button and Next share a toolbar with no gap.
    if (tip == Tip.Save && anchor.width > anchor.height) return anchor
    return anchor.inflate(5 * unit)
}

internal fun touchWindow(target: Rect, control: Rect, width: Int, height: Int): IntRect {
    // Decorative padding must never expose an adjacent action. Resizing can leave
    // coordinates from the previous frame outside the new window for one pass.
    val rect = target.intersect(control)
    if (rect.isEmpty) return IntRect.Zero
    return IntRect(
        rect.left.roundToInt().coerceIn(0, width),
        rect.top.roundToInt().coerceIn(0, height),
        rect.right.roundToInt().coerceIn(0, width),
        rect.bottom.roundToInt().coerceIn(0, height)
    )
}

// Prefer above/below. In a short landscape window, measure into the wider side instead.
// Very large fonts can scroll the explanation while the controls stay in view.
internal fun guideSpace(target: Rect, safe: IntRect, gap: Int, unit: Float): IntSize {
    val vertical = maxOf(target.top.roundToInt() - safe.top, safe.bottom - target.bottom.roundToInt()) - gap
    val horizontal = maxOf(target.left.roundToInt() - safe.left, safe.right - target.right.roundToInt()) - gap
    val width = minOf(safe.width, (360 * unit).roundToInt())
    return when {
        vertical < 224 * unit && horizontal >= 188 * unit -> IntSize(minOf(width, horizontal), safe.height)
        vertical >= 146 * unit -> IntSize(width, vertical)
        else -> IntSize(width, safe.height)
    }
}

internal fun placeGuide(target: Rect, safe: IntRect, card: IntSize, gap: Int): IntOffset {
    val x = target.center.x.roundToInt() - card.width / 2
    val y = target.center.y.roundToInt() - card.height / 2
    val left = x.coerceIn(safe.left, safe.right - card.width)
    val top = y.coerceIn(safe.top, safe.bottom - card.height)
    val below = target.bottom.roundToInt() + gap
    val above = target.top.roundToInt() - gap - card.height
    val right = target.right.roundToInt() + gap
    val before = target.left.roundToInt() - gap - card.width
    return when {
        below + card.height <= safe.bottom -> IntOffset(left, below)
        above >= safe.top -> IntOffset(left, above)
        right + card.width <= safe.right -> IntOffset(right, top)
        before >= safe.left -> IntOffset(before, top)
        target.center.y > safe.center.y -> IntOffset(left, safe.top)
        else -> IntOffset(left, safe.bottom - card.height)
    }
}

@Composable
private fun GuideOverlay(tip: Tip, anchor: Rect, keyboardFeed: Boolean, reduced: Boolean,
                         step: Int, skip: () -> Unit, onNext: () -> Unit) {
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val insets = WindowInsets.safeDrawing
    var origin by remember { mutableStateOf(Offset.Zero) }
    val window = LocalWindowInfo.current.containerSize.toSize()
    val control = anchor.translate(-origin)
    val target = spotlight(tip, control, density.density, density.fontScale, window)
    val animated = animateRectAsState(target, if (reduced) snap() else tween(260), label = "Spotlight")
    val settled by remember(target) { derivedStateOf { animated.value == target } }
    // A second click must not advance twice or hit a control still under the scrim.
    var advancing by remember { mutableStateOf(false) }
    LaunchedEffect(tip) {
        if (advancing) {
            delay(260)
            advancing = false
        }
    }
    val interactive = settled && !advancing
    val haptic = LocalHapticFeedback.current
    val entrance = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(reduced) { entrance.animateTo(1f, if (reduced) snap() else tween(215)) }
    Layout(modifier = Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }
        .graphicsLayer { alpha = entrance.value }, content = {
        Spotlight(tip, animated, reduced)
        // Leave the actual control and its native gestures reachable inside the window.
        repeat(4) { Spacer(Modifier.pointerInput(Unit) { awaitPointerEventScope {
            while (true) awaitPointerEvent().changes.forEach { it.consume() }
        } }) }
        GuideCard(tip, keyboardFeed, step, skip) {
            if (interactive && !advancing) {
                advancing = true
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onNext()
            }
        }
    }) { children, constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val margin = 14.dp.roundToPx()
        val left = (insets.getLeft(this, direction) + margin).coerceAtMost(width / 2)
        val top = (insets.getTop(this) + margin).coerceAtMost(height / 2)
        val safe = IntRect(left, top, maxOf(left, width - insets.getRight(this, direction) - margin),
            maxOf(top, height - insets.getBottom(this) - margin))
        val hole = if (interactive) touchWindow(target, control, width, height) else IntRect.Zero
        val backdrop = children.first().measure(constraints)
        val gap = 18.dp.roundToPx()
        val space = guideSpace(target, safe, gap, density.density)
        val card = children.last().measure(Constraints(maxWidth = space.width, maxHeight = space.height))
        val position = placeGuide(target, safe, IntSize(card.width, card.height), gap)
        val upper = children[1].measure(Constraints.fixed(width, hole.top))
        val lower = children[2].measure(Constraints.fixed(width, height - hole.bottom))
        val start = children[3].measure(Constraints.fixed(hole.left, hole.height))
        val end = children[4].measure(Constraints.fixed(width - hole.right, hole.height))
        layout(width, height) {
            backdrop.place(0, 0)
            upper.place(0, 0)
            lower.place(0, hole.bottom)
            start.place(0, hole.top)
            end.place(hole.right, hole.top)
            card.place(position)
        }
    }
}

@Composable
private fun Spotlight(tip: Tip, rect: State<Rect>, reduced: Boolean) {
    val accent = MaterialTheme.colorScheme.primaryContainer
    val gesture = tip == Tip.Browse || tip == Tip.Close || tip == Tip.Inspect ||
        tip == Tip.Zoom || tip == Tip.Select || tip == Tip.Save
    val phase = if (reduced || !gesture) null else rememberInfiniteTransition(label = "Hint").animateFloat(0f, 1f,
        infiniteRepeatable(tween(1900, easing = LinearEasing)), label = "Gesture")
    Spacer(Modifier.fillMaxSize().drawWithCache {
        val hole = rect.value
        val radius = CornerRadius(minOf(hole.minDimension / 2, 32.dp.toPx()))
        val path = Path().apply {
            fillType = PathFillType.EvenOdd
            addRect(Rect(Offset.Zero, size))
            addRoundRect(RoundRect(hole, radius))
        }
        val outline = Stroke(2.dp.toPx())
        onDrawBehind {
            drawPath(path, Color.Black.copy(alpha = .68f))
            drawRoundRect(accent, hole.topLeft, hole.size, radius, style = outline)
            drawGesture(tip, hole, accent, reduced, gesture, phase?.value ?: .35f)
        }
    })
}

private fun DrawScope.drawGesture(
    tip: Tip, hole: Rect, accent: Color, reduced: Boolean, gesture: Boolean, t: Float
) {
    val swipe = tip == Tip.Browse || tip == Tip.Close
    if (tip == Tip.Save && !reduced) {
        val pulse = if (t >= .5f) 1f else t * 4 % 1f
        val rim = hole.inflate(pulse * 10.dp.toPx())
        drawRoundRect(accent.copy(alpha = (1 - pulse) * .85f), rim.topLeft, rim.size,
            CornerRadius(rim.minDimension / 2), style = Stroke(2.dp.toPx()))
    } else if (gesture && tip != Tip.Save) {
        val p = FastOutSlowInEasing.transform((t * 1.55f).coerceAtMost(1f))
        val travel = hole.height * .52f * (if (tip == Tip.Close) 1 else -1)
        val center = hole.center
        val fade = if (reduced) 1f else minOf(t * 9, (1 - t) * 4, 1f)
        if (swipe) {
            val end = center.copy(y = center.y + travel / 2)
            val ink = Color.White.copy(alpha = .76f)
            val line = 3.dp.toPx()
            drawLine(ink, center.copy(y = center.y - travel / 2), end, line, StrokeCap.Round)
            val dy = if (travel > 0) -line else line
            drawLine(ink, end, end + Offset(-3 * line, 3 * dy), line, StrokeCap.Round)
            drawLine(ink, end, end + Offset(3 * line, 3 * dy), line, StrokeCap.Round)
        }
        val point = if (swipe) center.copy(y = center.y + travel * (p - .5f)) else center
        val pulse = if (tip == Tip.Zoom && t < .5f) t * 4 % 1f else p
        drawCircle(Color.Black.copy(alpha = .22f * fade), 13.dp.toPx(), point)
        drawCircle(Color.White.copy(alpha = fade), 9.dp.toPx(), point)
        drawCircle(Color.White.copy(alpha = (1 - pulse) * fade), (14 + pulse * 17).dp.toPx(), point,
            style = Stroke(2.dp.toPx()))
    }
}

@Composable
private fun GuideCard(tip: Tip, keyboardFeed: Boolean, step: Int, skip: () -> Unit, onNext: () -> Unit) {
    val desktop = LocalDesktopShortcuts.current
    val (title, text) = when (tip) {
        Tip.Browse -> "Find your next favorite" to if (keyboardFeed)
            "Use the arrow keys to browse. Press F for a clean view and Esc to bring the controls back."
            else "Swipe up or down to browse. Tap to toggle controls."
        Tip.Save -> "Save what you love" to if (keyboardFeed)
            "Double-click an image or click the heart to keep it in Favorites."
            else "Double-tap to save a photo. Tap the heart to add or remove it."
        Tip.Inspect -> "Take a closer look" to if (keyboardFeed)
            "Press F, then scroll to zoom and drag to pan. Press I for image info."
            else "Hold and drag to explore. Lift to reset, or pinch to keep the zoom."
        Tip.Select -> "Select several images" to if (desktop)
            "Hold ⌘ or Ctrl and click photos to select them. Shift-click selects a range."
            else "Touch and hold a photo, then drag across others to select them together."
        Tip.Albums -> "Group photos in albums" to "Open Albums to create a collection. Select photos to add them to one or more albums."
        Tip.Search -> "Find a photo" to if (desktop)
            "Click Search or press ⌘F or Ctrl+F. Use filters to narrow the results."
            else "Search your favorites by tag or artist. Use filters to narrow the results."
        Tip.Zoom -> "Explore the details" to if (desktop)
            "Double-click to zoom, or use the wheel. Drag to move around the photo."
            else "Double-tap or pinch to zoom. Drag to move around the photo."
        Tip.Close -> "Back to Favorites" to if (desktop)
            "Use the left and right arrows to browse. Press Esc to return to your photos."
            else "Swipe sideways to browse. When zoomed out, swipe down to return to your photos."
        Tip.Info -> "About this photo" to if (desktop)
            "Click the three dots or press I to see image details and more actions."
            else "Tap the three dots to see image details and more actions."
    }
    val index = step - 1
    val largeText = LocalDensity.current.fontScale > 1.3f
    val forward = remember { FocusRequester() }
    val cancel = remember { FocusRequester() }
    LaunchedEffect(tip) { forward.requestFocus() }
    Surface(Modifier.fillMaxWidth().semantics { paneTitle = "Quick guide" }
        .onPreviewKeyEvent {
            if (it.key != Key.Escape && it.key != Key.DirectionRight) false else {
                if (it.type == KeyEventType.KeyUp) {
                    if (it.key == Key.Escape) skip() else onNext()
                }
                true
            }
        }, shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 6.dp) {
        val colors = MaterialTheme.colorScheme
        Column(Modifier.padding(horizontal = if (largeText) 16.dp else 20.dp, vertical = 16.dp)) {
            val scroll = key(tip) { rememberScrollState() }
            Column(Modifier.weight(1f, fill = false).padding(bottom = 10.dp).verticalScroll(scroll)
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    repeat(3) { i ->
                        val width by animateDpAsState(if (i == index) 22.dp else 7.dp,
                            MaterialTheme.motionScheme.fastSpatialSpec(), label = "Progress")
                        Surface(Modifier.size(width, 7.dp), shape = RoundedCornerShape(50),
                            color = if (i == index) colors.primary else colors.outlineVariant) {}
                    }
                    Spacer(Modifier.width(4.dp))
                    Text("${index + 1} of 3", style = MaterialTheme.typography.labelMedium, color = colors.primary)
                }
                Spacer(Modifier.height(10.dp))
                Text(title, style = if (largeText) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(6.dp))
                Text(text, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(skip, Modifier.focusRequester(cancel).focusProperties {
                    previous = forward
                    next = forward
                    left = forward
                    up = FocusRequester.Cancel
                    down = FocusRequester.Cancel
                }.heightIn(min = 48.dp), contentPadding = PaddingValues(horizontal = 8.dp)) { Text("Skip") }
                Button(onNext, Modifier.focusRequester(forward).focusProperties {
                    previous = cancel
                    next = cancel
                    left = cancel
                    up = FocusRequester.Cancel
                    down = FocusRequester.Cancel
                }.heightIn(min = 48.dp), contentPadding = PaddingValues(horizontal = if (largeText) 12.dp else 20.dp)) {
                    Text(if (step == 3) "Done" else "Next")
                }
            }
        }
    }
}
