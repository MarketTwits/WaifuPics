package com.markettwits.waifupics.app

import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.window.MenuBar
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.markettwits.core_ui.components.image.LocalDesktopTransfer
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.input.key.*
import androidx.compose.runtime.CompositionLocalProvider
import com.markettwits.core_ui.components.design.LocalDesktopShortcuts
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

    val mac = System.getProperty("os.name").startsWith("Mac")
    if (mac) System.setProperty("apple.laf.useScreenMenuBar", "true")
    JVMExceptionWindowHandler()
    DefaultWaifuPicsApp()
    application {
        val state = rememberDesktopWindow()
        val scope = rememberCoroutineScope()
        val transfer = remember(scope) { PhotoTransfer(scope) }
        val toggleFullscreen = {
            state.placement = if (state.placement == WindowPlacement.Fullscreen)
                WindowPlacement.Floating else WindowPlacement.Fullscreen
        }
        Window(
            title = "WaifuPics",
            state = state,
            onPreviewKeyEvent = { event ->
                if (event.key == Key.F11 && !event.isCtrlPressed && !event.isMetaPressed && !event.isAltPressed) {
                    if (event.type == KeyEventType.KeyUp) {
                        toggleFullscreen()
                    }
                    true
                } else false
            },
            icon = appIcon,
            onCloseRequest = { exitApplication() }
        ) {
            MenuBar {
                Menu("File") {
                    Item("Close Window", shortcut = KeyShortcut(Key.W, meta = mac, ctrl = !mac),
                        onClick = ::exitApplication)
                }
                Menu("Edit") {
                    Item("Copy Image", enabled = transfer.current != null && !transfer.copying,
                        shortcut = KeyShortcut(Key.C, meta = mac, ctrl = !mac), onClick = transfer::copy)
                }
                Menu("View") {
                    Item(if (state.placement == WindowPlacement.Fullscreen) "Exit Full Screen" else "Enter Full Screen",
                        onClick = toggleFullscreen)
                    Item("Minimize", shortcut = KeyShortcut(Key.M, meta = mac, ctrl = !mac),
                        onClick = { state.isMinimized = true })
                }
            }
            SetContentLocal({}) {
                CompositionLocalProvider(LocalDesktopShortcuts provides true, LocalDesktopTransfer provides transfer) {
                    MainScreen(limitArtworkToSource = true)
                    if (transfer.error) AlertDialog(
                        onDismissRequest = { transfer.error = false },
                        title = { Text("Could not prepare image") },
                        text = { Text("Check your connection or try a different image.") },
                        confirmButton = { TextButton({ transfer.error = false }) { Text("OK") } }
                    )
                }
            }
        }
    }
}
