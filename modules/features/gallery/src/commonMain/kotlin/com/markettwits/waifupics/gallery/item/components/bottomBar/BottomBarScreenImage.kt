package com.markettwits.waifupics.gallery.item.components.bottomBar

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.markettwits.waifupics.gallery.common.GalleryActionBar
import com.markettwits.theme.components.BlackScrim
import com.markettwits.theme.components.WaifuSpacing
import com.markettwits.waifupics.gallery.item.components.filmstrip.GalleryFilmstrip
import com.markettwits.waifupics.gallery.items.model.ImageFavoriteUi

@Composable
internal fun BoxScope.BottomBarScreenImage(showUI: Boolean, retryGeneration: Int, images: List<ImageFavoriteUi>, selectedIndex: Int,
    onPreview: (Int?) -> Unit, onSelect: (Int, Boolean) -> Unit, actionsEnabled: Boolean,
    onAlbums: () -> Unit, inAlbum: Boolean,
    onShareOriginal: () -> Unit, onShareLink: () -> Unit,
    onClickShareImage: () -> Unit, onClickDeleteImage: () -> Unit, onHeightChanged: (Dp) -> Unit = {},
    matte: Boolean = false, showFilmstrip: Boolean = true) {
    val density = LocalDensity.current
    var height by remember { mutableStateOf(0.dp) }
    LaunchedEffect(showUI, height) { onHeightChanged(if (showUI) height else 0.dp) }
    val motion = MaterialTheme.motionScheme
    AnimatedVisibility(
        visible = showUI,
        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
            .onSizeChanged { height = with(density) { it.height.toDp() } },
        enter = fadeIn(motion.fastEffectsSpec()) + slideInVertically(motion.defaultSpatialSpec()) { it / 3 },
        exit = fadeOut(motion.fastEffectsSpec()) + slideOutVertically(motion.fastSpatialSpec()) { it / 3 }
    ) {
        val background = if (matte) Modifier else Modifier.background(
            Brush.verticalGradient(listOf(Color.Transparent, BlackScrim))
        )
        Column(Modifier.fillMaxWidth().then(background).navigationBarsPadding()
            .padding(bottom = WaifuSpacing.small),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (showFilmstrip && images.size > 1) {
                Box(Modifier.widthIn(max = 640.dp)) { GalleryFilmstrip(images, selectedIndex, retryGeneration, onPreview, onSelect) }
            }
            GalleryActionBar(actionsEnabled, inAlbum, onClickShareImage, onAlbums, onClickDeleteImage,
                onShareImage = onShareOriginal, onShareLink = onShareLink,
                modifier = Modifier.padding(horizontal = 12.dp))
        }
    }
}
