package com.markettwits.waifupics.gallery.item.components.bottomBar

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.markettwits.core_ui.components.design.WaifuActionTile
import com.markettwits.theme.components.BlackScrim
import com.markettwits.theme.components.WaifuSpacing
import com.markettwits.waifupics.gallery.item.components.filmstrip.GalleryFilmstrip
import com.markettwits.waifupics.gallery.items.model.ImageFavoriteUi
import org.jetbrains.compose.resources.stringResource
import waifupics.modules.features.gallery.generated.resources.*

@Composable
internal fun BoxScope.BottomBarScreenImage(showUI: Boolean, images: List<ImageFavoriteUi>, selectedIndex: Int,
    onPreview: (Int?) -> Unit, onSelect: (Int, Boolean) -> Unit, actionsEnabled: Boolean,
    onClickShareImage: () -> Unit, onClickDeleteImage: () -> Unit, onHeightChanged: (Dp) -> Unit = {},
    matte: Boolean = false, showFilmstrip: Boolean = true) {
    val density = LocalDensity.current
    LaunchedEffect(showUI) { if (!showUI) onHeightChanged(0.dp) }
    val footer = if (matte) Modifier.padding(horizontal = 12.dp).widthIn(max = 640.dp) else Modifier
    AnimatedVisibility(visible = showUI, modifier = Modifier.align(Alignment.BottomCenter).then(footer).fillMaxWidth()
        .onSizeChanged { onHeightChanged(if (showUI) with(density) { it.height.toDp() } else 0.dp) },
        enter = fadeIn(tween(220)) + slideInVertically(tween(220)) { it / 3 },
        exit = fadeOut(tween(140)) + slideOutVertically(tween(140)) { it / 3 }) {
        val background = if (matte) Modifier.clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainer)
        else Modifier.background(Brush.verticalGradient(listOf(Color.Transparent, BlackScrim)))
        Column(Modifier.fillMaxWidth().then(background)
            .navigationBarsPadding().padding(top = WaifuSpacing.small, bottom = WaifuSpacing.small)) {
            if (showFilmstrip) GalleryFilmstrip(images, selectedIndex, onPreview, onSelect)
            Row(Modifier.fillMaxWidth().padding(horizontal = WaifuSpacing.screen),
                horizontalArrangement = Arrangement.spacedBy(WaifuSpacing.content, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically) {
                WaifuActionTile(stringResource(Res.string.share), Icons.Outlined.Share, onClickShareImage,
                    Modifier.weight(1f), enabled = actionsEnabled, overlay = !matte)
                WaifuActionTile(stringResource(Res.string.delete), Icons.Outlined.DeleteOutline, onClickDeleteImage,
                    Modifier.weight(1f), enabled = actionsEnabled, destructive = true, overlay = !matte)
            }
        }
    }
}
