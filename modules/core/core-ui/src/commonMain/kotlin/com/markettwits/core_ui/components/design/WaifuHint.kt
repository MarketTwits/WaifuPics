package com.markettwits.core_ui.components.design

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon

/** Installed by the native desktop entry point only. Leave browser accelerators alone. */
val LocalDesktopShortcuts = staticCompositionLocalOf { false }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WaifuHint(text: String, content: @Composable () -> Unit) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
        tooltip = { PlainTooltip { Text(text) } },
        modifier = Modifier.pointerHoverIcon(PointerIcon.Hand),
        state = rememberTooltipState(),
        content = content
    )
}
