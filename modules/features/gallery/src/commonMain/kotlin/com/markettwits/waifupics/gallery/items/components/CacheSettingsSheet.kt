package com.markettwits.waifupics.gallery.items.components

import androidx.compose.foundation.layout.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.markettwits.core_ui.components.design.WaifuSheet
import com.markettwits.core_ui.components.design.WaifuSectionLabel
import com.markettwits.core_ui.provider.ApplicationViewModel
import com.markettwits.image_action.api.OriginalCache
import com.markettwits.theme.components.WaifuSpacing
import com.markettwits.waifupics.gallery.items.viewmodel.GalleryViewModel
import com.markettwits.waifupics.settings.WaifuPicsAppSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import waifupics.modules.features.gallery.generated.resources.*

@Composable
fun GallerySession(active: Boolean, closeViewer: () -> Unit) {
    val cache = ApplicationViewModel<OriginalCache>()
    val settings = ApplicationViewModel<WaifuPicsAppSettings>()
    LaunchedEffect(cache, settings) {
        try {
            settings.observeSettings().collect { cache.setLimit(it.originalCacheMiB) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            cache.setLimit(16)
        }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val scope = rememberCoroutineScope()
    DisposableEffect(cache, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) scope.launch { cache.releaseMemory() }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val stillInGallery by rememberUpdatedState(active)
    if (active) {
        val gallery = ApplicationViewModel<GalleryViewModel>()
        GalleryNotices(gallery)
        val close by rememberUpdatedState(closeViewer)
        DisposableEffect(gallery, lifecycle) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_STOP && gallery.hiddenMode.value) {
                    gallery.cancelSharePreparation()
                    gallery.setHiddenMode(false)
                    close()
                }
            }
            lifecycle.addObserver(observer)
            onDispose {
                lifecycle.removeObserver(observer)
                // Activity recreation (font scale, rotation) is not navigation out of the gallery.
                // Hidden state must always be cleared, even if the host skips ON_STOP.
                if (!stillInGallery || gallery.hiddenMode.value) {
                    gallery.cancelSharePreparation()
                    gallery.clearAlbumUndo()
                    gallery.openCollection(null)
                    gallery.setHiddenMode(false)
                }
            }
        }
    }
}

internal fun Long.sizeLabel(): String {
    val tenths = this * 10 / (1024 * 1024)
    return if (tenths == 0L) "${(this + 1023) / 1024} KiB" else "${tenths / 10}.${tenths % 10} MiB"
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun CacheSettingsSheet(onDismiss: () -> Unit) {
    val cache = ApplicationViewModel<OriginalCache>()
    val settings = ApplicationViewModel<WaifuPicsAppSettings>()
    val usage by cache.usage.collectAsState()
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    fun runAction(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        failed = false
        scope.launch {
            try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failed = true
            } finally {
                busy = false
            }
        }
    }
    LaunchedEffect(cache) { runAction { cache.refresh() } }
    WaifuSheet(stringResource(Res.string.gallery_cache), onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(WaifuSpacing.screen),
            verticalArrangement = Arrangement.spacedBy(WaifuSpacing.item)) {
            LibraryStorageControls()
            HorizontalDivider()
            WaifuSectionLabel(stringResource(Res.string.gallery_temporary_cache))
            Text(stringResource(Res.string.gallery_cache_memory, usage.memoryBytes.sizeLabel()))
            Text(stringResource(Res.string.gallery_cache_disk, usage.diskBytes.sizeLabel()))
            Text(stringResource(Res.string.gallery_cache_explain), style = MaterialTheme.typography.bodyMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(WaifuSpacing.small)) {
                listOf(0, 8, 16, 32).forEach { size ->
                    FilterChip(selected = size == usage.limitMiB, enabled = !busy, label = { Text("$size MiB") },
                        onClick = { runAction { settings.updateSettings { it.copy(originalCacheMiB = size) } } })
                }
            }
            if (failed) Text(stringResource(Res.string.gallery_cache_error), color = MaterialTheme.colorScheme.error)
            OutlinedButton(onClick = { runAction {
                settings.updateSettings { it.copy(lastSafePhoto = null) }
                cache.refresh(clear = true)
            } }, enabled = !busy) {
                Text(stringResource(Res.string.gallery_cache_clear))
            }
        }
    }
}
