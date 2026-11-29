package com.markettwits.waifupics.navigation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import com.markettwits.theme.components.WaifuSize
import com.markettwits.theme.components.WaifuSpacing
import com.markettwits.waifupics.navigation.model.NavigationItem

/** Permanent large-screen navigation using the same drawer-item language as the compact menu. */
@Composable
internal fun WaifuNavigationRail(
    selectedTitle: String,
    dark: Boolean,
    themeSwitchEnabled: Boolean,
    onNavigate: (NavigationItem) -> Unit,
    onChangeTheme: (Offset?) -> Unit,
) {
    var themeButtonCenter by remember { mutableStateOf<Offset?>(null) }
    Surface(
        modifier = Modifier.width(264.dp).fillMaxHeight(),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            Modifier.fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = WaifuSpacing.item, vertical = WaifuSpacing.small),
            verticalArrangement = Arrangement.spacedBy(WaifuSpacing.small),
        ) {
            Text(
                "Menu",
                Modifier.padding(horizontal = WaifuSpacing.small),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.secondary,
            )
            IconButton(
                onClick = { onChangeTheme(themeButtonCenter) },
                enabled = themeSwitchEnabled,
                modifier = Modifier.onGloballyPositioned {
                    themeButtonCenter = it.boundsInWindow().center
                },
            ) {
                Icon(
                    if (dark) Icons.Default.DarkMode else Icons.Default.LightMode,
                    contentDescription = if (dark) "Switch to light theme" else "Switch to dark theme",
                    modifier = Modifier.size(WaifuSize.overlayIcon),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            navigationItems.forEach { item ->
                NavigationDrawerItem(
                    label = { Text(item.title, style = MaterialTheme.typography.titleMedium) },
                    selected = selectedTitle == item.title,
                    onClick = { onNavigate(item) },
                    shape = MaterialTheme.shapes.medium,
                    icon = { Icon(item.icon(), null, Modifier.size(WaifuSize.overlayIcon)) },
                )
            }
        }
    }
    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}
