package com.markettwits.core_ui.components.image

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.unit.dp
import com.markettwits.core_ui.components.design.LocalDesktopShortcuts
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** Observe touches without consuming gestures. Never remove desktop keyboard focus on a timer. */
@Composable
fun Modifier.viewerIdleTimeout(owner: Any, enabled: Boolean, hide: () -> Unit): Modifier {
    if (LocalDesktopShortcuts.current) return this
    val timeout = LocalAccessibilityManager.current?.calculateRecommendedTimeoutMillis(
        6000L, containsIcons = true, containsText = true, containsControls = true
    ) ?: 6000L
    var touching by remember { mutableStateOf(false) }
    val onHide by rememberUpdatedState(hide)
    LaunchedEffect(owner, enabled, touching, timeout) {
        if (enabled && !touching) {
            delay(timeout)
            onHide()
        }
    }
    // Keep this node attached while the gesture hides the controls. Removing an
    // ancestor mid-drag can cancel the viewer's swipe-to-dismiss pointer stream.
    return pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) touching = awaitPointerEvent(PointerEventPass.Initial).changes.any { it.pressed }
        }
    }
}

@Composable
fun BoxScope.ZoomIndicator(scale: Float) {
    if (scale <= 1.01f) return
    Surface(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 72.dp),
        shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surface.copy(alpha = .94f),
        contentColor = MaterialTheme.colorScheme.secondary) {
        val label = (scale * 10).roundToInt()
        Text("${label / 10}.${label % 10}×", Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelMedium)
    }
}
