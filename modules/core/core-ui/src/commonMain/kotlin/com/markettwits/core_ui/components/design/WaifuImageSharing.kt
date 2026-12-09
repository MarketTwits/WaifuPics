package com.markettwits.core_ui.components.design

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Photo
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.markettwits.theme.components.WaifuSize
import com.markettwits.theme.components.WaifuSpacing
import kotlinx.coroutines.flow.Flow
import org.jetbrains.compose.resources.stringResource
import waifupics.modules.core.core_ui.generated.resources.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WaifuImageShareSheet(onDismiss: () -> Unit, onShareImage: () -> Unit, onShareLink: () -> Unit) {
    var pendingShare by remember { mutableStateOf<(() -> Unit)?>(null) }
    WaifuSheet(title = stringResource(Res.string.image_share_title), onDismissRequest = {
        onDismiss()
        pendingShare?.invoke()
    }) { dismiss ->
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).fillMaxWidth()
                .padding(start = WaifuSpacing.screen, end = WaifuSpacing.screen,
                    top = WaifuSpacing.item, bottom = WaifuSpacing.section)
        ) {
            Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Column {
                    ShareOption(stringResource(Res.string.image_share_media), stringResource(Res.string.image_share_media_hint),
                        Icons.Outlined.Photo, enabled = pendingShare == null) {
                        pendingShare = onShareImage
                        dismiss()
                    }
                    HorizontalDivider(Modifier.padding(horizontal = WaifuSpacing.content),
                        color = MaterialTheme.colorScheme.outlineVariant)
                    ShareOption(stringResource(Res.string.image_share_link), stringResource(Res.string.image_share_link_hint),
                        Icons.Outlined.Link, enabled = pendingShare == null) {
                        // Web Share needs the original click's user activation.
                        onDismiss()
                        onShareLink()
                    }
                }
            }
        }
    }
}

@Composable
private fun ShareOption(label: String, description: String, icon: ImageVector, enabled: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = WaifuSpacing.content, vertical = WaifuSpacing.item),
        horizontalArrangement = Arrangement.spacedBy(WaifuSpacing.item),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(Modifier.size(WaifuSize.touchTarget), shape = CircleShape,
            color = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer) {
            Box(contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(WaifuSize.icon)) }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, style = MaterialTheme.typography.titleMedium)
            Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun WaifuImageLinkFeedback(copiedLinks: Flow<Unit>, snackbar: SnackbarHostState) {
    val message = stringResource(Res.string.image_share_link_copied)
    LaunchedEffect(copiedLinks, snackbar, message) {
        copiedLinks.collect { snackbar.showSnackbar(message) }
    }
}

@Composable
fun WaifuImagePreparationDialog(saving: Boolean = false, onCancel: () -> Unit) {
    Dialog(onDismissRequest = onCancel, properties = DialogProperties(dismissOnClickOutside = false)) {
        Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.widthIn(max = 360.dp).padding(WaifuSpacing.section),
                verticalArrangement = Arrangement.spacedBy(WaifuSpacing.item)) {
                Row(horizontalArrangement = Arrangement.spacedBy(WaifuSpacing.content),
                    verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                    Text(stringResource(if (saving) Res.string.image_preparing_save else Res.string.image_preparing_share),
                        modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                }
                TextButton(onClick = onCancel, modifier = Modifier.align(Alignment.End)) {
                    Text(stringResource(Res.string.image_preparation_cancel))
                }
            }
        }
    }
}
