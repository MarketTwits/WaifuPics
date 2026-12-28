package com.markettwits.waifupics.random.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.markettwits.core_ui.components.design.WaifuActionButton
import com.markettwits.core_ui.components.design.WaifuActionStyle
import com.markettwits.core_ui.components.design.WaifuShareAnchor
import com.markettwits.waifupics.random.components.bottom_info.BottomImageInfo
import com.markettwits.waifupics.random.components.image_state.ImageState
import com.markettwits.waifupics.random.model.RandomImageState
import org.jetbrains.compose.resources.stringResource
import waifupics.modules.features.random.image.generated.resources.*

@Composable
internal fun FeedSupportingPane(
    image: RandomImageState.Success?,
    loadedImage: ImageState.Success?,
    isFavorite: Boolean,
    actionsReady: Boolean,
    isLoadingNext: Boolean,
    onInfo: () -> Unit,
    onFavorite: () -> Unit,
    onShare: () -> Unit,
    onShareImage: () -> Unit,
    onShareLink: () -> Unit,
    onNext: () -> Unit,
    onFilter: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(modifier, shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (image != null) {
                Text(stringResource(Res.string.image_information), style = MaterialTheme.typography.titleLarge)
                BottomImageInfo(
                    modifier = Modifier.fillMaxWidth(),
                    imageData = image.imageData,
                    colorPalette = image.colorPalette,
                    loadedImage = loadedImage,
                    compact = false,
                    infoEnabled = actionsReady,
                    onInfo = onInfo
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            WaifuActionButton(stringResource(if (isLoadingNext) Res.string.loading_more_images else Res.string.next_image),
                onNext, Modifier.fillMaxWidth(), Icons.AutoMirrored.Filled.ArrowForward,
                enabled = actionsReady && !isLoadingNext, style = WaifuActionStyle.Primary)
            WaifuActionButton(stringResource(if (isFavorite) Res.string.remove_favorite else Res.string.add_favorite),
                onFavorite, Modifier.fillMaxWidth(), if (isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                enabled = actionsReady && loadedImage != null)
            val canShare = actionsReady && loadedImage != null
            WaifuShareAnchor(canShare, onShare, onShareImage, onShareLink) { anchor, click, _ ->
                WaifuActionButton(stringResource(Res.string.share_image), click, anchor.fillMaxWidth(),
                    Icons.Outlined.Share, enabled = canShare)
            }
            WaifuActionButton(stringResource(Res.string.age_rating_filters), onFilter, Modifier.fillMaxWidth(),
                Icons.Outlined.FilterList, style = WaifuActionStyle.Outlined)
        }
    }
}
