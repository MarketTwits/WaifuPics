package com.markettwits.waifupics.gallery.item.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.automirrored.outlined.ViewQuilt
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import com.markettwits.core_ui.components.design.LocalFullScreenDialog
import com.markettwits.core_ui.components.zoomable.rememberZoomState
import com.markettwits.waifupics.gallery.item.components.image.ZoomablePagerImage
import com.markettwits.waifupics.gallery.items.model.ImageFavoriteUi

@Composable
internal fun ViewerTools(
    multiple: Boolean,
    onCopy: () -> Unit,
    onCompare: () -> Unit,
    onPlay: (Int) -> Unit,
) {
    var choosing by remember { mutableStateOf(false) }
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        AssistChip(onClick = onCopy, modifier = Modifier.semantics { contentDescription = "Copy image" }, label = { Text("Copy") },
            leadingIcon = { Icon(Icons.Outlined.ContentCopy, null, Modifier.size(18.dp)) })
        if (multiple) {
            AssistChip(onClick = onCompare, label = { Text("Compare") },
                leadingIcon = { Icon(Icons.AutoMirrored.Outlined.ViewQuilt, null, Modifier.size(18.dp)) })
            Box {
                AssistChip(onClick = { choosing = true }, label = { Text("Slideshow") },
                    leadingIcon = { Icon(Icons.Default.PlayArrow, null, Modifier.size(18.dp)) })
                DropdownMenu(expanded = choosing, onDismissRequest = { choosing = false }) {
                    for (seconds in listOf(3, 5, 10)) {
                        DropdownMenuItem(text = { Text("Every $seconds seconds") }, onClick = {
                            choosing = false
                            onPlay(seconds)
                        })
                    }
                }
            }
        }
    }
}

internal fun comparisonIndex(size: Int, pinned: Int, current: Int, step: Int): Int {
    require(size >= 2 && pinned in 0 until size && current in 0 until size && (step == -1 || step == 1))
    val target = (current + step + size) % size
    return if (target == pinned) (target + step + size) % size else target
}

@Composable
internal fun ComparePhotos(images: List<ImageFavoriteUi.Base>, pinned: Int, close: () -> Unit) {
    var other by remember(images, pinned) { mutableIntStateOf(comparisonIndex(images.size, pinned, pinned, 1)) }
    LocalFullScreenDialog.current(close) {
        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).safeDrawingPadding()
            .padding(horizontal = 12.dp, vertical = 6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Compare", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface)
                IconButton(onClick = close) { Icon(Icons.Default.Close, "Close comparison") }
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                if (maxWidth > maxHeight) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ComparisonPane(images[pinned], Modifier.weight(1f).fillMaxHeight())
                        ComparisonPane(images[other], Modifier.weight(1f).fillMaxHeight())
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ComparisonPane(images[pinned], Modifier.weight(1f).fillMaxWidth())
                        ComparisonPane(images[other], Modifier.weight(1f).fillMaxWidth())
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically) {
                if (images.size > 2) IconButton(onClick = { other = comparisonIndex(images.size, pinned, other, -1) }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous comparison")
                }
                Text("${pinned + 1}  /  ${other + 1}", Modifier.padding(12.dp),
                    style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                if (images.size > 2) IconButton(onClick = { other = comparisonIndex(images.size, pinned, other, 1) }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next comparison")
                }
            }
        }
    }
}

@Composable
private fun ComparisonPane(image: ImageFavoriteUi.Base, modifier: Modifier) {
    Box(modifier.clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainerLow)) {
        key(image.id, image.imageUrl) {
            ZoomablePagerImage(image, rememberZoomState(), uiEnabled = false, active = true,
                original = true, resetZoom = false, dismissing = false, imageTransition = null, onItemClick = {})
        }
    }
}
