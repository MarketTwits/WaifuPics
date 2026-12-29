package com.markettwits.core_ui.components.image

import androidx.compose.ui.input.pointer.PointerEvent
import org.w3c.dom.events.WheelEvent

// Compose forwards DOM deltas verbatim. Normalize a typical wheel notch while keeping fractional gestures.
internal actual fun PointerEvent.artworkWheelUnits(deltaY: Float): Float =
    when ((nativeEvent as? WheelEvent)?.deltaMode) {
        1 -> deltaY / 3f // lines
        2 -> deltaY // pages
        else -> deltaY / 100f // CSS pixels
    }
