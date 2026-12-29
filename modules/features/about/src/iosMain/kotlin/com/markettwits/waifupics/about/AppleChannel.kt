package com.markettwits.waifupics.about

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import platform.Foundation.NSBundle

@Composable
internal actual fun rememberChannel(): Channel = remember {
    if (NSBundle.mainBundle.appStoreReceiptURL?.lastPathComponent == "sandboxReceipt") {
        Channel.External("Open TestFlight", "itms-beta://")
    } else {
        Channel.External("App Store updates", "itms-apps://apps.apple.com/account/updates")
    }
}

@Composable
internal actual fun ObserveConnection(updates: Updates) = Unit
