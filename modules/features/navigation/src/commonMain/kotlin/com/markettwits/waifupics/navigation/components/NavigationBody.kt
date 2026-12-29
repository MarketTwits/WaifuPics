package com.markettwits.waifupics.navigation.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.markettwits.theme.components.WaifuSpacing
import com.markettwits.theme.components.WaifuSize
import com.markettwits.waifupics.navigation.model.NavigationItem

@Composable
fun NavigationBody(modifier: Modifier = Modifier, contentPadding: PaddingValues = PaddingValues(0.dp),
    selectedTitle: String = "Home", onClick: (NavigationItem) -> Unit) {
    ModalDrawerSheet(modifier = modifier.width(264.dp),
        drawerContainerColor = MaterialTheme.colorScheme.surface,
        drawerContentColor = MaterialTheme.colorScheme.onSurface,
        windowInsets = WindowInsets(0, 0, 0, 0)) {
        Column(Modifier.padding(contentPadding).verticalScroll(rememberScrollState())
            .padding(horizontal = WaifuSpacing.item, vertical = WaifuSpacing.small),
            verticalArrangement = Arrangement.spacedBy(WaifuSpacing.small)) {
            Text("Menu", Modifier.padding(horizontal = WaifuSpacing.small),
                style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.secondary)
            ThemeToggle()
            navigationItems.forEach { item ->
                NavigationDrawerItem(
                    label = { Text(item.title, style = MaterialTheme.typography.titleMedium) },
                    badge = { UpdateBadge(item) },
                    selected = selectedTitle == item.title,
                    onClick = { onClick(item) },
                    shape = MaterialTheme.shapes.medium,
                    icon = { Icon(item.icon(), null, Modifier.size(WaifuSize.overlayIcon)) }
                )
            }
        }
    }
}

internal val navigationItems = listOf(NavigationItem.Home(), NavigationItem.Favorite(), NavigationItem.About())

val LocalUpdateAvailable = compositionLocalOf { false }

@Composable
internal fun UpdateBadge(item: NavigationItem) {
    if (item is NavigationItem.About && LocalUpdateAvailable.current) {
        Badge(Modifier.size(10.dp).semantics { contentDescription = "Update available" },
            containerColor = MaterialTheme.colorScheme.primary)
    }
}
