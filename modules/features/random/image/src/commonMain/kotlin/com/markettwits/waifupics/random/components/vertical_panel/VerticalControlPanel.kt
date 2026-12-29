package com.markettwits.waifupics.random.components.vertical_panel

import com.markettwits.core_ui.components.guide.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.markettwits.waifupics.random.components.image_state.ImageState
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import waifupics.modules.features.random.image.generated.resources.*

@Composable
fun VerticalControlPanel(
    modifier: Modifier = Modifier,
    imageState: ImageState,
    actionsReady: Boolean,
    showLabels: Boolean = true,
    horizontal: Boolean = false,
    isLoadingNext: Boolean = false,
    isFavorite: Boolean,
    imageId: Int?,
    onClickAddToFavorite: () -> Unit,
    onClickFetchRandomImage: () -> Unit,
    onClickShareImage: () -> Unit,
    onClickFilter: () -> Unit,
) {
    val labelsVisible = showLabels && LocalDensity.current.fontScale <= 1.3f
    val loaded = imageState is ImageState.Success && actionsReady
    val settle = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val heartScale = remember(imageId) { Animatable(1f) }
    var previousFavorite by remember(imageId) { mutableStateOf(isFavorite) }
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(imageId, isFavorite) {
        val wasFavorite = previousFavorite
        previousFavorite = isFavorite
        if (isFavorite && !wasFavorite) {
            haptic.performHapticFeedback(HapticFeedbackType.ToggleOn)
            heartScale.animateTo(1.1f, tween(90))
            heartScale.animateTo(1f, settle)
        } else {
            if (wasFavorite && !isFavorite) haptic.performHapticFeedback(HapticFeedbackType.ToggleOff)
            heartScale.snapTo(1f)
        }
    }
    val actions: @Composable () -> Unit = {
        ActionButton(
            label = if (isFavorite) "Saved" else "Save",
            description = if (isFavorite) "Remove from favorites" else "Add to favorites",
            icon = painterResource(if (isFavorite) Res.drawable.ic_heart_solid else Res.drawable.ic_heart),
            enabled = loaded,
            showLabel = labelsVisible,
            favorite = isFavorite,
            iconScale = heartScale.value,
            onClick = onClickAddToFavorite
        )
        ActionButton("Share", "Share image", painterResource(Res.drawable.ic_share), loaded, showLabel = labelsVisible, onClick = onClickShareImage)
        ActionButton("Next", if (isLoadingNext) stringResource(Res.string.loading_more_images) else "Next image",
            painterResource(Res.drawable.ic_refresh), actionsReady && !isLoadingNext,
            showLabel = labelsVisible, isLoading = isLoadingNext, onClick = onClickFetchRandomImage)
        ActionButton("Filter", "Age rating filters", painterResource(Res.drawable.ic_filter), actionsReady, showLabel = labelsVisible, onClick = onClickFilter)
    }
    val colors = FloatingToolbarDefaults.standardFloatingToolbarColors(
        toolbarContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        toolbarContentColor = MaterialTheme.colorScheme.onSurfaceVariant
    )
    val insets = PaddingValues(if (labelsVisible) 4.dp else 8.dp)
    if (horizontal) {
        HorizontalFloatingToolbar(expanded = true, modifier = modifier, colors = colors, contentPadding = insets,
            shape = FloatingToolbarDefaults.ContainerShape) { actions() }
    } else {
        VerticalFloatingToolbar(expanded = true, modifier = modifier, colors = colors, contentPadding = insets,
            shape = FloatingToolbarDefaults.ContainerShape) { actions() }
    }
}

@Composable
private fun ActionButton(
    label: String,
    description: String,
    icon: Painter,
    enabled: Boolean,
    showLabel: Boolean,
    isLoading: Boolean = false,
    iconScale: Float = 1f,
    favorite: Boolean? = null,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val size = if (showLabel) 56.dp else 48.dp
    val radius by animateDpAsState(
        if (pressed) 10.dp else size / 2,
        MaterialTheme.motionScheme.fastSpatialSpec(), label = "Action corners"
    )
    val colors = MaterialTheme.colorScheme
    val foreground = when (favorite) {
        true -> colors.onPrimaryContainer
        false -> colors.secondary
        null -> colors.onSurfaceVariant
    }
    Surface(
        modifier = Modifier.width(size).heightIn(min = size).guideTarget(Tip.Save, favorite != null).semantics {
            role = Role.Button
            contentDescription = description
            if (favorite != null) selected = favorite
        },
        onClick = onClick, enabled = enabled, interactionSource = interaction,
        shape = RoundedCornerShape(radius),
        color = if (favorite != null) colors.primaryContainer else Color.Transparent,
        contentColor = if (enabled || isLoading) foreground else foreground.copy(alpha = 0.38f)
    ) {
        Column(Modifier.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)) {
            if (isLoading) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
            else Icon(icon, null, Modifier.size(22.dp).graphicsLayer {
                scaleX = iconScale
                scaleY = iconScale
            })
            if (showLabel) Text(label, modifier = Modifier.clearAndSetSemantics {},
                style = MaterialTheme.typography.labelSmallEmphasized, maxLines = 1)
        }
    }
}
