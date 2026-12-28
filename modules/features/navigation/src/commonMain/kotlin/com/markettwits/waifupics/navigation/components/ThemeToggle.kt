package com.markettwits.waifupics.navigation.components

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import com.markettwits.core_ui.provider.ApplicationViewModel
import com.markettwits.theme.components.LocalThemeReveal
import com.markettwits.theme.components.LocalWaifuDarkTheme
import com.markettwits.theme.components.WaifuSize
import com.markettwits.waifupics.navigation.viewmodel.NavigationViewModel
import com.markettwits.waifupics.settings.params.ColorTheme

@Composable
internal fun ThemeToggle() {
    val model = ApplicationViewModel<NavigationViewModel>()
    val failed by model.themeWriteFailed.collectAsState()
    val reveal = LocalThemeReveal.current
    val dark = LocalWaifuDarkTheme.current
    val haptic = LocalHapticFeedback.current
    var center by remember { mutableStateOf<Offset?>(null) }
    IconButton(
        modifier = Modifier.onGloballyPositioned { center = it.boundsInWindow().center },
        enabled = reveal?.isAnimating != true,
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
            val toggle = { model.setTheme(if (dark) ColorTheme.LightTheme else ColorTheme.DarkTheme) }
            if (reveal == null) toggle() else reveal.changeTheme(center, toggle)
        }
    ) {
        Icon(if (dark) Icons.Default.DarkMode else Icons.Default.LightMode,
            contentDescription = if (dark) "Switch to light theme" else "Switch to dark theme",
            modifier = Modifier.size(WaifuSize.overlayIcon), tint = MaterialTheme.colorScheme.primary)
    }
    if (failed) Text("Could not save theme. Try again.", color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodySmall)
}
