package com.markettwits.waifupics.gallery.items.components

import com.markettwits.core_ui.components.design.WaifuTextButton
import com.markettwits.core_ui.components.design.WaifuAlertDialog
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.markettwits.cache.image.FavoritesBackup
import com.markettwits.cache.image.ImageCacheRepository
import com.markettwits.cache.image.PendingRestore
import com.markettwits.core_ui.components.design.WaifuActionButton
import com.markettwits.core_ui.components.design.WaifuSectionLabel
import com.markettwits.core_ui.provider.ApplicationViewModel
import com.markettwits.image_action.api.OfflineOriginals
import com.markettwits.image_action.api.OfflineUsage
import com.markettwits.theme.components.WaifuSpacing
import com.markettwits.waifupics.gallery.items.viewmodel.GalleryViewModel
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.dialogs.openFilePicker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.catch
import org.jetbrains.compose.resources.stringResource
import waifupics.modules.features.gallery.generated.resources.*

internal expect suspend fun saveBackup(bytes: ByteArray): Boolean
internal expect suspend fun readBackup(file: PlatformFile): ByteArray

@Composable
internal fun LibraryStorageControls() {
    val repository = ApplicationViewModel<ImageCacheRepository>()
    val backup = ApplicationViewModel<FavoritesBackup>()
    val offline = ApplicationViewModel<OfflineOriginals>()
    val gallery = ApplicationViewModel<GalleryViewModel>()
    val hidden by gallery.hiddenMode.collectAsState()
    val collections by gallery.collections.collectAsState()
    val favorites by remember(repository) {
        repository.observe().catch { emit(emptyList()) }
    }.collectAsState(emptyList())
    val urls = remember(favorites, hidden) { favorites.filter { it.protected == hidden }.map { it.netUrl } }
    val scope = rememberCoroutineScope()
    var usage by remember(urls) { mutableStateOf<OfflineUsage?>(null) }
    var revision by remember { mutableIntStateOf(0) }
    var operation by remember { mutableStateOf<Job?>(null) }
    var progress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var restore by remember { mutableStateOf<PendingRestore?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    var confirmHidden by remember { mutableStateOf(false) }
    val error = stringResource(Res.string.gallery_storage_error)
    val invalid = stringResource(Res.string.gallery_invalid_backup)
    val ready = stringResource(Res.string.gallery_backup_ready)
    var restored by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var failed by remember { mutableStateOf<Int?>(null) }
    val busy = operation != null
    fun runAction(failure: String = error, action: suspend () -> Unit) {
        if (operation != null) return
        message = null
        restored = null
        failed = null
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                message = failure
            } finally {
                progress = null
                operation = null
                revision++
            }
        }
        operation = job
        job.start()
    }
    // A cached download can finish in a single frame, without ever rendering the busy state.
    LaunchedEffect(urls, revision) {
        usage = try {
            offline.usage(urls)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }
    fun export(includeHidden: Boolean) = runAction {
        if (saveBackup(backup.export(includeHidden))) message = ready
    }

    WaifuSectionLabel(stringResource(Res.string.gallery_offline))
    Text(stringResource(if (hidden) Res.string.gallery_offline_hidden else Res.string.gallery_offline_hint),
        style = MaterialTheme.typography.bodyMedium)
    usage?.let {
        Text(stringResource(Res.string.gallery_offline_usage, it.available, it.total, it.bytes.sizeLabel()))
    }
    val current = progress
    if (current != null) {
        LinearProgressIndicator(progress = { current.first.toFloat() / current.second.coerceAtLeast(1) },
            modifier = Modifier.fillMaxWidth())
        WaifuTextButton(onClick = { operation?.cancel() }) {
            Text(stringResource(Res.string.gallery_stop_offline, current.first, current.second))
        }
    } else {
        WaifuActionButton(stringResource(Res.string.gallery_download_offline), {
            runAction {
                val errors = offline.prepare(urls) { done, total -> progress = done to total }
                if (errors > 0) failed = errors
            }
        }, Modifier.fillMaxWidth(), icon = Icons.Outlined.CloudDownload,
            enabled = !busy && urls.isNotEmpty() && usage?.available != urls.size)
        if ((usage?.bytes ?: 0) > 0) {
            WaifuTextButton(onClick = { confirmClear = true }, enabled = !busy) {
                Text(stringResource(Res.string.gallery_clear_offline))
            }
        }
    }
    failed?.let { StorageNotice(stringResource(Res.string.gallery_offline_failed, it), revision, isError = true) }
    HorizontalDivider()
    WaifuSectionLabel(stringResource(Res.string.gallery_backup))
    Text(stringResource(if (hidden) Res.string.gallery_backup_all else Res.string.gallery_backup_hint),
        style = MaterialTheme.typography.bodyMedium)
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(WaifuSpacing.small),
        verticalArrangement = Arrangement.spacedBy(WaifuSpacing.small)) {
        val minWidth = 144.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
        WaifuActionButton(stringResource(Res.string.gallery_export), {
            if (hidden) confirmHidden = true else export(false)
        }, Modifier.weight(1f).widthIn(min = minWidth), icon = Icons.Outlined.FileUpload, enabled = !busy && (urls.isNotEmpty() || collections.albums.isNotEmpty()))
        WaifuActionButton(stringResource(Res.string.gallery_import), {
            runAction(invalid) {
                // Some document providers label JSON as a generic file. Validate the content instead.
                val file = FileKit.openFilePicker() ?: return@runAction
                restore = backup.preview(readBackup(file))
            }
        }, Modifier.weight(1f).widthIn(min = minWidth), icon = Icons.Outlined.FileDownload, enabled = !busy)
    }
    if (busy && current == null) LinearProgressIndicator(Modifier.fillMaxWidth())
    message?.let { StorageNotice(it, revision, isError = it != ready) }
    restored?.let { (added, albums) -> StorageNotice(stringResource(Res.string.gallery_restored, added, albums), revision) }

    if (confirmHidden && hidden) StorageConfirmation(stringResource(Res.string.gallery_backup_all),
        stringResource(Res.string.gallery_export), { confirmHidden = false }) {
        confirmHidden = false
        export(true)
    }
    if (confirmClear) StorageConfirmation(stringResource(Res.string.gallery_clear_confirm),
        stringResource(Res.string.gallery_clear_offline), { confirmClear = false }) {
        confirmClear = false
        runAction { offline.clear() }
    }
    restore?.let { preview ->
        StorageConfirmation(stringResource(Res.string.gallery_restore_confirm, preview.total, preview.hidden, preview.albumCount,
                preview.newFavorites, preview.total - preview.newFavorites),
            stringResource(Res.string.gallery_import), { restore = null }) {
            restore = null
            runAction { restored = backup.restore(preview) to preview.albumCount }
        }
    }
}

@Composable
private fun StorageNotice(text: String, revision: Int, isError: Boolean = false) {
    val requester = remember { BringIntoViewRequester() }
    Text(
        text,
        Modifier.bringIntoViewRequester(requester).semantics { liveRegion = LiveRegionMode.Polite },
        color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
    )
    // A result below the last visible button must also be readable with large font sizes.
    LaunchedEffect(revision) { requester.bringIntoView() }
}

@Composable
private fun StorageConfirmation(description: String, action: String, dismiss: () -> Unit, confirm: () -> Unit) {
    WaifuAlertDialog(onDismissRequest = dismiss, text = { Text(description) },
        confirmButton = { WaifuTextButton(onClick = confirm) { Text(action) } },
        dismissButton = { WaifuTextButton(onClick = dismiss) { Text(stringResource(Res.string.close)) } })
}
