package com.markettwits.waifupics.gallery.items.components.allert_dialog

import androidx.compose.runtime.Composable
import android.app.KeyguardManager
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

@Composable
internal actual fun rememberHiddenAccess(): HiddenAccess? {
    val context = LocalContext.current
    if (Build.VERSION.SDK_INT < 30) return null
    return remember(context) {
        val prefs = context.getSharedPreferences("hidden-access", 0)
        object : HiddenAccess {
            override val enabled get() = prefs.getBoolean("required", false)
            override val available get() = context.getSystemService(KeyguardManager::class.java).isDeviceSecure
            override fun setRequired(required: Boolean) {
                check(prefs.edit().putBoolean("required", required).commit())
            }

            override suspend fun authenticate(reason: String) = suspendCancellableCoroutine { continuation ->
                val signal = CancellationSignal()
                continuation.invokeOnCancellation { signal.cancel() }
                BiometricPrompt.Builder(context)
                    .setTitle(reason)
                    .setAllowedAuthenticators(Authenticators.BIOMETRIC_STRONG or Authenticators.DEVICE_CREDENTIAL)
                    .build().authenticate(signal, context.mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                            if (continuation.isActive) continuation.resume(true)
                        }
                        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                            if (continuation.isActive) continuation.resume(false)
                        }
                    })
            }
        }
    }
}
