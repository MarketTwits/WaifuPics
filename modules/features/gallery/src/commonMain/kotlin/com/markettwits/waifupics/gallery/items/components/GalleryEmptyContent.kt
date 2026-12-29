package com.markettwits.waifupics.gallery.items.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.markettwits.core_ui.components.design.WaifuActionButton
import com.markettwits.core_ui.components.design.WaifuTextButton
import com.markettwits.theme.components.WaifuSpacing
import com.markettwits.waifupics.gallery.items.components.empty_item.EmptyGalleryItem
import com.markettwits.waifupics.gallery.items.model.*
import com.markettwits.waifupics.gallery.items.viewmodel.GalleryViewModel
import org.jetbrains.compose.resources.stringResource
import waifupics.modules.features.gallery.generated.resources.*

@Composable
internal fun BoxScope.GalleryEmptyContent(
    state: ImageFavoriteUiState,
    query: GalleryQuery?,
    active: GalleryCollection?,
    hidden: Boolean,
    hiddenCount: Int,
    viewModel: GalleryViewModel,
    changeQuery: (GalleryQuery?) -> Unit,
    onAdd: () -> Unit,
    onUnlock: () -> Unit,
    onCache: () -> Unit,
) {
    if (state is ImageFavoriteUiState.Error) {
        Column(Modifier.align(Alignment.Center).navigationBarsPadding().verticalScroll(rememberScrollState())
            .padding(WaifuSpacing.content),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(WaifuSpacing.small)) {
            Text(stringResource(Res.string.gallery_load_failed),
                style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            WaifuTextButton(onClick = viewModel::favoriteImages) { Text(stringResource(Res.string.gallery_retry)) }
        }
    } else if (query?.isEmpty == false) {
        Column(Modifier.align(Alignment.Center).imePadding().verticalScroll(rememberScrollState())
            .padding(WaifuSpacing.content), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(WaifuSpacing.small)) {
            Text(stringResource(Res.string.gallery_no_results), color = MaterialTheme.colorScheme.onSurfaceVariant)
            val search = query
            WaifuTextButton(onClick = { changeQuery(if (search.hasFilters) search.withoutFilters() else GalleryQuery()) }) {
                Text(stringResource(if (search.hasFilters) Res.string.gallery_reset_filters else Res.string.gallery_reset_search))
            }
        }
    } else if (active != null) {
        Column(Modifier.align(Alignment.Center).navigationBarsPadding().verticalScroll(rememberScrollState())
            .padding(WaifuSpacing.content), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(WaifuSpacing.small)) {
            Box(Modifier.size(98.dp).background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
                contentAlignment = Alignment.Center) {
                Box(Modifier.size(60.dp).graphicsLayer { rotationZ = -12f }
                    .background(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.shapes.large))
                Icon(Icons.Outlined.PhotoLibrary, null, Modifier.size(42.dp),
                    tint = MaterialTheme.colorScheme.onSecondaryContainer)
            }
            Text(active.label(), style = MaterialTheme.typography.headlineSmall, maxLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Text(stringResource(Res.string.album_empty), style = MaterialTheme.typography.titleMedium)
            if (active.album != null) {
                Text(stringResource(Res.string.album_empty_hint), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                WaifuActionButton(stringResource(Res.string.album_add), { onAdd() })
            }
            WaifuTextButton(onClick = { viewModel.openCollection(null) }) { Text(stringResource(Res.string.album_show_all)) }
        }
    } else if (hidden) {
        Text(stringResource(Res.string.gallery_hidden, 0), Modifier.align(Alignment.Center))
    } else {
        Column(Modifier.align(Alignment.Center).navigationBarsPadding().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally) {
            if (hiddenCount > 0) {
                WaifuTextButton(onClick = { onUnlock() }) {
                    Text(stringResource(Res.string.gallery_hidden, hiddenCount))
                }
            } else EmptyGalleryItem()
            WaifuTextButton(onClick = { onCache() }) {
                Text(stringResource(Res.string.gallery_cache))
            }
        }
    }
}
