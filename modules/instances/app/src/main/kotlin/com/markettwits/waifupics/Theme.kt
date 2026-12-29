package com.markettwits.waifupics

import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge

internal fun ComponentActivity.enableEdgeToEdgeWithSafeArea(isDarkTheme: Boolean, imageViewer: Boolean = false) {
    val style = if (isDarkTheme || imageViewer) {
        SystemBarStyle.dark(Color.TRANSPARENT)
    } else {
        // Older devices lack dark navigation icons and need a contrasting scrim.
        SystemBarStyle.light(Color.TRANSPARENT, Color.argb(128, 0, 0, 0))
    }
    enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
}
