package com.markettwits.waifupics.app

import androidx.compose.runtime.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.*
import com.markettwits.waifupics.paths.dataDirectory
import java.awt.GraphicsEnvironment
import java.awt.Rectangle
import java.awt.Toolkit
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collectLatest

internal fun restoreBounds(saved: Rectangle?, screens: List<Rectangle>): Rectangle? {
    if (saved == null || saved.width <= 0 || saved.height <= 0) return null
    val screen = screens.filter { it.intersects(saved) }
        .maxByOrNull { it.intersection(saved).run { width.toLong() * height } } ?: return null
    val width = saved.width.coerceAtLeast(360).coerceAtMost(screen.width)
    val height = saved.height.coerceAtLeast(320).coerceAtMost(screen.height)
    return Rectangle(saved.x.coerceIn(screen.x, screen.x + screen.width - width),
        saved.y.coerceIn(screen.y, screen.y + screen.height - height), width, height)
}

private fun screens() = GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.map { device ->
    val config = device.defaultConfiguration
    val insets = Toolkit.getDefaultToolkit().getScreenInsets(config)
    config.bounds.run {
        Rectangle(x + insets.left, y + insets.top,
            width - insets.left - insets.right, height - insets.top - insets.bottom)
    }
}

@Composable
internal fun rememberDesktopWindow(): WindowState {
    val file = remember { File(dataDirectory("com.markettwits.waifupics"), "window.txt") }
    val start = remember {
        val saved = runCatching {
            val (x, y, width, height) = file.readText().trim().split(',').map(String::toInt)
            Rectangle(x, y, width, height)
        }.getOrNull()
        restoreBounds(saved, screens())
    }
    val state = rememberWindowState(
        position = start?.let { WindowPosition(it.x.dp, it.y.dp) } ?: WindowPosition.PlatformDefault,
        width = (start?.width ?: 1120).dp, height = (start?.height ?: 760).dp
    )
    LaunchedEffect(state) {
        snapshotFlow {
            val position = state.position
            val size = state.size
            if (state.placement == WindowPlacement.Floating && !state.isMinimized && position.isSpecified) {
                listOf(position.x, position.y, size.width, size.height).joinToString(",") { it.value.toInt().toString() }
            } else null
        }.collectLatest { values ->
            if (values != null) {
                delay(300)
                withContext(Dispatchers.IO) {
                    try {
                        file.writeText(values)
                    } catch (_: java.io.IOException) {
                        // Read-only profiles can still use the window.
                    }
                }
            }
        }
    }
    return state
}
