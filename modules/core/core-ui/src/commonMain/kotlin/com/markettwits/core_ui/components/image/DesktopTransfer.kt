package com.markettwits.core_ui.components.image

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter

interface DesktopTransfer {
    fun activate(url: String): () -> Unit
    fun drag(url: String, painter: Painter): Modifier
}

val LocalDesktopTransfer = staticCompositionLocalOf<DesktopTransfer?> { null }

@Composable
fun Modifier.desktopPhoto(url: String, painter: Painter, active: Boolean, draggable: Boolean): Modifier {
    val transfer = LocalDesktopTransfer.current ?: return this
    if (!active) return this
    DisposableEffect(transfer, url) {
        val release = transfer.activate(url)
        onDispose(release)
    }
    return if (draggable) then(transfer.drag(url, painter)) else this
}
