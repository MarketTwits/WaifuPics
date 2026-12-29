package com.markettwits.waifupics.gallery.items.components.allert_dialog

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.Foundation.NSUserDefaults
import platform.LocalAuthentication.LAContext
import platform.LocalAuthentication.LAPolicyDeviceOwnerAuthentication
import kotlin.coroutines.resume

@OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
@Composable
internal actual fun rememberHiddenAccess(): HiddenAccess? = remember {
    val prefs = NSUserDefaults.standardUserDefaults
    object : HiddenAccess {
        override val enabled get() = prefs.boolForKey("requireHiddenAccess")
        override val available = LAContext().canEvaluatePolicy(LAPolicyDeviceOwnerAuthentication, null)
        override fun setRequired(required: Boolean) = prefs.setBool(required, "requireHiddenAccess")
        override suspend fun authenticate(reason: String) = suspendCancellableCoroutine { continuation ->
            val context = LAContext()
            continuation.invokeOnCancellation { context.invalidate() }
            context.evaluatePolicy(LAPolicyDeviceOwnerAuthentication, reason) { success, _ ->
                if (continuation.isActive) continuation.resume(success)
            }
        }
    }
}
