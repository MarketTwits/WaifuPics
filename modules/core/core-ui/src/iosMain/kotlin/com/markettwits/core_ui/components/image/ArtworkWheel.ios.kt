package com.markettwits.core_ui.components.image

import androidx.compose.ui.input.pointer.PointerEvent

internal actual fun PointerEvent.artworkWheelUnits(deltaY: Float): Float = deltaY
