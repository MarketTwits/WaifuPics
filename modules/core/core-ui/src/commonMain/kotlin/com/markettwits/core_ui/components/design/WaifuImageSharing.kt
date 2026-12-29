package com.markettwits.core_ui.components.design

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Photo
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.ExperimentalComposeUiApi
import kotlinx.coroutines.delay
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.markettwits.theme.components.WaifuSpacing
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import waifupics.modules.core.core_ui.generated.resources.*

/** Keep the menu attached to its trigger, including when a wide window is resized. */
@Composable
fun WaifuShareAnchor(
    enabled: Boolean, onShare: () -> Unit, onImage: () -> Unit, onLink: (() -> Unit)?,
    trigger: @Composable (anchor: Modifier, click: () -> Unit, hasMenu: Boolean) -> Unit
) {
    val wide = LocalWindowInfo.current.containerDpSize.width >= 840.dp
    if (!enabled || onLink == null || !wide) {
        trigger(Modifier, onShare, wide && onLink != null)
        return
    }
    val focus = remember { FocusRequester() }
    var open by remember { mutableStateOf(false) }
    fun close() {
        open = false
        focus.requestFocus()
    }
    Box {
        trigger(Modifier.focusRequester(focus), { open = true }, true)
        DropdownMenu(expanded = open, onDismissRequest = ::close) {
            DropdownMenuItem(text = { Text(stringResource(Res.string.image_share_media)) },
                leadingIcon = { Icon(Icons.Outlined.Photo, null) },
                onClick = { if (open) { close(); onImage() } })
            DropdownMenuItem(text = { Text(stringResource(Res.string.image_share_link)) },
                leadingIcon = { Icon(Icons.Outlined.Link, null) },
                onClick = { if (open) { close(); onLink() } })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WaifuImageShareSheet(onDismiss: () -> Unit, onShareImage: () -> Unit, onShareLink: () -> Unit) {
    var sharingImage by remember { mutableStateOf(false) }
    var sharingLink by remember { mutableStateOf(false) }
    WaifuSheet(title = stringResource(Res.string.image_share_title), onDismissRequest = {
        onDismiss()
        if (sharingImage) onShareImage()
    }) { dismiss ->
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).fillMaxWidth()
                .padding(start = WaifuSpacing.screen, end = WaifuSpacing.screen,
                    top = WaifuSpacing.item, bottom = WaifuSpacing.section)
        ) {
            val enabled = !sharingImage && !sharingLink
            ShareOption(0, stringResource(Res.string.image_share_media), stringResource(Res.string.image_share_media_hint),
                Icons.Outlined.Photo, enabled) {
                if (!sharingImage && !sharingLink) {
                    sharingImage = true
                    dismiss()
                }
            }
            Spacer(Modifier.height(2.dp))
            ShareOption(1, stringResource(Res.string.image_share_link), stringResource(Res.string.image_share_link_hint),
                Icons.Outlined.Link, enabled) {
                // Keep the browser's user activation for Web Share.
                if (!sharingImage && !sharingLink) {
                    sharingLink = true
                    onDismiss()
                    onShareLink()
                }
            }
        }
    }
}

@Composable
private fun ShareOption(index: Int, label: String, description: String, icon: ImageVector,
    enabled: Boolean, onClick: () -> Unit) {
    SegmentedListItem(
        onClick = onClick,
        shapes = ListItemDefaults.segmentedShapes(index, 2),
        modifier = Modifier.fillMaxWidth(),
        enabled = enabled,
        leadingContent = { Icon(icon, null) },
        supportingContent = { Text(description) }
    ) { Text(label, style = MaterialTheme.typography.titleMedium) }
}

@Composable
fun WaifuImageLinkFeedback(copiedLinks: Flow<Unit>, snackbar: WaifuSnackbarState) {
    val message = stringResource(Res.string.image_share_link_copied)
    LaunchedEffect(copiedLinks, snackbar, message) {
        copiedLinks.collect { launch { snackbar.showSnackbar(message) } }
    }
}

@Suppress("DEPRECATION")
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun WaifuImagePreparationDialog(saving: Boolean = false, fraction: Float? = null,
    details: String? = null, title: String? = null, onCancel: () -> Unit) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(200); visible = true }
    if (!visible) {
        WaifuBackHandler(onBack = onCancel)
        return
    }
    val reduceMotion = rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor == 0f
    Dialog(onDismissRequest = onCancel, properties = DialogProperties(dismissOnClickOutside = false)) {
        Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.widthIn(max = 360.dp).verticalScroll(rememberScrollState()).padding(WaifuSpacing.section),
                verticalArrangement = Arrangement.spacedBy(WaifuSpacing.item)) {
                Row(horizontalArrangement = Arrangement.spacedBy(WaifuSpacing.content),
                    verticalAlignment = Alignment.CenterVertically) {
                    if (fraction == null) WaifuLoadingIndicator(Modifier.size(32.dp))
                    Text(title ?: stringResource(if (saving) Res.string.image_preparing_save else Res.string.image_preparing_share),
                        modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                }
                if (fraction != null) {
                    val progress = fraction.coerceIn(0f, 1f)
                    if (reduceMotion) LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    else LinearWavyProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                }
                // The progress bar already reports progress. Do not announce every byte update.
                if (details != null) Text(details, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.bodyMedium)
                WaifuTextButton(onClick = onCancel, modifier = Modifier.align(Alignment.End)) {
                    Text(stringResource(Res.string.image_preparation_cancel))
                }
            }
        }
    }
}
