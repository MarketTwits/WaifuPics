package com.markettwits.waifupics.about

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.browser.window
import org.w3c.dom.events.Event

@Composable
internal actual fun rememberChannel(): Channel {
    val browser = remember {
        object : Channel.Browser {
            override var status by mutableStateOf("idle")
            override fun check() { window.dispatchEvent(Event("waifu-check")) }
            override fun restart() { window.dispatchEvent(Event("waifu-restart")) }
        }
    }
    DisposableEffect(browser) {
        val events = listOf("available", "checking", "current", "failed", "restarting")
        val listener: (Event) -> Unit = { browser.status = it.type.removePrefix("waifu-") }
        events.forEach { window.addEventListener("waifu-$it", listener) }
        window.dispatchEvent(Event("waifu-listen"))
        onDispose { events.forEach { window.removeEventListener("waifu-$it", listener) } }
    }
    return browser
}

@Composable
internal actual fun ObserveConnection(updates: Updates) = Unit
