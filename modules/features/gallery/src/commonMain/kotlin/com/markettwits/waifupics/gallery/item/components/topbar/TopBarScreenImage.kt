package com.markettwits.waifupics.gallery.item.components.topbar

import com.markettwits.core_ui.components.guide.*
import com.markettwits.core_ui.components.image.DesktopArtworkState
import com.markettwits.core_ui.components.image.ArtworkScaleMenu
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBackIosNew
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material.icons.outlined.ZoomOutMap
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.animation.Crossfade
import com.markettwits.core_ui.components.design.WaifuHint
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import com.markettwits.theme.components.BlackScrim
import org.jetbrains.compose.resources.stringResource
import waifupics.modules.features.gallery.generated.resources.*


@Composable
internal fun BoxScope.TopBarScreenImage(
    showUI: Boolean,
    createdDate : String,
    position: Int,
    total: Int,
    compact: Boolean = false,
    informationEnabled: Boolean = true,
    matte: Boolean = false,
    desktopArtwork: DesktopArtworkState? = null,
    isZoomed: Boolean = false,
    onToggleZoom: (() -> Unit)? = null,
    onClickGoBack : () -> Unit,
    onClickInformation: () -> Unit
) {
    val foreground = if (matte) MaterialTheme.colorScheme.onSurface else Color.White
    val bar = if (matte) Modifier.background(MaterialTheme.colorScheme.surface)
        else Modifier.background(Brush.verticalGradient(0f to BlackScrim, 0.72f to Color.Black.copy(alpha = 0.54f), 1f to Color.Transparent))
    AnimatedVisibility(
        visible = showUI,
        enter = fadeIn(tween(220)) + slideInVertically(tween(220)) { -it / 3 },
        exit = fadeOut(tween(140)) + slideOutVertically(tween(140)) { -it / 3 },
    ) {
        Row(
            bar
                .padding(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding())
                .padding(start = 5.dp, end = 8.dp)
                .padding(top = if (compact) 2.dp else 8.dp, bottom = if (compact) 8.dp else 16.dp)
                .fillMaxWidth()
                .align(Alignment.TopCenter),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            WaifuHint(stringResource(Res.string.close)) {
                IconButton(onClick = onClickGoBack) {
                    Icon(Icons.Default.ArrowBackIosNew, stringResource(Res.string.close), Modifier.size(22.dp), tint = foreground)
                }
            }
            val counter = stringResource(Res.string.gallery_viewer_position, position, total)
            val title = Modifier.weight(1f).padding(horizontal = 12.dp)
            if (compact) {
                Row(title, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(createdDate, Modifier.weight(1f, fill = false), color = foreground,
                        style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(counter, color = foreground, style = MaterialTheme.typography.bodySmall)
                }
            } else Column(title) {
                Text(createdDate, color = foreground, style = MaterialTheme.typography.titleMedium)
                Crossfade(counter, animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(), label = "Photo position") {
                    Text(it, color = foreground.copy(alpha = 0.9f), style = MaterialTheme.typography.bodySmall)
                }
            }
            if (desktopArtwork != null) ArtworkScaleMenu(desktopArtwork)
            else if (onToggleZoom != null) {
                val zoomLabel = stringResource(if (isZoomed) Res.string.gallery_reset_zoom else Res.string.gallery_zoom_in)
                WaifuHint(zoomLabel) {
                    IconButton(onClick = onToggleZoom, enabled = informationEnabled) {
                        Icon(if (isZoomed) Icons.Outlined.ZoomOutMap else Icons.Outlined.ZoomIn,
                            zoomLabel, Modifier.size(22.dp), tint = foreground)
                    }
                }
            }
            WaifuHint(stringResource(Res.string.image_information)) {
                IconButton(onClick = onClickInformation, modifier = Modifier.guideTarget(Tip.Info), enabled = informationEnabled) {
                    Icon(Icons.Default.MoreVert, stringResource(Res.string.image_information), Modifier.size(22.dp),
                        tint = foreground.copy(alpha = if (informationEnabled) 1f else 0.4f))
                }
            }
        }
    }
}
