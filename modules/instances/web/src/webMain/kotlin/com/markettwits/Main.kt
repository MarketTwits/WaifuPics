package com.markettwits

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.ExperimentalComposeUiApi
import kotlinx.browser.window
import org.w3c.dom.events.Event
import androidx.compose.ui.window.ComposeViewport
import com.markettwits.core_ui.provider.SetContentLocal
import com.markettwits.waifupics.root.core.DefaultWaifuPicsApp
import com.markettwits.waifupics.root.core.MainScreen

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    val offline = !window.navigator.onLine
    val restartKey = "waifu-restart-route"
    val restore = runCatching {
        window.sessionStorage.getItem(restartKey).also { window.sessionStorage.removeItem(restartKey) }
    }.getOrNull()
    DefaultWaifuPicsApp()
    ComposeViewport {
        LaunchedEffect(Unit) {
            withFrameNanos { }
            window.dispatchEvent(Event("waifu-ready"))
        }
        SetContentLocal({}) {
            MainScreen(limitArtworkToSource = true,
                startInGallery = restore == "gallery" || (restore == null && offline),
                startInAbout = restore == "about",
                onWebRestart = { route ->
                    try {
                        window.sessionStorage.setItem(restartKey, route)
                    } catch (_: Throwable) {
                        // Storage may be disabled. The update can still restart on the default route.
                    }
                })
        }
    }
}
