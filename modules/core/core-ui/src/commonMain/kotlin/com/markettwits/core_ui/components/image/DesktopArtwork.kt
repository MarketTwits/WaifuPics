package com.markettwits.core_ui.components.image

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.input.key.Key
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.markettwits.core_ui.components.zoomable.ScrollGesturePropagation
import com.markettwits.core_ui.components.zoomable.ZoomState
import com.markettwits.core_ui.components.zoomable.zoomable
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

enum class ArtworkScale(val label: String) {
    Auto("Auto"), Actual("Actual size · 100%"), Fit("Fit to window")
}

@Stable
class DesktopArtworkState {
    var mode by mutableStateOf(ArtworkScale.Auto)
        private set
    var zoom by mutableStateOf<ZoomState?>(null)
        internal set
    internal var base by mutableFloatStateOf(1f)
    internal var revision by mutableIntStateOf(0)
    fun select(value: ArtworkScale) {
        mode = value
        revision++
    }
}

@Composable
fun ArtworkScaleMenu(state: DesktopArtworkState) {
    var expanded by remember { mutableStateOf(false) }
    val percent = (100 * state.base * (state.zoom?.scale ?: 1f)).roundToInt()
    Box {
        TextButton(onClick = { expanded = true }, enabled = state.zoom != null) {
            Icon(Icons.Outlined.ZoomIn, "Image scale", Modifier.size(19.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (state.zoom == null) "Auto" else "$percent%")
        }
        DropdownMenu(expanded, { expanded = false }) {
            ArtworkScale.entries.forEach { value ->
                DropdownMenuItem(text = { Text(value.label) },
                    trailingIcon = { if (state.mode == value) Icon(Icons.Outlined.Check, null) },
                    onClick = { state.select(value); expanded = false })
            }
        }
    }
}

/** Dimensions are backing pixels, including on Retina. The original bitmap is never resampled for export. */
fun artworkFrame(source: Size, viewport: Size, density: Float, mode: ArtworkScale, framed: Boolean = false): Size {
    if (!source.hasPixels() || !viewport.hasPixels()) return Size.Zero
    val limit = when (mode) {
        ArtworkScale.Auto -> density.coerceIn(1f, 1.25f)
        ArtworkScale.Actual -> 1f
        ArtworkScale.Fit -> Float.POSITIVE_INFINITY
    }
    // Keep room for the shadow on both sides, including in short landscape windows.
    val inset = if (framed) (24f * density).coerceAtMost(viewport.minDimension * .1f) else 0f
    return source * minOf((viewport.width - inset) / source.width, (viewport.height - inset) / source.height, limit)
}

@Composable
fun Modifier.artworkBackdrop(palette: List<List<Int>>?): Modifier {
    val surface = MaterialTheme.colorScheme.surface
    val tone = palette?.filter { it.size >= 3 && it.take(3).all { channel -> channel in 0..255 } }
        ?.maxByOrNull { maxOf(it[0], it[1], it[2]) - minOf(it[0], it[1], it[2]) }
        ?.let { Color(it[0], it[1], it[2]) } ?: MaterialTheme.colorScheme.secondaryContainer
    val tint = animateColorAsState(lerp(surface, tone, if (surface.luminance() < .4f) .24f else .18f),
        tween(380), label = "Artwork palette")
    return drawBehind {
        drawRect(Brush.radialGradient(listOf(tint.value, surface), radius = size.maxDimension.coerceAtLeast(1f) * .68f))
    }
}

@Composable
fun DesktopArtwork(
    painter: Painter, pixels: Size, state: DesktopArtworkState, zoom: ZoomState,
    active: Boolean, enabled: Boolean, description: String, onTap: () -> Unit,
    modifier: Modifier = Modifier, framed: Boolean = true, onFavorite: ((Offset) -> Unit)? = null,
    imageUrl: String,
    decorate: @Composable (Modifier) -> Modifier = { it }
) {
    val density = LocalDensity.current
    // A neighbouring page may receive pointer events before its full image is ready.
    val tap by rememberUpdatedState(if (enabled) onTap else null)
    BoxWithConstraints(modifier.fillMaxSize().clipToBounds(), contentAlignment = Alignment.Center) {
        val viewport = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        val frame = artworkFrame(pixels, viewport, density.density, state.mode, framed)
        if (!frame.hasPixels()) return@BoxWithConstraints
        val base = frame.width / pixels.width
        if (active) {
            DisposableEffect(state, zoom) {
                state.zoom = zoom
                onDispose { if (state.zoom === zoom) state.zoom = null }
            }
            SideEffect { state.base = base }
        }
        // Window resizing, toggling the rail and opening Info can change the frame every tick.
        // Only a new image or an explicit scale selection should reset a manual zoom.
        var initialized by remember(zoom, imageUrl, active, state.revision) { mutableStateOf(false) }
        LaunchedEffect(zoom, imageUrl, frame, state.revision, active) {
            if (initialized && active && onFavorite != null &&
                (state.mode != ArtworkScale.Actual || zoom.scale > 1f)) {
                zoom.resizeArtwork(frame)
                return@LaunchedEffect
            }
            // The zoom viewport and the visible image must agree on the unzoomed bounds.
            zoom.setContentSize(frame, allowUpscaling = false)
            zoom.reset()
            if (active && state.mode == ArtworkScale.Actual && base < 1f) {
                zoom.changeScaleAtCenter((1f / base).coerceAtMost(zoom.maxScale), snap())
            }
            initialized = true
        }
        val magnified by remember(zoom) { derivedStateOf { zoom.scale > 1f } }
        val wheel = artworkWheel(zoom, enabled && (onFavorite == null || !framed || magnified))
        Box(Modifier.fillMaxSize().then(wheel).zoomable(zoom, zoomEnabled = enabled,
            enableOneFingerZoom = onFavorite == null, panWhileHeld = onFavorite != null,
            scrollGesturePropagation = if (onFavorite != null) ScrollGesturePropagation.NotZoomed
                else ScrollGesturePropagation.ContentEdge,
            onTap = { tap?.invoke() },
            onDoubleTap = { position ->
                if (enabled) {
                    if (onFavorite != null) onFavorite(position) else zoom.zoomOnDoubleTap(position)
                }
            }), contentAlignment = Alignment.Center) {
            val bounds = with(density) { Modifier.size(frame.width.toDp(), frame.height.toDp()) }
            val border = if (framed && !magnified)
                Modifier.shadow(10.dp, RoundedCornerShape(10.dp), clip = true) else Modifier
            Image(painter, description, decorate(bounds).then(border)
                .desktopPhoto(imageUrl, painter, active && enabled, !magnified), contentScale = ContentScale.Fit)
        }
    }
}

fun DesktopArtworkState.handleArtworkZoom(key: Key, scope: CoroutineScope): Boolean {
    val current = zoom ?: return false
    when (key) {
        Key.Zero -> select(ArtworkScale.Auto)
        Key.Minus, Key.Equals, Key.Plus -> {
            val factor = if (key == Key.Minus) .8f else 1.25f
            scope.launch { current.changeScaleAtCenter((current.scale * factor).coerceIn(1f, current.maxScale)) }
        }
        else -> return false
    }
    return true
}

@Composable
fun artworkWheel(zoom: ZoomState, enabled: Boolean): Modifier {
    val scope = rememberCoroutineScope()
    return if (enabled) Modifier.pointerInput(zoom) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val keys = event.keyboardModifiers
                if (event.type != PointerEventType.Scroll || keys.isCtrlPressed ||
                    keys.isMetaPressed || keys.isAltPressed) continue
                val change = event.changes.firstOrNull() ?: continue
                val delta = change.scrollDelta
                if (change.isConsumed || abs(delta.y) <= abs(delta.x)) continue
                val units = event.artworkWheelUnits(delta.y)
                val position = change.position
                change.consume()
                scope.launch(start = CoroutineStart.UNDISPATCHED) {
                    zoom.applyWheelDelta(units, position)
                }
            }
        }
    } else Modifier
}

internal expect fun PointerEvent.artworkWheelUnits(deltaY: Float): Float
