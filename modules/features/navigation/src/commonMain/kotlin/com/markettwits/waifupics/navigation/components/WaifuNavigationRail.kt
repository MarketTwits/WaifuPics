package com.markettwits.waifupics.navigation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import com.markettwits.core_ui.components.design.LocalDesktopShortcuts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.markettwits.theme.components.WaifuSize
import com.markettwits.theme.components.WaifuSpacing
import com.markettwits.waifupics.navigation.model.NavigationItem

/** Permanent large-screen navigation using the same drawer-item language as the compact menu. */
@Composable
internal fun WaifuNavigationRail(
    selectedTitle: String,
    onNavigate: (NavigationItem) -> Unit,
) {
    val desktop = LocalDesktopShortcuts.current
    Surface(
        modifier = Modifier.width(if (desktop) 204.dp else 264.dp).fillMaxHeight(),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            Modifier.fillMaxHeight()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = WaifuSpacing.item, vertical = WaifuSpacing.small),
            verticalArrangement = Arrangement.spacedBy(WaifuSpacing.small),
        ) {
            if (desktop) {
                Row(Modifier.padding(start = 10.dp, top = 4.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("Menu", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.secondary)
                    ThemeToggle()
                }
            } else {
                Text("Menu", Modifier.padding(horizontal = WaifuSpacing.small),
                    style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.secondary)
                ThemeToggle()
            }
            navigationItems.forEach { item ->
                NavigationDrawerItem(
                    label = { Text(item.title, style = MaterialTheme.typography.titleMedium) },
                    badge = { UpdateBadge(item) },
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
