package com.markettwits.waifupics.gallery.common

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Alignment
import com.markettwits.core_ui.components.design.WaifuShareAnchor
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import waifupics.modules.features.gallery.generated.resources.*

// Keep the corner centres aligned through the fill, hover and pressed states.
private val BarRadius = 24.dp
private val BarInset = 4.dp
private val BarShape = RoundedCornerShape(BarRadius)
private val ActionShape = RoundedCornerShape(BarRadius - BarInset)

private data class GalleryAction(
    val label: String,
    val icon: ImageVector,
    val perform: () -> Unit,
    val description: String = label,
    val destructive: Boolean = false
)

/** The same actions and overflow semantics in the selection and detail views. */
@Composable
internal fun GalleryActionBar(
    enabled: Boolean,
    inAlbum: Boolean,
    onShare: () -> Unit,
    onAlbums: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    onShareImage: () -> Unit,
    onShareLink: (() -> Unit)?,
    onSave: (() -> Unit)? = null
) {
    val inline = LocalWindowInfo.current.containerDpSize.width >= 600.dp &&
        LocalDensity.current.fontScale <= 1.15f
    val actions = listOfNotNull(
        GalleryAction(stringResource(Res.string.share), Icons.Outlined.Share, onShare),
        if (onSave != null) GalleryAction(stringResource(Res.string.gallery_save), Icons.Outlined.Download, onSave) else null,
        GalleryAction(stringResource(Res.string.albums), Icons.Outlined.PhotoLibrary, onAlbums),
        if (inAlbum) GalleryAction(stringResource(Res.string.album_remove), Icons.Outlined.RemoveCircleOutline,
            onDelete, stringResource(Res.string.album_remove_action))
        else GalleryAction(stringResource(Res.string.delete), Icons.Outlined.DeleteOutline,
            onDelete, stringResource(Res.string.gallery_delete_action), destructive = true)
    )
    Surface(
        modifier = modifier.widthIn(max = 520.dp),
        shape = BarShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 4.dp
    ) {
        ButtonGroup(
            modifier = Modifier.padding(BarInset),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            overflowIndicator = { menu ->
                ActionTile(stringResource(Res.string.gallery_more), Icons.Outlined.MoreHoriz, enabled,
                    inline = inline, onClick = menu::show)
            }
        ) {
            actions.forEachIndexed { index, action ->
                customItem(
                    buttonGroupContent = {
                        if (index == 0) {
                            WaifuShareAnchor(enabled, onShare, onShareImage, onShareLink) { anchor, click, hasMenu ->
                                ActionTile(action.label, action.icon, enabled, modifier = anchor,
                                    inline = inline, primary = true, hasMenu = hasMenu, onClick = click)
                            }
                        } else ActionTile(action.label, action.icon, enabled, inline = inline, description = action.description,
                            destructive = action.destructive, onClick = action.perform)
                    },
                    menuContent = { menu ->
                        DropdownMenuItem(
                            text = { Text(action.description) },
                            leadingIcon = { Icon(action.icon, null) },
                            enabled = enabled,
                            onClick = {
                                menu.dismiss()
                                action.perform()
                            },
                            colors = if (action.destructive) MenuDefaults.itemColors(
                                textColor = MaterialTheme.colorScheme.error,
                                leadingIconColor = MaterialTheme.colorScheme.error
                            ) else MenuDefaults.itemColors()
                        )
                    }
                )
            }
        }
    }
}

@Composable
private fun ActionTile(
    label: String,
    icon: ImageVector,
    enabled: Boolean,
    inline: Boolean,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    hasMenu: Boolean = false,
    description: String = label,
    destructive: Boolean = false,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val foreground = when {
        primary -> colors.onPrimary
        destructive -> colors.error
        else -> colors.onSurfaceVariant
    }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale = animateFloatAsState(if (pressed) .88f else 1f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(), label = "Action press")
    val glyph = Modifier.graphicsLayer { scaleX = scale.value; scaleY = scale.value }
    Surface(
        onClick = onClick,
        interactionSource = interaction,
        enabled = enabled,
        modifier = modifier.widthIn(min = if (inline) 88.dp else 76.dp)
            .heightIn(min = if (inline) 48.dp else 52.dp)
            .then(if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
            .semantics {
                role = Role.Button
                contentDescription = description
            },
        shape = ActionShape,
        color = when {
            !primary -> Color.Transparent
            enabled -> colors.primary
            else -> colors.onSurface.copy(alpha = 0.12f)
        },
        contentColor = if (enabled) foreground else colors.onSurface.copy(alpha = 0.38f)
    ) {
        if (inline) Row(
            Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
        ) {
            Icon(icon, null, glyph.size(20.dp))
            Text(label, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.labelLarge)
            if (hasMenu) Icon(Icons.Outlined.KeyboardArrowDown, null, Modifier.size(16.dp))
        } else Column(
            Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
        ) {
            Icon(icon, null, glyph.size(21.dp))
            Text(label, modifier = Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.labelMediumEmphasized)
        }
    }
}
