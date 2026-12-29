package com.markettwits.waifupics.gallery.item.components.info

import com.markettwits.core_ui.components.image.originalDimensions
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.AssistChip
import androidx.compose.ui.text.style.TextOverflow
import com.markettwits.waifupics.gallery.items.model.member
import com.markettwits.waifupics.gallery.items.viewmodel.GalleryViewModel
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import com.markettwits.core_ui.components.design.*
import com.markettwits.core_ui.provider.ApplicationViewModel
import com.markettwits.theme.components.WaifuSpacing
import com.markettwits.waifupics.gallery.item.viewmodel.GalleryScreenViewModel
import org.jetbrains.compose.resources.stringResource
import waifupics.modules.features.gallery.generated.resources.*

@Suppress("DEPRECATION")
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ColumnScope.InfoImageContent(onShare: () -> Unit, onSave: () -> Unit,
    multiple: Boolean, onCopy: () -> Unit, onCompare: () -> Unit, onPlay: (Int) -> Unit,
    onAlbums: () -> Unit, onOpenAlbum: (String) -> Unit, modifier: Modifier = Modifier) {
    val viewModel: GalleryScreenViewModel = ApplicationViewModel()
    val image by viewModel.currentImage().collectAsState()
    val clipboard = LocalClipboardManager.current
    val actionsPerRow = if (LocalDensity.current.fontScale > 1.3f) 1 else 2
    Column(modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState())
        .padding(top = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(WaifuSpacing.section)) {
        FlowRow(Modifier.fillMaxWidth().padding(horizontal = WaifuSpacing.screen), maxItemsInEachRow = actionsPerRow,
            horizontalArrangement = Arrangement.spacedBy(WaifuSpacing.screen),
            verticalArrangement = Arrangement.spacedBy(WaifuSpacing.item)) {
            WaifuInfoField(stringResource(Res.string.saved_on), image.created, Modifier.weight(1f))
            val dimensions = originalDimensions(image.imageUrl)
            val width = dimensions?.width ?: image.width
            val height = dimensions?.height ?: image.height
            if (width > 0 && height > 0) {
                WaifuInfoField(stringResource(Res.string.image_size), "$width × $height", Modifier.weight(1f))
            }
        }
        Box(Modifier.fillMaxWidth().padding(horizontal = WaifuSpacing.screen)) {
            com.markettwits.waifupics.gallery.item.components.ViewerTools(multiple, onCopy, onCompare, onPlay)
        }
        val gallery = ApplicationViewModel<GalleryViewModel>()
        val collections by gallery.collections.collectAsState()
        image.member()?.let { member ->
            val linked = collections.albums.filter { it.album?.members?.contains(member) == true }
            Column(Modifier.fillMaxWidth().padding(horizontal = WaifuSpacing.screen)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    WaifuSectionLabel(stringResource(Res.string.albums))
                    Spacer(Modifier.weight(1f))
                    WaifuTextButton(onClick = onAlbums) {
                        Icon(Icons.Outlined.PhotoLibrary, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(Res.string.album_edit))
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    linked.forEach { entry ->
                        AssistChip(onClick = { onOpenAlbum(entry.key) }, label = {
                            Text(entry.album!!.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        })
                    }
                }
            }
        }
        val metadata = image.metadata
        if (metadata != null) {
            WaifuImageMetadataSections(image.id, metadata.artistName, metadata.ageRating, metadata.sourceUrl,
                metadata.tags, metadata.colorPalette, onCopy = { clipboard.setText(AnnotatedString(it)) })
        } else {
            Surface(Modifier.padding(horizontal = WaifuSpacing.screen), shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerHigh, contentColor = MaterialTheme.colorScheme.onSurfaceVariant) {
                Row(Modifier.fillMaxWidth().padding(WaifuSpacing.content), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(WaifuSpacing.item)) {
                    Icon(Icons.Outlined.Info, null, Modifier.size(20.dp))
                    Text(stringResource(Res.string.gallery_metadata_not_saved), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = WaifuSpacing.screen),
            verticalArrangement = Arrangement.spacedBy(WaifuSpacing.item)) {
            WaifuSectionLabel(stringResource(Res.string.image_actions))
            FlowRow(Modifier.fillMaxWidth(),
                maxItemsInEachRow = actionsPerRow,
                horizontalArrangement = Arrangement.spacedBy(WaifuSpacing.item),
                verticalArrangement = Arrangement.spacedBy(WaifuSpacing.small)) {
                WaifuActionButton(stringResource(Res.string.share), onShare,
                    modifier = Modifier.weight(1f), icon = Icons.Outlined.Share)
                WaifuActionButton(stringResource(Res.string.use_as), viewModel::onClickSetImageAs,
                    modifier = Modifier.weight(1f), icon = Icons.AutoMirrored.Filled.OpenInNew)
            }
            WaifuActionButton(stringResource(Res.string.save_to_gallery), onSave,
                modifier = Modifier.fillMaxWidth(), icon = Icons.Default.Save,
                style = WaifuActionStyle.Outlined)
        }
    }
}
