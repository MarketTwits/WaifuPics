package com.markettwits.waifupics.app

import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.input.key.*
import androidx.compose.runtime.CompositionLocalProvider
import com.markettwits.core_ui.components.design.LocalDesktopShortcuts
import androidx.compose.ui.window.rememberWindowState
import androidx.compose.ui.window.application
import com.markettwits.core_ui.provider.SetContentLocal
import com.markettwits.waifupics.root.core.DefaultWaifuPicsApp
import com.markettwits.waifupics.root.core.MainScreen
import javax.imageio.ImageIO

private val appIcon by lazy {
    val image = object {}.javaClass.getResourceAsStream("/WaifuPics.png")
        ?.use(ImageIO::read)
        ?: error("Missing desktop app icon resource: WaifuPics.png")
    BitmapPainter(image.toComposeImageBitmap())
}

fun main() {

    JVMExceptionWindowHandler()
    DefaultWaifuPicsApp()
    application {
        val state = rememberWindowState(width = 1120.dp, height = 760.dp)
        Window(
            title = "WaifuPics",
            state = state,
            onPreviewKeyEvent = { event ->
                if (event.key == Key.F11 && !event.isCtrlPressed && !event.isMetaPressed && !event.isAltPressed) {
                    if (event.type == KeyEventType.KeyUp) {
                        state.placement = if (state.placement == WindowPlacement.Fullscreen)
                            WindowPlacement.Floating else WindowPlacement.Fullscreen
                    }
                    true
                } else false
            },
            icon = appIcon,
            onCloseRequest = { exitApplication() }
        ) {
            SetContentLocal({}) {
                CompositionLocalProvider(LocalDesktopShortcuts provides true) {
                    MainScreen(limitArtworkToSource = true)
                }
            }
        }
    }
}
